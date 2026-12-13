package it.privacyshield.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import it.privacyshield.domain.model.AppPreferences
import it.privacyshield.domain.model.ThemeModeOption

data class AccessibilityThemeExtras(
    val isDark: Boolean,
    val highContrast: Boolean,
    val extendedBadgeLabels: Boolean,
    val reduceAnimations: Boolean
)

val LocalAccessibilityExtras = staticCompositionLocalOf {
    AccessibilityThemeExtras(
        isDark = false,
        highContrast = false,
        extendedBadgeLabels = false,
        reduceAnimations = false
    )
}

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FF),
    onPrimaryContainer = Color(0xFF062847),
    secondary = CyanAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF073B5C),
    tertiary = EmeraldSecure,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = Color(0xFF0F172A),
    surface = LightSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = LightOutline,
    error = CrimsonAlert,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltBright,
    onPrimary = Color(0xFF041C33),
    primaryContainer = Color(0xFF0F355C),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF06253A),
    secondaryContainer = Color(0xFF0C3654),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = EmeraldSecure,
    onTertiary = Color(0xFF022C22),
    background = DarkBackground,
    onBackground = Color(0xFFF1F5F9),
    surface = DarkSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val HighContrastLightScheme = LightColorScheme.copy(
    primary = Color(0xFF003B73),
    background = Color.White,
    surface = Color.White,
    onBackground = Color.Black,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF1E293B),
    outline = Color(0xFF334155)
)

private val HighContrastDarkScheme = DarkColorScheme.copy(
    primary = Color(0xFF7CC4FF),
    background = Color.Black,
    surface = Color(0xFF0A0F18),
    onBackground = Color.White,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFFE2E8F0),
    outline = Color(0xFF94A3B8)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun PrivacyShieldTheme(
    preferences: AppPreferences = AppPreferences(),
    content: @Composable () -> Unit
) {
    val isDark = when (preferences.themeMode) {
        ThemeModeOption.SYSTEM -> isSystemInDarkTheme()
        ThemeModeOption.LIGHT -> false
        ThemeModeOption.DARK -> true
    }

    val colorScheme = when {
        preferences.highContrast && isDark -> HighContrastDarkScheme
        preferences.highContrast && !isDark -> HighContrastLightScheme
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }

    val extras = AccessibilityThemeExtras(
        isDark = isDark,
        highContrast = preferences.highContrast,
        extendedBadgeLabels = preferences.extendedBadgeLabels,
        reduceAnimations = preferences.reduceAnimations
    )

    CompositionLocalProvider(LocalAccessibilityExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildAppTypography(preferences.fontScale.scaleFactor),
            shapes = AppShapes,
            content = content
        )
    }
}
