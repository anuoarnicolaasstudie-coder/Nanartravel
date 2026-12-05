package nl.nanartravel.app.alerts

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import nl.nanartravel.app.MainActivity
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Station

/** The PendingIntents of the trip notifications, each with its own request code so they never overwrite each other. */
internal object TripIntents {
    fun tick(context: Context): PendingIntent = broadcast(context, TripReceiver.ACTION_TICK, 1)

    /** Opens the app straight onto the currently running trip's detail sheet. */
    fun openActiveTrip(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        OPEN_ACTIVE_TRIP_REQUEST_CODE,
        Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_OPEN_ACTIVE_TRIP, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun actions(context: Context, from: Station, to: Station) = TripActions(
        stop = broadcast(context, TripReceiver.ACTION_STOP, 2),
        refresh = broadcast(context, TripReceiver.ACTION_REFRESH, 5),
        takeAlternative = broadcast(context, TripReceiver.ACTION_TAKE_ALTERNATIVE, 3),
        notMissed = broadcast(context, TripReceiver.ACTION_NOT_MISSED, 6),
        otherTrips = plan(context, from, to),
    )

    /** Opens the Planner from [from] to [to], now: the other trips after a missed ride. */
    private fun plan(context: Context, from: Station, to: Station): PendingIntent = PendingIntent.getActivity(
        context,
        4,
        Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_PLAN_FROM, JourneyCodec.encodeStation(from))
            .putExtra(MainActivity.EXTRA_PLAN_TO, JourneyCodec.encodeStation(to)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun broadcast(context: Context, action: String, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, TripReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private const val OPEN_ACTIVE_TRIP_REQUEST_CODE = 7
}
