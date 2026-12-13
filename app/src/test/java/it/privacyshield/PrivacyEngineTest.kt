package it.privacyshield

import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.GlobalRule
import it.privacyshield.domain.model.GlobalRuleType
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.SessionRecord
import it.privacyshield.engine.DeterministicValidators
import it.privacyshield.engine.ManualOverride
import it.privacyshield.engine.PrivacyEngine
import it.privacyshield.security.KeystoreCryptoManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyEngineTest {

    @Test
    fun `deterministic validators verify italian CF, PIVA, and IBAN`() {
        assertTrue(DeterministicValidators.isValidCodiceFiscale("RSSMRA85M01H501Q"))
        assertFalse(DeterministicValidators.isValidCodiceFiscale("RSSMRA85M01H501A"))

        assertTrue(DeterministicValidators.isValidPartitaIva("01234567897"))
        assertFalse(DeterministicValidators.isValidPartitaIva("01234567890"))

        assertTrue(DeterministicValidators.isValidIban("IT60X0542811101000000123456"))
        assertFalse(DeterministicValidators.isValidIban("IT60X0542811101000000123450"))
    }

    @Test
    fun `coreference keeps consistent NOME_1 and COGNOME_1 across mentions`() = runTest {
        val engine = PrivacyEngine()
        val session = SessionRecord(
            id = "CTX-20261211-0000-ABCD",
            shortCode = "#CTX:ABCD",
            title = "Test",
            preset = ProtectionPreset.STANDARD,
            createdAt = 1L,
            updatedAt = 1L,
            lastUsedAt = 1L,
            lastPrivacyScore = 100
        )
        val input = "Il cliente Mario Rossi ha firmato oggi. Successivamente sig. Rossi e Mario hanno confermato."
        val res = engine.anonymize(
            inputText = input,
            session = session,
            preset = ProtectionPreset.STANDARD,
            customCategories = emptySet(),
            globalRules = emptyList(),
            dateShiftingEnabled = false,
            dateShiftDays = 14,
            useSlmIfAvailable = false
        )

        assertTrue(res.anonymizedText.contains("[NOME_1] [COGNOME_1]"))
        assertTrue(res.anonymizedText.contains("sig. [COGNOME_1]"))
        assertFalse(res.anonymizedText.contains("Rossi"))
        assertFalse(res.anonymizedText.contains("Mario"))
    }

    @Test
    fun `rehydration restores mutated LLM tags and detects session via CTX footer`() = runTest {
        val engine = PrivacyEngine()
        val session = SessionRecord(
            id = "CTX-20261211-0000-ABCD",
            shortCode = "#CTX:ABCD",
            title = "Pratica",
            preset = ProtectionPreset.MASSIMO_GDPR,
            createdAt = 1L,
            updatedAt = 1L,
            lastUsedAt = 1L,
            lastPrivacyScore = 100
        )
        val input = "Contatta Mario Rossi su mario.rossi@azienda.it il 10/05/2026."
        val anon = engine.anonymize(
            inputText = input,
            session = session,
            preset = ProtectionPreset.MASSIMO_GDPR,
            customCategories = emptySet(),
            globalRules = listOf(
                GlobalRule("r1", "azienda.it", GlobalRuleType.WHITELIST, EntityCategory.CUSTOM, 1L)
            ),
            dateShiftingEnabled = true,
            dateShiftDays = 7,
            manualOverrides = listOf(ManualOverride("Pratica Speciale", EntityCategory.CUSTOM)),
            useSlmIfAvailable = false
        )
        val updatedSession = session.copy(dictionary = anon.updatedDictionary)

        val llmReply = "Gentile **NOME_1** {COGNOME_1}, abbiamo inviato a email_1 la scadenza del 17/05/2026.\n#CTX:ABCD"
        val rehyd = engine.rehydrate(llmReply, listOf(updatedSession))

        assertTrue(rehyd.restoredText.contains("Gentile Mario Rossi"))
        assertTrue(rehyd.restoredText.contains("mario.rossi@azienda.it"))
        assertTrue(rehyd.restoredText.contains("10/05/2026"))
        assertEquals(session.id, rehyd.matchedSessionId)
    }

    @Test
    fun `pbkdf2 pin hashing and aes-gcm backup roundtrip succeed`() {
        val crypto = KeystoreCryptoManager()
        val hash = crypto.hashPin("482910")
        assertTrue(crypto.verifyPin("482910", hash))
        assertFalse(crypto.verifyPin("111111", hash))

        val payload = "{\"ok\":true}".toByteArray()
        val encrypted = crypto.encryptBackup(payload, "StrongPass123")
        val decrypted = crypto.decryptBackup(encrypted, "StrongPass123")
        assertEquals("{\"ok\":true}", decrypted.toString(Charsets.UTF_8))
    }
}
