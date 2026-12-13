package it.privacyshield.domain.model

import androidx.annotation.StringRes
import it.privacyshield.R
import kotlinx.serialization.Serializable

@Serializable
enum class EntityCategory(
    @StringRes val shortBadgeRes: Int,
    @StringRes val extendedLabelRes: Int,
    val tagPrefix: String,
    val isTechnicalOrFinancial: Boolean
) {
    PERSONA(R.string.cat_persona_short, R.string.cat_persona_ext, "PERSONA", false),
    NOME(R.string.cat_nome_short, R.string.cat_nome_ext, "NOME", false),
    COGNOME(R.string.cat_cognome_short, R.string.cat_cognome_ext, "COGNOME", false),
    CODICE_FISCALE(R.string.cat_cf_short, R.string.cat_cf_ext, "CF", true),
    PARTITA_IVA(R.string.cat_piva_short, R.string.cat_piva_ext, "PIVA", true),
    IBAN(R.string.cat_iban_short, R.string.cat_iban_ext, "IBAN", true),
    EMAIL(R.string.cat_email_short, R.string.cat_email_ext, "EMAIL", true),
    TELEFONO(R.string.cat_tel_short, R.string.cat_tel_ext, "TEL", true),
    IPV4(R.string.cat_ipv4_short, R.string.cat_ipv4_ext, "IP", true),
    API_KEY_TOKEN(R.string.cat_token_short, R.string.cat_token_ext, "TOKEN", true),
    DATA(R.string.cat_data_short, R.string.cat_data_ext, "DATA", false),
    IMPORTO(R.string.cat_importo_short, R.string.cat_importo_ext, "IMPORTO", false),
    AZIENDA(R.string.cat_azienda_short, R.string.cat_azienda_ext, "AZIENDA", false),
    INDIRIZZO(R.string.cat_indirizzo_short, R.string.cat_indirizzo_ext, "INDIRIZZO", false),
    RUOLO(R.string.cat_ruolo_short, R.string.cat_ruolo_ext, "RUOLO", false),
    CUSTOM(R.string.cat_custom_short, R.string.cat_custom_ext, "CUSTOM", false)
}

@Serializable
enum class ProtectionPreset(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int
) {
    LEGGERO(R.string.preset_leggero_label, R.string.preset_leggero_desc),
    STANDARD(R.string.preset_standard_label, R.string.preset_standard_desc),
    MASSIMO_GDPR(R.string.preset_massimo_label, R.string.preset_massimo_desc),
    CUSTOM(R.string.preset_custom_label, R.string.preset_custom_desc)
}

@Serializable
enum class DetectionSource(
    val priority: Int,
    @StringRes val labelRes: Int
) {
    MANUAL(4, R.string.source_manual),
    BLACKLIST(3, R.string.source_blacklist),
    DETERMINISTIC(2, R.string.source_deterministic),
    SLM_NER(1, R.string.source_slm_ner)
}

enum class FontScaleOption(
    @StringRes val labelRes: Int,
    val scaleFactor: Float
) {
    COMPACT(R.string.font_compact, 0.90f),
    STANDARD(R.string.font_standard, 1.0f),
    LARGE(R.string.font_large, 1.18f)
}

enum class ThemeModeOption(@StringRes val labelRes: Int) {
    SYSTEM(R.string.theme_system),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark)
}

enum class PrivacyScoreLevel(@StringRes val labelRes: Int) {
    BASSO(R.string.score_basso),
    MODERATO(R.string.score_moderato),
    ELEVATO(R.string.score_elevato)
}

@Serializable
enum class GlobalRuleType {
    BLACKLIST,
    WHITELIST
}

data class DetectedSpan(
    val id: String,
    val start: Int,
    val end: Int,
    val originalText: String,
    val category: EntityCategory,
    val tag: String,
    val source: DetectionSource,
    val shiftedText: String? = null,
    val corefGroupId: String? = null
)

@Serializable
data class DictionaryEntry(
    val id: String,
    val sessionId: String,
    val tag: String,
    val normalizedTag: String,
    val realValue: String,
    val category: EntityCategory,
    val occurrenceCount: Int,
    val source: DetectionSource,
    val shiftedDateOriginal: String? = null,
    val shiftedDateValue: String? = null
)

@Serializable
data class SessionRecord(
    val id: String,
    val shortCode: String,
    val title: String,
    val preset: ProtectionPreset,
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long,
    val lastPrivacyScore: Int,
    val isEphemeral: Boolean = false,
    val expiresAt: Long? = null,
    val dictionary: List<DictionaryEntry> = emptyList()
)

@Serializable
data class GlobalRule(
    val id: String,
    val term: String,
    val type: GlobalRuleType,
    val category: EntityCategory = EntityCategory.CUSTOM,
    val createdAt: Long
)

data class AuditLogEntry(
    val id: String,
    val timestamp: Long,
    val actionType: String,
    val sessionCode: String,
    val summary: String
)

data class AppPreferences(
    val onboardingCompleted: Boolean = false,
    val hasPin: Boolean = false,
    val biometricEnabled: Boolean = false,
    val overlayBubbleEnabled: Boolean = false,
    val defaultPreset: ProtectionPreset = ProtectionPreset.STANDARD,
    val defaultIncludeCtxFooter: Boolean = true,
    val clipboardAutoWipeSeconds: Int = 30,
    val ephemeralTtlMinutes: Int = 15,
    val dateShiftingEnabled: Boolean = false,
    val dateShiftDays: Int = 14,
    val customCategories: Set<EntityCategory> = setOf(
        EntityCategory.CODICE_FISCALE,
        EntityCategory.PARTITA_IVA,
        EntityCategory.IBAN,
        EntityCategory.EMAIL,
        EntityCategory.TELEFONO,
        EntityCategory.PERSONA,
        EntityCategory.NOME,
        EntityCategory.COGNOME,
        EntityCategory.AZIENDA
    ),
    val fontScale: FontScaleOption = FontScaleOption.STANDARD,
    val highContrast: Boolean = false,
    val extendedBadgeLabels: Boolean = false,
    val reduceAnimations: Boolean = false,
    val themeMode: ThemeModeOption = ThemeModeOption.SYSTEM
)

data class PrivacyWarning(
    @StringRes val messageRes: Int,
    val countArg: Int? = null
)

data class PrivacyScoreResult(
    val score: Int,
    val level: PrivacyScoreLevel,
    val warnings: List<PrivacyWarning>
)

data class AnonymizationResult(
    val anonymizedText: String,
    val spans: List<DetectedSpan>,
    val updatedDictionary: List<DictionaryEntry>,
    val privacyScore: PrivacyScoreResult,
    val usedSlm: Boolean
)

data class RehydrationSegment(
    val text: String,
    val status: SegmentStatus,
    val tag: String? = null,
    val category: EntityCategory? = null
) {
    enum class SegmentStatus {
        PLAIN,
        RESTORED,
        UNMAPPED_TAG
    }
}

data class RehydrationResult(
    val restoredText: String,
    val segments: List<RehydrationSegment>,
    val matchedSessionId: String?,
    val matchedSessionShortCode: String?,
    val restoredCount: Int,
    val unmappedCount: Int
)

@Serializable
data class EncryptedBackupPayload(
    val version: Int = 1,
    val exportedAt: Long,
    val sessions: List<SessionRecord>,
    val rules: List<GlobalRule>
)
