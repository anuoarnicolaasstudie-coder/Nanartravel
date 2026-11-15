package nl.nanartravel.app.ui.design

import androidx.compose.ui.graphics.Color

/**
 * Protected Dutch transit brand colors that remain invariant across all themes and appearance modes.
 *
 * Rules:
 * - NS Train Pills: Background #FFC917 (NS Yellow), Content #003082 (NS Navy).
 * - Regional Bus Pills: Blue lines #0284C7, Green lines #16A34A (with #FFFFFF text/icons).
 * - Semantic Status Indicators: On-time #22C55E, Delay #F59E0B, Disruption/Cancellation #EF4444.
 *
 * These brand and safety constants must never be tinted or altered by theme palette selections.
 */
object DutchTransitBrand {
    // NS Train Brand
    val NsYellow = Color(0xFFFFC917)
    val NsNavy = Color(0xFF003082)

    // Regional Bus Brand
    val RegionalBusBlue = Color(0xFF0284C7)
    val RegionalBusGreen = Color(0xFF16A34A)
    val White = Color(0xFFFFFFFF)

    // Semantic Status Indicators
    val StatusOnTime = Color(0xFF22C55E)
    val StatusDelay = Color(0xFFF59E0B)
    val StatusDisruption = Color(0xFFEF4444)

    // RGBA / ARGB Long constants for models and route color matching
    const val NS_YELLOW_ARGB = 0xFFFFC917L
    const val NS_NAVY_ARGB = 0xFF003082L
    const val REGIONAL_BUS_BLUE_ARGB = 0xFF0284C7L
    const val REGIONAL_BUS_GREEN_ARGB = 0xFF16A34AL
    const val STATUS_ON_TIME_ARGB = 0xFF22C55EL
    const val STATUS_DELAY_ARGB = 0xFFF59E0BL
    const val STATUS_DISRUPTION_ARGB = 0xFFEF4444L
}
