package nl.nanartravel.app.ui.shell

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.alerts.INTERACTIVE_LIVE_CHECK_TIMEOUT_MS
import nl.nanartravel.app.alerts.liveVersionOf
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.StationFacilities
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LocalLiquidSnackbar
import nl.nanartravel.app.ui.map.VehicleFix
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.ui.trips.ScheduledTripsViewModel
import nl.nanartravel.app.util.locationRefusedForGood
import nl.nanartravel.app.util.nlNow
import nl.nanartravel.app.util.openAppSettings

@Immutable
class ShellPermissionActions(
    val requestNotificationPermissionIfNeeded: () -> Unit,
    val requestTestReminder: (Journey) -> Unit,
    val notifyUnavailable: (String) -> Unit,
    val requestLocationThen: (() -> Unit) -> Unit = { it() },
)

@Composable
fun rememberShellPermissionActions(
    container: AppContainer,
    tripsVm: ScheduledTripsViewModel,
): ShellPermissionActions {
    val context = LocalContext.current
    val s = currentStrings
    val snackbar = LocalLiquidSnackbar.current
    var pendingTestReminder by remember { mutableStateOf<Journey?>(null) }
    var pendingLocationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            pendingTestReminder?.let { journey ->
                if (granted) {
                    tripsVm.testReminder(journey)
                } else if (snackbar != null) {
                    snackbar.show(s.notificationsOff, isError = true)
                } else {
                    Toast.makeText(context, s.notificationsOff, Toast.LENGTH_LONG).show()
                }
                pendingTestReminder = null
            }
        },
    )

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { granted ->
            val action = pendingLocationAction
            pendingLocationAction = null
            if (granted.values.any { it }) {
                action?.invoke()
            } else if (context.locationRefusedForGood()) {
                if (snackbar != null) {
                    snackbar.show(s.allowLocationInSettings, isError = true)
                } else {
                    Toast.makeText(context, s.allowLocationInSettings, Toast.LENGTH_LONG).show()
                }
                context.openAppSettings()
            } else {
                if (snackbar != null) {
                    snackbar.show(s.locationUnavailable, isError = true)
                } else {
                    Toast.makeText(context, s.locationUnavailable, Toast.LENGTH_LONG).show()
                }
            }
        },
    )

    return remember(container, tripsVm, snackbar, s, context) {
        val requestNotif = {
            if (!container.notifier.canNotify()) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        ShellPermissionActions(
            requestNotificationPermissionIfNeeded = requestNotif,
            requestTestReminder = { journey ->
                if (container.notifier.canNotify()) {
                    tripsVm.testReminder(journey)
                } else {
                    pendingTestReminder = journey
                    requestNotif()
                }
            },
            notifyUnavailable = { message ->
                if (snackbar != null) {
                    snackbar.show(message, isError = true)
                } else {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            },
            requestLocationThen = { action ->
                if (container.locationTracker.hasPermission()) {
                    action()
                } else {
                    pendingLocationAction = action
                    locationPermissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                }
            },
        )
    }
}

@Composable
fun rememberJourneyTripControls(
    container: AppContainer,
    tripsVm: ScheduledTripsViewModel,
    scheduledTrips: List<ScheduledTrip>,
    activeTrip: Journey?,
    permissions: ShellPermissionActions,
): JourneyTripControls = remember(container, tripsVm, scheduledTrips, activeTrip, permissions) {
    JourneyTripControls(
        trips = scheduledTrips,
        onToggleSaved = tripsVm::toggleSaved,
        onSetReminder = { journey, minutes ->
            if (minutes != null) permissions.requestNotificationPermissionIfNeeded()
            tripsVm.setReminder(journey, minutes)
        },
        onSetTransferAlerts = { journey, enabled ->
            if (enabled) permissions.requestNotificationPermissionIfNeeded()
            tripsVm.setTransferAlerts(journey, enabled)
        },
        onTestReminder = permissions.requestTestReminder,
        activeJourneyId = activeTrip?.id,
        activeJourney = activeTrip,
        refreshJourney = { journey, options ->
            // Asked for by hand: the sources are asked again, whatever the cache holds.
            container.transit.expireJourneys()
            liveVersionOf(
                journey = journey,
                container = container,
                options = options,
                timeoutMs = INTERACTIVE_LIVE_CHECK_TIMEOUT_MS,
            )?.also { live ->
                if (container.activeTrip.active.value?.id == journey.id) {
                    container.activeTrip.showLive(live, nlNow())
                }
            }
        },
        onStartTrip = { journey ->
            permissions.requestNotificationPermissionIfNeeded()
            container.activeTrip.start(journey)
        },
        onStopTrip = container.activeTrip::stop,
        loadTrainComposition = { trainNumber ->
            withContext(Dispatchers.IO) {
                runCatching { container.trainInfo.getComposition(trainNumber) }.getOrNull()
                    ?.let(TrainDetails::ofComposition)
            }
        },
        // One request gives both the position and the heading of every train.
        loadVehicles = {
            withContext(Dispatchers.IO) {
                runCatching { container.trainInfo.getVehicles() }.getOrNull()
                    ?.payload?.treinen.orEmpty()
                    .mapNotNull { v ->
                        val num = v.treinNummer?.toString() ?: return@mapNotNull null
                        val lat = v.lat ?: return@mapNotNull null
                        val lng = v.lng ?: return@mapNotNull null
                        num to VehicleFix(GeoPoint(lat, lng), v.richting?.toFloat())
                    }
                    .toMap()
            }
        },
        loadLegShape = { leg ->
            withContext(Dispatchers.IO) { container.trackShapes.shapeOf(leg) }
        },
        loadStationFacilities = { station ->
            val code = (station.nsCode ?: station.id.takeIf { it.length <= 5 && it.all(Char::isLetter) })?.uppercase()
            if (code == null) {
                null
            } else {
                withContext(Dispatchers.IO) {
                    StationFacilities.of(
                        runCatching { container.trainInfo.getOvFiets(code) }.getOrNull(),
                        runCatching { container.trainInfo.getStationPlaces(query = station.name) }.getOrNull(),
                    )
                }
            }
        },
    )
}
