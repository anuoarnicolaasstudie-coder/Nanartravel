package nl.nanartravel.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.TransitMode

internal object WidgetKit {
    /**
     * One layout per size class. From Android 12 the launcher gets them all and picks while the traveller resizes;
     * before that the widget's current size picks one. [sizes] are in dp, smallest first.
     */
    fun responsive(
        manager: AppWidgetManager,
        id: Int,
        sizes: List<SizeF>,
        build: (SizeF) -> RemoteViews,
    ): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return RemoteViews(sizes.associateWith(build))
        val options = manager.getAppWidgetOptions(id)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val fits = sizes.lastOrNull { it.width <= width && it.height <= height } ?: sizes.first()
        return build(fits)
    }

    /** Opens the app. [code] keeps the PendingIntents of different taps apart. */
    fun openApp(context: Context, code: Int, configure: Intent.() -> Unit = {}): PendingIntent =
        PendingIntent.getActivity(
            context,
            code,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .apply(configure),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun modeIcon(mode: TransitMode): Int = when (mode) {
        TransitMode.INTERCITY, TransitMode.SPRINTER -> R.drawable.ic_widget_train
        TransitMode.METRO -> R.drawable.ic_widget_metro
        TransitMode.TRAM -> R.drawable.ic_widget_tram
        TransitMode.BUS -> R.drawable.ic_widget_bus
        TransitMode.WALK, TransitMode.BIKE -> R.drawable.ic_widget_walk
    }

    /** A line badge in the line's own colour, or a walk in a neutral capsule when [lineColor] is null. */
    fun badge(
        context: Context,
        theme: WidgetTheme,
        icon: Int,
        label: String,
        lineColor: Long?,
        onLineColor: Long?,
    ): RemoteViews = RemoteViews(context.packageName, R.layout.widget_leg_badge).apply {
        setTextViewText(R.id.badge_label, label)
        setImageViewResource(R.id.badge_icon, icon)
        if (lineColor != null) {
            val ink = (onLineColor ?: 0xFFFFFFFF).toInt()
            setInt(R.id.badge_bg, "setColorFilter", lineColor.toInt())
            setTextColor(R.id.badge_label, ink)
            setInt(R.id.badge_icon, "setColorFilter", ink)
        } else {
            theme.tint(this, R.id.badge_bg) { it.walkPill }
            theme.text(this, R.id.badge_label) { it.primary }
            theme.tint(this, R.id.badge_icon) { it.secondary }
        }
    }

    /**
     * Redraws a widget around [atMillis], when what it shows has left. A non-waking alarm: with the screen off it
     * waits until the phone wakes, so a widget nobody looks at costs nothing. Inexact, within a minute.
     */
    fun scheduleRedraw(context: Context, action: String, atMillis: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        alarms.setWindow(AlarmManager.RTC, atMillis, 60_000L, redrawIntent(context, action))
    }

    fun cancelRedraw(context: Context, action: String) {
        context.getSystemService(AlarmManager::class.java)?.cancel(redrawIntent(context, action))
    }

    fun redrawIntent(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        action.hashCode(),
        Intent(context, WidgetRedrawReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
