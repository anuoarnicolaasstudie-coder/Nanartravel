package nl.nanartravel.app.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import nl.nanartravel.app.data.repository.ThemeMode

/** One UI 9 inspired palette. */
@Immutable
data class NanarColors(
    val isDark: Boolean,
    val canvas: Color,
    /** Grouped cards. Slightly translucent so the ambient background tints through. */
    val card: Color,
    /** Tonal fills on top of a card: buttons, badges, segmented tracks. */
    val cardElevated: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val onAmberContainer: Color,
    val delayRed: Color,
    val delayRedContainer: Color,
    val onTime: Color,
    val onTimeContainer: Color,
    /** Tint on top of the blurred backdrop of floating surfaces. */
    val glassTint: Color,
    /** Used instead of [glassTint] where real-time blur is unavailable. */
    val glassFallback: Color,
    val glassStroke: Color,
    val glassShadow: Color,
    /** Selected capsule inside the floating bar. */
    val glassSelected: Color,
    /** Tint of glass that carries text and controls (the search dock): heavier than [glassTint], so they stay readable. */
    val dockGlass: Color,
    /** Tint of the soft blur where content scrolls under the app bar and floating bar. */
    val edgeTint: Color,
    val segmentThumb: Color,
    val switchTrackOff: Color,
    val sheetGlass: Color,
    val sheetSolid: Color,
    val scrim: Color,
    val ambientBlue: Color,
    val ambientViolet: Color,
    val ambientAmber: Color,
)

val DarkNanarColors = NanarColors(
    isDark = true,
    canvas = Color(0xFF000000),
    card = Color(0xBF1C1C22),
    cardElevated = Color(0x16FFFFFF),
    divider = Color(0x1FFFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFA8A8B3),
    // At least 4.5:1 on cards and canvas, the minimum for small text.
    textTertiary = Color(0xFF8E8E99),
    accent = Color(0xFF3E8BFF),
    onAccent = Color(0xFFFFFFFF),
    accentContainer = Color(0xCC102D5C),
    amber = Color(0xFFFFB300),
    amberContainer = Color(0xCC3D2C00),
    onAmberContainer = Color(0xFFFFD56A),
    delayRed = Color(0xFFFF4D4D),
    delayRedContainer = Color(0xCC421616),
    onTime = Color(0xFF3DDC84),
    onTimeContainer = Color(0xCC0F3823),
    glassTint = Color(0x8C26262A),
    glassFallback = Color(0xF526262A),
    glassStroke = Color(0x2EFFFFFF),
    glassShadow = Color(0x80000000),
    glassSelected = Color(0x26FFFFFF),
    dockGlass = Color(0xB8141418),
    edgeTint = Color(0x8C000000),
    segmentThumb = Color(0xCC3C3C44),
    switchTrackOff = Color(0xFF4A4A52),
    sheetGlass = Color(0xD916161A),
    sheetSolid = Color(0xFF111114),
    // Light: the blur and the shrink already push the app back, so the scrim only calms it (G4).
    scrim = Color(0x33000000),
    ambientBlue = Color(0x383E8BFF),
    ambientViolet = Color(0x2E8B6CFF),
    ambientAmber = Color(0x18FFB300),
)

val LightNanarColors = NanarColors(
    isDark = false,
    canvas = Color(0xFFF0F1F6),
    card = Color(0xB3FFFFFF),
    cardElevated = Color(0x0E0B0B18),
    divider = Color(0x140B0B14),
    textPrimary = Color(0xFF0B0B0F),
    textSecondary = Color(0xFF63636E),
    textTertiary = Color(0xFF696974),
    accent = Color(0xFF0A6CFF),
    onAccent = Color(0xFFFFFFFF),
    accentContainer = Color(0xBFD6E6FF),
    amber = Color(0xFF975800),
    amberContainer = Color(0xBFFFECD0),
    onAmberContainer = Color(0xFF6B3F00),
    delayRed = Color(0xFFD92D2D),
    delayRedContainer = Color(0xBFFDDEDE),
    onTime = Color(0xFF0B773A),
    onTimeContainer = Color(0xBFD8F5E4),
    glassTint = Color(0xB3F7F7FA),
    glassFallback = Color(0xF5F7F7FA),
    glassStroke = Color(0xB3FFFFFF),
    glassShadow = Color(0x26000000),
    glassSelected = Color(0x1A0B0B14),
    dockGlass = Color(0xC7F7F7FA),
    edgeTint = Color(0x99F0F1F6),
    segmentThumb = Color(0xCCFFFFFF),
    switchTrackOff = Color(0xFFB4B4BC),
    sheetGlass = Color(0xE6F7F7FA),
    sheetSolid = Color(0xFFF4F4F7),
    scrim = Color(0x24000000),
    ambientBlue = Color(0x334C8DFF),
    ambientViolet = Color(0x33A78BFA),
    ambientAmber = Color(0x22FFC917),
)

val LocalNanarColors = staticCompositionLocalOf { DarkNanarColors }

/** Shortcut: `Nanar.colors.accent`. */
object Nanar {
    val colors: NanarColors
        @Composable get() = LocalNanarColors.current
}

private val OneUiTypography = Typography(
    displayMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp),
)

@Composable
fun NanartravelTheme(themeMode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val c = if (dark) DarkNanarColors else LightNanarColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentContainer,
            secondary = c.amber, background = c.canvas, onBackground = c.textPrimary,
            surface = c.card, onSurface = c.textPrimary, surfaceVariant = c.cardElevated,
            onSurfaceVariant = c.textSecondary, surfaceContainerLow = c.card, surfaceContainer = c.card,
            surfaceContainerHigh = c.cardElevated, outline = c.divider, outlineVariant = c.divider,
            error = c.delayRed,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentContainer,
            secondary = c.amber, background = c.canvas, onBackground = c.textPrimary,
            surface = c.card, onSurface = c.textPrimary, surfaceVariant = c.cardElevated,
            onSurfaceVariant = c.textSecondary, surfaceContainerLow = c.card, surfaceContainer = c.card,
            surfaceContainerHigh = c.cardElevated, outline = c.divider, outlineVariant = c.divider,
            error = c.delayRed,
        )
    }
    CompositionLocalProvider(LocalNanarColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = OneUiTypography) {
            // Inside MaterialTheme, because it installs its own ripple as the default indication.
            CompositionLocalProvider(LocalIndication provides OneUiIndication, content = content)
        }
    }
}
