package nl.nanartravel.app.ui

import android.Manifest
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.ui.departures.DeparturesViewModel
import nl.nanartravel.app.ui.planner.PlannerViewModel

private const val FOREGROUND_GPS_REFRESH_MS = 45_000L

/**
 * Makes the Planner open with the GPS position as its origin, and keeps that position current while in the foreground
 * and when the traveller comes back to the app.
 *
 * The location permission is asked for once, at the very first start. After a refusal the app never asks again by
 * itself: the location chip in the search card still does.
 *
 * @param arrivedWithDestination the app was opened by a reminder or a shortcut that says where to go, so the
 * search is left alone.
 */
@Composable
fun StartAtCurrentLocationEffect(
    container: AppContainer,
    plannerVm: PlannerViewModel,
    arrivedWithDestination: Boolean,
    departuresVm: DeparturesViewModel? = null,
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) plannerVm.startAtCurrentLocation(again = true)
    }

    LaunchedEffect(Unit) {
        when {
            arrivedWithDestination -> plannerVm.skipStartAtCurrentLocation()
            !container.settings.startAtCurrentLocation.value -> Unit
            container.locationTracker.hasPermission() -> plannerVm.startAtCurrentLocation()
            !container.settings.locationPromptShown -> {
                container.settings.locationPromptShown = true
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, plannerVm) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(FOREGROUND_GPS_REFRESH_MS)
                plannerVm.refreshActiveGpsIfNeeded()
            }
        }
    }

    // Time spent off screen. A rotation loses it, which is right: that is not coming back to the app.
    var stoppedAtMs by remember { mutableLongStateOf(0L) }
    LifecycleStartEffect(plannerVm, departuresVm) {
        if (stoppedAtMs > 0L) {
            val awayMs = SystemClock.elapsedRealtime() - stoppedAtMs
            plannerVm.onAppResumed(awayMs)
            departuresVm?.onAppResumed(awayMs)
        }
        onStopOrDispose { stoppedAtMs = SystemClock.elapsedRealtime() }
    }
}
