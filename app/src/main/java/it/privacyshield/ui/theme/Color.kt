package it.privacyshield.ui.theme

import androidx.compose.ui.graphics.Color
import it.privacyshield.domain.model.EntityCategory

val VaultNavy = Color(0xFF0A1628)
val VaultSlate = Color(0xFF111C2E)
val CobaltPrimary = Color(0xFF0F4C81)
val CobaltBright = Color(0xFF4BA3FF)
val CyanAccent = Color(0xFF0EA5E9)
val EmeraldSecure = Color(0xFF10B981)
val AmberCaution = Color(0xFFF59E0B)
val CrimsonAlert = Color(0xFFEF4444)

val LightBackground = Color(0xFFF4F7FB)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE6EDF5)
val LightOutline = Color(0xFFCBD5E1)

val DarkBackground = Color(0xFF080E1A)
val DarkSurface = Color(0xFF101827)
val DarkSurfaceVariant = Color(0xFF1B263B)
val DarkOutline = Color(0xFF334155)

fun categoryColor(category: EntityCategory, isDark: Boolean, highContrast: Boolean): Color {
    if (highContrast) {
        return when (category) {
            EntityCategory.PERSONA, EntityCategory.NOME, EntityCategory.COGNOME ->
                if (isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
            EntityCategory.CODICE_FISCALE, EntityCategory.PARTITA_IVA, EntityCategory.IBAN ->
                if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
            EntityCategory.EMAIL, EntityCategory.TELEFONO, EntityCategory.IPV4 ->
                if (isDark) Color(0xFF34D399) else Color(0xFF047857)
            EntityCategory.API_KEY_TOKEN ->
                if (isDark) Color(0xFFF87171) else Color(0xFFB91C1C)
            EntityCategory.AZIENDA, EntityCategory.RUOLO ->
                if (isDark) Color(0xFFC084FC) else Color(0xFF6D28D9)
            EntityCategory.DATA, EntityCategory.IMPORTO, EntityCategory.INDIRIZZO ->
                if (isDark) Color(0xFF22D3EE) else Color(0xFF0E7490)
            EntityCategory.CUSTOM ->
                if (isDark) Color(0xFFF472B6) else Color(0xFFBE185D)
        }
    }
    return when (category) {
        EntityCategory.PERSONA, EntityCategory.NOME, EntityCategory.COGNOME ->
            if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
        EntityCategory.CODICE_FISCALE, EntityCategory.PARTITA_IVA, EntityCategory.IBAN ->
            if (isDark) Color(0xFFF59E0B) else Color(0xFFD97706)
        EntityCategory.EMAIL, EntityCategory.TELEFONO, EntityCategory.IPV4 ->
            if (isDark) Color(0xFF34D399) else Color(0xFF059669)
        EntityCategory.API_KEY_TOKEN ->
            if (isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
        EntityCategory.AZIENDA, EntityCategory.RUOLO ->
            if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED)
        EntityCategory.DATA, EntityCategory.IMPORTO, EntityCategory.INDIRIZZO ->
            if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
        EntityCategory.CUSTOM ->
            if (isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
    }
}
