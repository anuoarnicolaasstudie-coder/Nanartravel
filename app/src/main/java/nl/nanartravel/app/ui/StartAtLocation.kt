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
import androidx.lifecycle.compose.LifecycleStartEffect
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.ui.planner.PlannerViewModel

/**
 * Makes the Planner open with the GPS position as its origin, and keeps that position current when the traveller
 * comes back to the app.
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

    // Time spent off screen. A rotation loses it, which is right: that is not coming back to the app.
    var stoppedAtMs by remember { mutableLongStateOf(0L) }
    LifecycleStartEffect(plannerVm) {
        if (stoppedAtMs > 0L) plannerVm.onAppResumed(SystemClock.elapsedRealtime() - stoppedAtMs)
        onStopOrDispose { stoppedAtMs = SystemClock.elapsedRealtime() }
    }
}
