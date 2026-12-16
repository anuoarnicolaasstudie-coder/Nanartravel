package nl.nanartravel.app.ui.design

import android.animation.ValueAnimator
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.ui.liquid.GlassIntensity
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.atIntensity
import nl.nanartravel.app.ui.liquid.resolveOpticalParams

/**
 * Tokens for [LivingCanvas] colour fields: content-driven glows capped so small text keeps >= 4.5:1 contrast.
 */
@Immutable
data class CanvasFieldTokens(
    val maxAlpha: Float,
    val sheen: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
)

/**
 * Obsidian (dark) and Porcelain (light) palette for Nanartravel 1.0 Liquid One UI.
 * Neutral monochrome glass with ink primary actions and one glacier-blue [signal] colour.
 */
@Immutable
data class NanarDesignColors(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val cardElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val ink: Color,
    val onInk: Color,
    val signal: Color,
    val onSignal: Color,
    val signalContainer: Color,
    val onSignalContainer: Color,
    val onTime: Color,
    val onTimeContainer: Color,
    val onOnTimeContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val onAmberContainer: Color,
    val delayRed: Color,
    val delayRedContainer: Color,
    val onDelayRedContainer: Color,
    val chromeTint: Color,
    val dockTint: Color,
    val panelTint: Color,
    val controlTint: Color,
    val sheetTintShort: Color,
    val sheetTintFull: Color,
    val rimLight: Color,
    val hairline: Color,
    val scrim: Color,
    val canvasFields: CanvasFieldTokens,
) {
    /** Sheet glass tint interpolated from short ([heightFraction] = 0) to full height ([heightFraction] = 1). */
    fun sheetTint(heightFraction: Float): Color =
        lerp(sheetTintShort, sheetTintFull, heightFraction.coerceIn(0f, 1f))

    /** Opaque low-power fallback surface colours matching the active glass theme with zero backdrop bleed. */
    val chromeFallback: Color get() = chromeTint.copy(alpha = 1f)
    val dockFallback: Color get() = dockTint.copy(alpha = 1f)
    val panelFallback: Color get() = panelTint.copy(alpha = 1f)
    val controlFallback: Color get() = controlTint.copy(alpha = 1f)
    val sheetFallback: Color get() = sheetTintFull.copy(alpha = 1f)
    val lensFallback: Color
        get() = if (isDark) {
            Color.White.copy(alpha = 0.14f).compositeOver(chromeFallback)
        } else {
            textPrimary.copy(alpha = 0.10f).compositeOver(chromeFallback)
        }
}

val ObsidianColors = NanarDesignColors(
    isDark = true,
    canvas = Color(0xFF050507),
    card = Color.White.copy(alpha = 0.07f),
    cardElevated = Color.White.copy(alpha = 0.11f),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB4B4BC),
    textTertiary = Color(0xFF9A9AA2),
    ink = Color(0xFFFFFFFF),
    onInk = Color(0xFF000000),
    signal = Color(0xFF5AA9FF),
    onSignal = Color(0xFF000000),
    signalContainer = Color(0xFF5AA9FF).copy(alpha = 0.18f),
    onSignalContainer = Color(0xFF80BDFF),
    onTime = Color(0xFF34D399),
    onTimeContainer = Color(0xFF34D399).copy(alpha = 0.18f),
    onOnTimeContainer = Color(0xFF34D399),
    amber = Color(0xFFFFB547),
    amberContainer = Color(0xFFFFB547).copy(alpha = 0.18f),
    onAmberContainer = Color(0xFFFFB547),
    delayRed = Color(0xFFFF6B61),
    delayRedContainer = Color(0xFFFF6B61).copy(alpha = 0.18f),
    onDelayRedContainer = Color(0xFFFF8F87),
    chromeTint = Color(0xFF1C1C21).copy(alpha = 0.62f),
    dockTint = Color(0xFF1C1C21).copy(alpha = 0.60f),
    panelTint = Color(0xFF1C1C21).copy(alpha = 0.50f),
    controlTint = Color(0xFF1C1C21).copy(alpha = 0.34f),
    sheetTintShort = Color(0xFF111114).copy(alpha = 0.55f),
    sheetTintFull = Color(0xFF111114).copy(alpha = 0.82f),
    rimLight = Color.White.copy(alpha = 0.38f),
    hairline = Color.White.copy(alpha = 0.08f),
    scrim = Color.Black.copy(alpha = 0.35f),
    canvasFields = CanvasFieldTokens(
        maxAlpha = 0.28f,
        sheen = Color.White.copy(alpha = 0.06f),
        primary = Color(0xFF5AA9FF),
        secondary = Color(0xFF8B6CFF),
        tertiary = Color(0xFFFFB547),
    ),
)

val PorcelainColors = NanarDesignColors(
    isDark = false,
    canvas = Color(0xFFF2F3F5),
    card = Color.White.copy(alpha = 0.88f),
    cardElevated = Color(0xFF0F172A).copy(alpha = 0.065f),
    textPrimary = Color(0xFF0A0A0C),
    textSecondary = Color(0xFF45454D),
    textTertiary = Color(0xFF5A5A63),
    ink = Color(0xFF0A0A0C),
    onInk = Color(0xFFFFFFFF),
    signal = Color(0xFF0055C8),
    onSignal = Color(0xFFFFFFFF),
    signalContainer = Color(0xFF0055C8).copy(alpha = 0.18f),
    onSignalContainer = Color(0xFF003E96),
    onTime = Color(0xFF066A36),
    onTimeContainer = Color(0xFF066A36).copy(alpha = 0.18f),
    onOnTimeContainer = Color(0xFF044D27),
    amber = Color(0xFF845000),
    amberContainer = Color(0xFF845000).copy(alpha = 0.18f),
    onAmberContainer = Color(0xFF5E3800),
    delayRed = Color(0xFFB21E29),
    delayRedContainer = Color(0xFFB21E29).copy(alpha = 0.18f),
    onDelayRedContainer = Color(0xFF82121B),
    chromeTint = Color(0xFFF4F7FC).copy(alpha = 0.45f),
    dockTint = Color(0xFFF2F5FB).copy(alpha = 0.40f),
    panelTint = Color(0xFFF3F6FB).copy(alpha = 0.44f),
    controlTint = Color(0xFFEEF2F8).copy(alpha = 0.34f),
    sheetTintShort = Color(0xFFF5F7FB).copy(alpha = 0.52f),
    sheetTintFull = Color(0xFFF7F8FC).copy(alpha = 0.80f),
    rimLight = Color.White.copy(alpha = 0.95f),
    hairline = Color(0xFF0F172A).copy(alpha = 0.10f),
    scrim = Color.Black.copy(alpha = 0.18f),
    canvasFields = CanvasFieldTokens(
        maxAlpha = 0.22f,
        sheen = Color(0xFFE6EEFF).copy(alpha = 0.10f),
        primary = Color(0xFF0055C8),
        secondary = Color(0xFF7C5CFF),
        tertiary = Color(0xFFFFB020),
    ),
)

val NanarTypography = Typography(
    displayMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp),
)

val LocalNanarDesignColors = staticCompositionLocalOf { ObsidianColors }
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalUiDesignStyle = staticCompositionLocalOf { UiDesignStyle.LIQUID_GLASS }

/** Shortcut: `NanarDesign.colors.signal`, `NanarDesign.reducedMotion`, `NanarDesign.designStyle`. */
object NanarDesign {
    val colors: NanarDesignColors
        @Composable @ReadOnlyComposable get() = LocalNanarDesignColors.current

    val reducedMotion: Boolean
        @Composable @ReadOnlyComposable get() = LocalReducedMotion.current

    val designStyle: UiDesignStyle
        @Composable @ReadOnlyComposable get() = LocalUiDesignStyle.current

    val typography: Typography
        get() = NanarTypography
}

/** Tracks Android's animator duration scale; returns true when animators are disabled or scaled to 0. */
@Composable
fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    var reduced by remember {
        mutableStateOf(!ValueAnimator.areAnimatorsEnabled() || ValueAnimator.getDurationScale() == 0f)
    }
    DisposableEffect(Unit) {
        val listener = ValueAnimator.DurationScaleChangeListener { scale ->
            reduced = scale == 0f || !ValueAnimator.areAnimatorsEnabled()
        }
        ValueAnimator.registerDurationScaleChangeListener(listener)
        reduced = !ValueAnimator.areAnimatorsEnabled() || ValueAnimator.getDurationScale() == 0f
        onDispose { ValueAnimator.unregisterDurationScaleChangeListener(listener) }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        reduced = !ValueAnimator.areAnimatorsEnabled() || ValueAnimator.getDurationScale() == 0f
        onPauseOrDispose { }
    }
    return reduced
}

private fun opaqueSurface(fill: Color, canvas: Color): Color =
    if (fill.alpha < 1f) fill.compositeOver(canvas.copy(alpha = 1f)) else fill

fun blurredChromeTint(colors: NanarDesignColors): Color = if (colors.isDark) {
    lerp(colors.canvas.copy(alpha = 1f), opaqueSurface(colors.card, colors.canvas), 0.35f).copy(alpha = 0.72f)
} else {
    opaqueSurface(colors.card, colors.canvas).copy(alpha = 0.82f)
}

fun blurredDockTint(colors: NanarDesignColors): Color = if (colors.isDark) {
    lerp(colors.canvas.copy(alpha = 1f), opaqueSurface(colors.card, colors.canvas), 0.40f).copy(alpha = 0.68f)
} else {
    opaqueSurface(colors.card, colors.canvas).copy(alpha = 0.82f)
}

fun blurredPanelTint(colors: NanarDesignColors): Color =
    opaqueSurface(colors.card, colors.canvas).copy(alpha = if (colors.isDark) 0.72f else 0.84f)

fun blurredControlTint(colors: NanarDesignColors): Color = if (colors.isDark) {
    opaqueSurface(colors.cardElevated, colors.canvas).copy(alpha = 0.56f)
} else {
    opaqueSurface(colors.card, colors.canvas).copy(alpha = 0.76f)
}

fun blurredSheetTintShort(colors: NanarDesignColors): Color =
    opaqueSurface(colors.card, colors.canvas).copy(alpha = if (colors.isDark) 0.76f else 0.86f)

fun blurredSheetTintFull(colors: NanarDesignColors): Color =
    opaqueSurface(colors.card, colors.canvas).copy(alpha = if (colors.isDark) 0.88f else 0.92f)

val NanarDesignColors.blurredPillActiveFill: Color
    get() = if (isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.08f)

val NanarDesignColors.blurredPillActiveBorder: Color
    get() = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)

val NanarDesignColors.blurredCardBorder: Color
    get() = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.08f)

val NanarDesignColors.blurredSolidInkBg: Color
    get() = if (isDark) Color.White else Color(0xFF0F1419)

val NanarDesignColors.blurredSolidInkFg: Color
    get() = if (isDark) Color(0xFF0A0A0C) else Color.White

val NanarDesignColors.blurredBadgeBg: Color
    get() = signal

val NanarDesignColors.blurredBadgeFg: Color
    get() = onSignal

fun NanarGlassPalette.toDesignColors(designStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS): NanarDesignColors {
    val base = if (isDark) ObsidianColors else PorcelainColors
    val floatingBase = when {
        style == GlassThemeStyle.OBSIDIAN -> null
        isDark -> lerp(floatingSurfaceFill.copy(alpha = 1f), surfaceFill.copy(alpha = 1f), 0.35f)
        else -> lerp(floatingSurfaceFill.copy(alpha = 1f), canvas.copy(alpha = 1f), 0.14f)
    }
    val sheetBase = if (style == GlassThemeStyle.OBSIDIAN) null else floatingSurfaceFill.copy(alpha = 1f)
    val liquidColors = base.copy(
        isDark = isDark,
        canvas = canvas,
        card = surfaceFill,
        cardElevated = surfaceFillElevated,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textTertiary = textTertiary,
        ink = if (isDark) base.ink else textPrimary,
        signal = uiAccent,
        onSignal = onUiAccent,
        signalContainer = uiAccentContainer,
        onSignalContainer = uiAccent,
        chromeTint = floatingBase?.copy(alpha = base.chromeTint.alpha) ?: base.chromeTint,
        dockTint = floatingBase?.copy(alpha = base.dockTint.alpha) ?: base.dockTint,
        panelTint = floatingBase?.copy(alpha = base.panelTint.alpha) ?: base.panelTint,
        controlTint = floatingBase?.copy(alpha = base.controlTint.alpha) ?: base.controlTint,
        sheetTintShort = sheetBase?.copy(alpha = base.sheetTintShort.alpha) ?: base.sheetTintShort,
        sheetTintFull = sheetBase?.copy(alpha = base.sheetTintFull.alpha) ?: base.sheetTintFull,
        rimLight = specularRimTop,
        hairline = hairline,
        canvasFields = if (ambientGlow != null) {
            base.canvasFields.copy(
                primary = ambientGlow.primary,
                secondary = ambientGlow.secondary,
                tertiary = uiAccent,
            )
        } else {
            base.canvasFields.copy(maxAlpha = 0f)
        },
    )
    if (!designStyle.isBlurredGlass) return liquidColors
    return liquidColors.copy(
        chromeTint = blurredChromeTint(liquidColors),
        dockTint = blurredDockTint(liquidColors),
        panelTint = blurredPanelTint(liquidColors),
        controlTint = blurredControlTint(liquidColors),
        sheetTintShort = blurredSheetTintShort(liquidColors),
        sheetTintFull = blurredSheetTintFull(liquidColors),
    )
}

@Composable
fun NanarDesignTheme(
    appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    glassThemeStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN,
    designStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
    reducedMotion: Boolean = rememberReducedMotion(),
    content: @Composable () -> Unit,
) {
    val dark = when (appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK_AMOLED -> true
    }
    val palette = resolveGlassPalette(glassThemeStyle, dark)
    val c = palette.toDesignColors(designStyle)
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.signal, onPrimary = c.onSignal, primaryContainer = c.signalContainer,
            onPrimaryContainer = c.onSignalContainer, secondary = c.amber, background = c.canvas,
            onBackground = c.textPrimary, surface = c.card, onSurface = c.textPrimary,
            surfaceVariant = c.cardElevated, onSurfaceVariant = c.textSecondary,
            surfaceContainerLow = c.card, surfaceContainer = c.card, surfaceContainerHigh = c.cardElevated,
            outline = c.hairline, outlineVariant = c.hairline, error = c.delayRed,
        )
    } else {
        lightColorScheme(
            primary = c.signal, onPrimary = c.onSignal, primaryContainer = c.signalContainer,
            onPrimaryContainer = c.onSignalContainer, secondary = c.amber, background = c.canvas,
            onBackground = c.textPrimary, surface = c.card, onSurface = c.textPrimary,
            surfaceVariant = c.cardElevated, onSurfaceVariant = c.textSecondary,
            surfaceContainerLow = c.card, surfaceContainer = c.card, surfaceContainerHigh = c.cardElevated,
            outline = c.hairline, outlineVariant = c.hairline, error = c.delayRed,
        )
    }
    CompositionLocalProvider(
        LocalNanarGlassPalette provides palette,
        LocalNanarDesignColors provides c,
        LocalReducedMotion provides reducedMotion,
        LocalUiDesignStyle provides designStyle,
    ) {
        MaterialTheme(colorScheme = scheme, typography = NanarTypography, content = content)
    }
}

/**
 * Pure Kotlin mirror of [LiquidShader]'s Chrome pipeline: Rec. 709 saturation,
 * luma clamping (`0f..0.30f` dark / `0.65f..1f` light), and chrome tint alpha composite.
 */
fun compositeChromeColor(
    backdrop: Color,
    colors: NanarDesignColors,
    intensity: GlassIntensity = GlassIntensity.BALANCED,
    designStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
): Color {
    val bg = if (backdrop.alpha < 1f) backdrop.compositeOver(colors.canvas) else backdrop
    val sat = resolveOpticalParams(LiquidMaterial.Chrome, designStyle).saturation
    val y = 0.2126f * bg.red + 0.7152f * bg.green + 0.0722f * bg.blue
    val rSat = (y + (bg.red - y) * sat).coerceIn(0f, 1f)
    val gSat = (y + (bg.green - y) * sat).coerceIn(0f, 1f)
    val bSat = (y + (bg.blue - y) * sat).coerceIn(0f, 1f)
    val ySat = 0.2126f * rSat + 0.7152f * gSat + 0.0722f * bSat
    val (minLuma, maxLuma) = when {
        designStyle.isBlurredGlass && colors.isDark -> 0f to 0.24f
        designStyle.isBlurredGlass -> 0.70f to 1f
        colors.isDark -> 0f to 0.30f
        else -> 0.65f to 1f
    }
    val yClamped = ySat.coerceIn(minLuma, maxLuma)
    val clamped = when {
        yClamped < ySat -> {
            val s = yClamped / maxOf(ySat, 0.0001f)
            Color(rSat * s, gSat * s, bSat * s, 1f)
        }
        yClamped > ySat -> {
            val t = (yClamped - ySat) / maxOf(1f - ySat, 0.0001f)
            lerp(Color(rSat, gSat, bSat, 1f), Color.White, t)
        }
        else -> Color(rSat, gSat, bSat, 1f)
    }
    val tint = if (designStyle.isBlurredGlass) blurredChromeTint(colors) else colors.chromeTint
    return tint.atIntensity(intensity).compositeOver(clamped)
}
