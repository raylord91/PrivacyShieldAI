package it.privacyshield.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.util.Base64
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class KeystoreCryptoManager {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "privacyshield_db_wrap_key_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val PIN_ITERATIONS = 120_000
        private const val BACKUP_ITERATIONS = 150_000
        private const val SALT_BYTES = 16
        private const val KEY_LENGTH_BITS = 256
        private val BACKUP_MAGIC = "PSBACKUPv1".toByteArray(Charsets.UTF_8)
    }

    private val secureRandom = SecureRandom()

    private fun getOrCreateKeystoreSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_LENGTH_BITS)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun generateRandomDatabasePassphrase(): ByteArray {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes
    }

    fun wrapWithKeystore(plainBytes: ByteArray): String {
        val key = getOrCreateKeystoreSecretKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainBytes)
        val combined = ByteBuffer.allocate(4 + iv.size + encrypted.size)
            .putInt(iv.size)
            .put(iv)
            .put(encrypted)
            .array()
        return Base64.getEncoder().encodeToString(combined)
    }

    fun unwrapWithKeystore(encoded: String): ByteArray {
        val combined = Base64.getDecoder().decode(encoded)
        val buffer = ByteBuffer.wrap(combined)
        val ivLen = buffer.int
        require(ivLen in 12..16) { "Invalid IV length" }
        val iv = ByteArray(ivLen)
        buffer.get(iv)
        val cipherBytes = ByteArray(buffer.remaining())
        buffer.get(cipherBytes)

        val key = getOrCreateKeystoreSecretKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    fun deleteKeystoreKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (keyStore.containsAlias(MASTER_KEY_ALIAS)) {
                keyStore.deleteEntry(MASTER_KEY_ALIAS)
            }
        }
    }

    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val derived = pbkdf2(pin.toCharArray(), salt, PIN_ITERATIONS)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val hashB64 = Base64.getEncoder().encodeToString(derived)
        derived.fill(0)
        return "$saltB64:$hashB64"
    }

    fun verifyPin(pin: String, storedValue: String): Boolean {
        val parts = storedValue.split(":")
        if (parts.size != 2) return false
        val salt = runCatching { Base64.getDecoder().decode(parts[0]) }.getOrNull() ?: return false
        val expectedHash = runCatching { Base64.getDecoder().decode(parts[1]) }.getOrNull() ?: return false
        val actualHash = pbkdf2(pin.toCharArray(), salt, PIN_ITERATIONS)
        val matches = MessageDigest.isEqual(expectedHash, actualHash)
        actualHash.fill(0)
        return matches
    }

    fun encryptBackup(plainData: ByteArray, passphrase: String): ByteArray {
        require(passphrase.length >= 6) { "La passphrase deve contenere almeno 6 caratteri" }
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val iv = ByteArray(GCM_IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)

        val keyBytes = pbkdf2(passphrase.toCharArray(), salt, BACKUP_ITERATIONS)
        val secretKey = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val cipherText = cipher.doFinal(plainData)
        keyBytes.fill(0)

        return ByteArrayOutputStream().apply {
            write(BACKUP_MAGIC)
            write(salt)
            write(iv)
            write(cipherText)
        }.toByteArray()
    }

    fun decryptBackup(encryptedData: ByteArray, passphrase: String): ByteArray {
        val minSize = BACKUP_MAGIC.size + SALT_BYTES + GCM_IV_LENGTH_BYTES + 16
        require(encryptedData.size >= minSize) { "File backup non valido o corrotto" }

        val magic = encryptedData.copyOfRange(0, BACKUP_MAGIC.size)
        require(MessageDigest.isEqual(magic, BACKUP_MAGIC)) { "Formato backup .enc non riconosciuto" }

        var offset = BACKUP_MAGIC.size
        val salt = encryptedData.copyOfRange(offset, offset + SALT_BYTES)
        offset += SALT_BYTES
        val iv = encryptedData.copyOfRange(offset, offset + GCM_IV_LENGTH_BYTES)
        offset += GCM_IV_LENGTH_BYTES
        val cipherText = encryptedData.copyOfRange(offset, encryptedData.size)

        val keyBytes = pbkdf2(passphrase.toCharArray(), salt, BACKUP_ITERATIONS)
        val secretKey = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return try {
            cipher.doFinal(cipherText)
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
