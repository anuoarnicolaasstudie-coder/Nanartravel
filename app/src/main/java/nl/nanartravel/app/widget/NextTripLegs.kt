package nl.nanartravel.app.widget

import android.content.Context
import android.widget.RemoteViews
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.lineName

/** The journey as the app's cards draw it: a walk to the first stop, then each ride in its line's colours. */
internal object NextTripLegs {
    private const val MAX_RIDES = 3

    fun fill(context: Context, s: AppStrings, theme: WidgetTheme, views: RemoteViews, journey: Journey) {
        views.removeAllViews(R.id.trip_legs)
        var first = true
        fun gap(text: String? = null) {
            val gap = RemoteViews(context.packageName, R.layout.widget_leg_gap)
            text?.let { gap.setTextViewText(R.id.leg_gap, it) }
            theme.text(gap, R.id.leg_gap) { it.tertiary }
            views.addView(R.id.trip_legs, gap)
        }
        journey.firstMile?.let { walk ->
            val icon = WidgetKit.modeIcon(walk.mode)
            views.addView(R.id.trip_legs, WidgetKit.badge(context, theme, icon, "${walk.durationMin}", null, null))
            first = false
        }
        val rides = journey.transitLegs
        rides.take(MAX_RIDES).forEach { leg ->
            if (!first) gap()
            first = false
            val badge = WidgetKit.badge(
                context,
                theme,
                WidgetKit.modeIcon(leg.mode),
                s.lineName(leg),
                leg.brandColor ?: ACCENT,
                leg.onBrandColor ?: 0xFFFFFFFF,
            )
            views.addView(R.id.trip_legs, badge)
        }
        if (rides.size > MAX_RIDES) gap("+${rides.size - MAX_RIDES}")
    }

    /** A ride without an operator or line colour gets the app's signal accent, as in its journey cards. */
    private const val ACCENT = 0xFF5AA9FF
}
