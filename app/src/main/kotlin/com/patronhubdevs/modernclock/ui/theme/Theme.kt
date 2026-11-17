package com.patronhubdevs.modernclock.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.patronhubdevs.modernclock.data.prefs.ThemeMode

/** Spacing scale used everywhere: no magic numbers in screens. */
object Dimens {
    val xs = 4.dp; val sm = 8.dp; val md = 16.dp; val lg = 24.dp; val xl = 32.dp
    val minTouch = 48.dp
    val bigTouch = 56.dp
    val cardRadius = 20.dp
    val screenPadding = 16.dp
}

private val Seed = Color(0xFF3B82F6)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB), onPrimary = Color.White,
    secondary = Color(0xFF0E7490), tertiary = Color(0xFFB45309),
    background = Color(0xFFF8FAFC), surface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFFE2E8F0), onSurface = Color(0xFF0F172A), onSurfaceVariant = Color(0xFF475569),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF93C5FD), onPrimary = Color(0xFF0B2A5B),
    secondary = Color(0xFF67E8F9), tertiary = Color(0xFFFCD34D),
    background = Color(0xFF0B1020), surface = Color(0xFF0B1020),
    surfaceVariant = Color(0xFF1E293B), onSurface = Color(0xFFE2E8F0), onSurfaceVariant = Color(0xFF94A3B8),
)

/** True-black surfaces so OLED pixels switch off. Contrast of onSurface on black is > 15:1. */
private fun amoled(base: ColorScheme) = base.copy(
    background = Color.Black, surface = Color.Black,
    surfaceVariant = Color(0xFF111111), surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF141414), surfaceContainerHighest = Color(0xFF1C1C1C),
    surfaceContainerLow = Color(0xFF050505), surfaceContainerLowest = Color.Black,
    onSurface = Color(0xFFEDEDED),
)

val LocalAmoled = staticCompositionLocalOf { false }

@Composable
fun ModernClockTheme(mode: ThemeMode, dynamicColor: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val ctx = LocalContext.current
    val canDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var scheme = when {
        canDynamic && dark -> dynamicDarkColorScheme(ctx)
        canDynamic -> dynamicLightColorScheme(ctx)
        dark -> DarkColors
        else -> LightColors
    }
    if (mode == ThemeMode.AMOLED) scheme = amoled(scheme)
    CompositionLocalProvider(LocalAmoled provides (mode == ThemeMode.AMOLED)) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(Dimens.cardRadius),
)

private val Base = FontFamily.Default
val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = Base, fontWeight = FontWeight.Light, fontSize = 72.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = Base, fontWeight = FontWeight.SemiBold, fontSize = 28.sp),
    titleLarge = TextStyle(fontFamily = Base, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = Base, fontWeight = FontWeight.Medium, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = Base, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Base, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = Base, fontWeight = FontWeight.Medium, fontSize = 14.sp),
)

/** Font families offered in the customization studio. Device fonts only: nothing bundled, nothing licensed. */
fun fontFamilyFor(key: String): FontFamily = when (key) {
    "SERIF" -> FontFamily.Serif
    "MONO" -> FontFamily.Monospace
    "CONDENSED" -> FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed")))
    "ROUNDED" -> FontFamily(Font(DeviceFontFamilyName("sans-serif-medium")))
    else -> FontFamily.SansSerif
}

val FontKeys = listOf("SANS", "SERIF", "MONO", "CONDENSED", "ROUNDED")
