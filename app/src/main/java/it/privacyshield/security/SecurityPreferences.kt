package it.privacyshield.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import it.privacyshield.domain.model.AppPreferences
import it.privacyshield.domain.model.EntityCategory
import it.privacyshield.domain.model.FontScaleOption
import it.privacyshield.domain.model.ProtectionPreset
import it.privacyshield.domain.model.ThemeModeOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SecurityPreferences(
    context: Context,
    private val cryptoManager: KeystoreCryptoManager
) {
    companion object {
        private const val PREFS_FILE = "privacyshield_secure_prefs"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_WRAPPED_DB_PASS = "wrapped_db_pass"
        private const val KEY_BIOMETRIC = "biometric_enabled"
        private const val KEY_OVERLAY_BUBBLE = "overlay_bubble_enabled"
        private const val KEY_DEFAULT_PRESET = "default_preset"
        private const val KEY_INCLUDE_CTX_FOOTER = "include_ctx_footer"
        private const val KEY_CLIPBOARD_WIPE_SEC = "clipboard_wipe_sec"
        private const val KEY_EPHEMERAL_TTL_MIN = "ephemeral_ttl_min"
        private const val KEY_DATE_SHIFT_ENABLED = "date_shift_enabled"
        private const val KEY_DATE_SHIFT_DAYS = "date_shift_days"
        private const val KEY_CUSTOM_CATEGORIES = "custom_categories"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_HIGH_CONTRAST = "high_contrast"
        private const val KEY_EXTENDED_LABELS = "extended_labels"
        private const val KEY_REDUCE_ANIMATIONS = "reduce_animations"
        private const val KEY_THEME_MODE = "theme_mode"
    }

    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    private val _preferences = MutableStateFlow(readPreferences())
    val preferences: StateFlow<AppPreferences> = _preferences.asStateFlow()

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Fallback in case Keystore entry was invalidated after wipe/restore
            context.deleteSharedPreferences(PREFS_FILE)
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }

    private fun readPreferences(): AppPreferences {
        val defaultCustom = setOf(
            EntityCategory.CODICE_FISCALE,
            EntityCategory.PARTITA_IVA,
            EntityCategory.IBAN,
            EntityCategory.EMAIL,
            EntityCategory.TELEFONO,
            EntityCategory.PERSONA,
            EntityCategory.NOME,
            EntityCategory.COGNOME,
            EntityCategory.AZIENDA
        )
        val rawCustom = prefs.getStringSet(KEY_CUSTOM_CATEGORIES, null)
        val customCats = rawCustom?.mapNotNull { name ->
            runCatching { EntityCategory.valueOf(name) }.getOrNull()
        }?.toSet() ?: defaultCustom

        return AppPreferences(
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
            hasPin = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank(),
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC, false),
            overlayBubbleEnabled = prefs.getBoolean(KEY_OVERLAY_BUBBLE, false),
            defaultPreset = prefs.getString(KEY_DEFAULT_PRESET, null)
                ?.let { runCatching { ProtectionPreset.valueOf(it) }.getOrNull() }
                ?: ProtectionPreset.STANDARD,
            defaultIncludeCtxFooter = prefs.getBoolean(KEY_INCLUDE_CTX_FOOTER, true),
            clipboardAutoWipeSeconds = prefs.getInt(KEY_CLIPBOARD_WIPE_SEC, 30),
            ephemeralTtlMinutes = prefs.getInt(KEY_EPHEMERAL_TTL_MIN, 15),
            dateShiftingEnabled = prefs.getBoolean(KEY_DATE_SHIFT_ENABLED, false),
            dateShiftDays = prefs.getInt(KEY_DATE_SHIFT_DAYS, 14),
            customCategories = customCats,
            fontScale = prefs.getString(KEY_FONT_SCALE, null)
                ?.let { runCatching { FontScaleOption.valueOf(it) }.getOrNull() }
                ?: FontScaleOption.STANDARD,
            highContrast = prefs.getBoolean(KEY_HIGH_CONTRAST, false),
            extendedBadgeLabels = prefs.getBoolean(KEY_EXTENDED_LABELS, false),
            reduceAnimations = prefs.getBoolean(KEY_REDUCE_ANIMATIONS, false),
            themeMode = prefs.getString(KEY_THEME_MODE, null)
                ?.let { runCatching { ThemeModeOption.valueOf(it) }.getOrNull() }
                ?: ThemeModeOption.SYSTEM
        )
    }

    private fun refresh() {
        _preferences.value = readPreferences()
    }

    fun setPin(pin: String) {
        val hash = cryptoManager.hashPin(pin)
        prefs.edit().putString(KEY_PIN_HASH, hash).apply()
        refresh()
    }

    fun verifyPin(pin: String): Boolean {
        val stored = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return cryptoManager.verifyPin(pin, stored)
    }

    fun completeOnboarding() {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        refresh()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
        refresh()
    }

    fun setOverlayBubbleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OVERLAY_BUBBLE, enabled).apply()
        refresh()
    }

    fun setDefaultPreset(preset: ProtectionPreset) {
        prefs.edit().putString(KEY_DEFAULT_PRESET, preset.name).apply()
        refresh()
    }

    fun setDefaultIncludeCtxFooter(include: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_CTX_FOOTER, include).apply()
        refresh()
    }

    fun setClipboardAutoWipeSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_CLIPBOARD_WIPE_SEC, seconds).apply()
        refresh()
    }

    fun setEphemeralTtlMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_EPHEMERAL_TTL_MIN, minutes).apply()
        refresh()
    }

    fun setDateShifting(enabled: Boolean, days: Int) {
        prefs.edit()
            .putBoolean(KEY_DATE_SHIFT_ENABLED, enabled)
            .putInt(KEY_DATE_SHIFT_DAYS, days)
            .apply()
        refresh()
    }

    fun setCustomCategories(categories: Set<EntityCategory>) {
        prefs.edit().putStringSet(KEY_CUSTOM_CATEGORIES, categories.map { it.name }.toSet()).apply()
        refresh()
    }

    fun setFontScale(scale: FontScaleOption) {
        prefs.edit().putString(KEY_FONT_SCALE, scale.name).apply()
        refresh()
    }

    fun setHighContrast(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIGH_CONTRAST, enabled).apply()
        refresh()
    }

    fun setExtendedBadgeLabels(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXTENDED_LABELS, enabled).apply()
        refresh()
    }

    fun setReduceAnimations(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCE_ANIMATIONS, enabled).apply()
        refresh()
    }

    fun setThemeMode(mode: ThemeModeOption) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        refresh()
    }

    fun getOrCreateDatabasePassphrase(): ByteArray {
        val wrapped = prefs.getString(KEY_WRAPPED_DB_PASS, null)
        if (wrapped != null) {
            runCatching { return cryptoManager.unwrapWithKeystore(wrapped) }
        }
        val fresh = cryptoManager.generateRandomDatabasePassphrase()
        val newlyWrapped = cryptoManager.wrapWithKeystore(fresh)
        prefs.edit().putString(KEY_WRAPPED_DB_PASS, newlyWrapped).apply()
        return fresh
    }

    fun wipeAllPreferences() {
        prefs.edit().clear().commit()
        refresh()
    }
}
