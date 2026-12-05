package nl.nanartravel.app.widget

import android.content.Context
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.onBrandColorFor
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.widget

/** One departure, as a row on the app's board: badge, destination, platform, planned time and delay. */
internal object BoardRow {
    fun render(context: Context, s: AppStrings, theme: WidgetTheme, d: Departure): RemoteViews {
        val row = RemoteViews(context.packageName, R.layout.widget_board_row)
        val lineColor = d.routeColor ?: d.operator.brandColor
        val ink = d.routeColor?.let(::onBrandColorFor) ?: d.operator.onBrandColor
        row.addView(R.id.row_badge, WidgetKit.badge(context, theme, WidgetKit.modeIcon(d.mode), d.badgeLabel, lineColor, ink))

        row.setTextViewText(R.id.row_destination, d.destination)
        theme.text(row, R.id.row_destination) { if (d.cancelled) it.tertiary else it.primary }

        if (d.platform.isBlank() || d.platform == "—") {
            row.setViewVisibility(R.id.row_platform, View.GONE)
        } else {
            row.setTextViewText(R.id.row_platform, d.platform)
            theme.chip(row, R.id.row_platform)
            theme.text(row, R.id.row_platform) { if (d.platformChanged) it.amber else it.secondary }
        }

        row.setTextViewText(R.id.row_time, departureTime(d))
        theme.text(row, R.id.row_time) { if (d.cancelled) it.red else it.primary }
        if (d.cancelled) {
            row.setInt(R.id.row_time, "setPaintFlags", Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG)
        }
        val note = when {
            d.cancelled -> s.cancelledLabel
            d.delayMin > 0 -> s.widget.delay(d.delayMin)
            else -> null
        }
        if (note != null) {
            row.setViewVisibility(R.id.row_delay, View.VISIBLE)
            row.setTextViewText(R.id.row_delay, note)
            theme.text(row, R.id.row_delay) {
                if (d.cancelled || d.delayMin > MINOR_DELAY_MINUTES) it.red else it.amber
            }
        }
        return row
    }
}
