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
import nl.nanartravel.app.ui.i18n.liquid
import nl.nanartravel.app.ui.i18n.widget

internal enum class WidgetTone {
    PRIMARY,
    SECONDARY,
    TERTIARY,
    AMBER,
    RED,
    GREEN,
}

internal fun WidgetPalette.colorFor(tone: WidgetTone): Int = when (tone) {
    WidgetTone.PRIMARY -> primary
    WidgetTone.SECONDARY -> secondary
    WidgetTone.TERTIARY -> tertiary
    WidgetTone.AMBER -> amber
    WidgetTone.RED -> red
    WidgetTone.GREEN -> green
}

internal data class BoardRowDisplay(
    val timeText: String,
    val timeTone: WidgetTone,
    val strikeTime: Boolean,
    val note: String?,
    val noteTone: WidgetTone,
)

internal fun boardRowDisplay(d: Departure, s: AppStrings): BoardRowDisplay {
    val timeText = departureTime(d)
    return when {
        d.cancelled -> BoardRowDisplay(
            timeText = timeText,
            timeTone = WidgetTone.RED,
            strikeTime = true,
            note = s.cancelledLabel,
            noteTone = WidgetTone.RED,
        )
        d.departed -> BoardRowDisplay(
            timeText = timeText,
            timeTone = WidgetTone.TERTIARY,
            strikeTime = false,
            note = s.departedLabel,
            noteTone = WidgetTone.RED,
        )
        d.delayMin < 0 -> BoardRowDisplay(
            timeText = timeText,
            timeTone = WidgetTone.RED,
            strikeTime = false,
            note = s.widget.delay(d.delayMin),
            noteTone = WidgetTone.RED,
        )
        d.delayMin > MINOR_DELAY_MINUTES -> BoardRowDisplay(
            timeText = timeText,
            timeTone = WidgetTone.RED,
            strikeTime = false,
            note = s.widget.delay(d.delayMin),
            noteTone = WidgetTone.RED,
        )
        d.delayMin > 0 -> BoardRowDisplay(
            timeText = timeText,
            timeTone = WidgetTone.AMBER,
            strikeTime = false,
            note = s.widget.delay(d.delayMin),
            noteTone = WidgetTone.AMBER,
        )
        !d.isRealTime -> BoardRowDisplay(
            timeText = timeText,
            timeTone = WidgetTone.PRIMARY,
            strikeTime = false,
            note = s.liquid.scheduledOnlyLabel,
            noteTone = WidgetTone.TERTIARY,
        )
        else -> BoardRowDisplay(
            timeText = timeText,
            timeTone = WidgetTone.PRIMARY,
            strikeTime = false,
            note = null,
            noteTone = WidgetTone.SECONDARY,
        )
    }
}

/** One departure, as a row on the app's board: badge, destination, platform, live time and status. */
internal object BoardRow {
    fun render(context: Context, s: AppStrings, theme: WidgetTheme, d: Departure): RemoteViews {
        val row = RemoteViews(context.packageName, R.layout.widget_board_row)
        val lineColor = d.routeColor ?: d.operator.brandColor
        val ink = d.routeColor?.let(::onBrandColorFor) ?: d.operator.onBrandColor
        row.addView(R.id.row_badge, WidgetKit.badge(context, theme, WidgetKit.modeIcon(d.mode), d.badgeLabel, lineColor, ink))

        row.setTextViewText(R.id.row_destination, d.destination)
        theme.text(row, R.id.row_destination) { if (d.cancelled || d.departed) it.tertiary else it.primary }

        if (d.platform.isBlank() || d.platform == "—") {
            row.setViewVisibility(R.id.row_platform, View.GONE)
        } else {
            row.setTextViewText(R.id.row_platform, d.platform)
            theme.chip(row, R.id.row_platform)
            theme.text(row, R.id.row_platform) { if (d.platformChanged) it.amber else it.secondary }
        }

        val display = boardRowDisplay(d, s)
        row.setTextViewText(R.id.row_time, display.timeText)
        theme.text(row, R.id.row_time) { it.colorFor(display.timeTone) }
        if (display.strikeTime) {
            row.setInt(R.id.row_time, "setPaintFlags", Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG)
        }
        if (display.note != null) {
            row.setViewVisibility(R.id.row_delay, View.VISIBLE)
            row.setTextViewText(R.id.row_delay, display.note)
            theme.text(row, R.id.row_delay) { it.colorFor(display.noteTone) }
        } else {
            row.setViewVisibility(R.id.row_delay, View.GONE)
        }
        return row
    }
}
