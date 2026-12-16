package nl.nanartravel.app.ui.design

/** Top-level UI design language selectable in Settings, orthogonal to AppearanceMode and GlassThemeStyle. */
enum class UiDesignStyle {
    /** Tactile 3D aquamorphic glass: edge refraction, magnifying lens pills, wandering rims, bouncy springs. */
    LIQUID_GLASS,

    /** Android X smoked blurred glass: heavy distortion-free blur, crisp 1dp specular borders, flat active pills, taut motion. */
    BLURRED_GLASS,
}

val UiDesignStyle.isBlurredGlass: Boolean
    get() = this == UiDesignStyle.BLURRED_GLASS
