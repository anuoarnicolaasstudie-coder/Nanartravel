package nl.nanartravel.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.widget.RemoteViews
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.TransitMode

internal object WidgetKit {
    /**
     * One layout per size class: the launcher gets them all and picks while the traveller resizes. [sizes] are in dp,
     * smallest first.
     */
    fun responsive(
        sizes: List<SizeF>,
        build: (SizeF) -> RemoteViews,
    ): RemoteViews = RemoteViews(sizes.associateWith(build))

    /** Opens the app with a per-widget unique request code so stacked widgets never collide. */
    fun openApp(
        context: Context,
        appWidgetId: Int,
        slot: Int,
        configure: Intent.() -> Unit = {},
    ): PendingIntent? = openApp(
        context = context,
        code = requestCodeFor(appWidgetId, slot),
        configure = configure,
    )

    /** Opens the app, returning null in layout preview environments where PendingIntent is stubbed. */
    fun openApp(context: Context, code: Int, configure: Intent.() -> Unit = {}): PendingIntent? =
        PendingIntent.getActivity(
            context,
            code,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .apply(configure),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun setClick(views: RemoteViews, id: Int, intent: PendingIntent?) {
        if (intent != null) views.setOnClickPendingIntent(id, intent)
    }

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
        val intent = redrawIntent(context, action) ?: return
        alarms.setWindow(AlarmManager.RTC, atMillis, 60_000L, intent)
    }

    fun cancelRedraw(context: Context, action: String) {
        val intent = redrawIntent(context, action) ?: return
        context.getSystemService(AlarmManager::class.java)?.cancel(intent)
    }

    fun redrawIntent(context: Context, action: String): PendingIntent? = PendingIntent.getBroadcast(
        context,
        action.hashCode(),
        Intent(context, WidgetRedrawReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Broadcast action scoped to a single [appWidgetId] (e.g. flip direction or refresh one widget). */
    fun widgetActionIntent(context: Context, action: String, appWidgetId: Int): PendingIntent? =
        PendingIntent.getBroadcast(
            context,
            action.hashCode() * 31 + appWidgetId,
            Intent(context, WidgetRedrawReceiver::class.java)
                .setAction(action)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun requestCodeFor(appWidgetId: Int, slot: Int): Int {
        val base = if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) 10_000 else appWidgetId
        return base * 16 + slot
    }
}
