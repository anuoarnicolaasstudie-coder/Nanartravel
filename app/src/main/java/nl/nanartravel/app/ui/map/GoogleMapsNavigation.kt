package nl.nanartravel.app.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.i18n.currentStrings

private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

internal fun googleNavigationUri(target: GeoPoint, mode: TransitMode): String {
    val travelMode = if (mode == TransitMode.BIKE) "b" else "w"
    return "google.navigation:q=${target.lat},${target.lng}&mode=$travelMode"
}

internal fun googleMapsWebUrl(target: GeoPoint, mode: TransitMode): String {
    val travelMode = if (mode == TransitMode.BIKE) "bicycling" else "walking"
    return "https://www.google.com/maps/dir/?api=1&destination=${target.lat},${target.lng}&travelmode=$travelMode"
}

/**
 * Starts turn-by-turn navigation in the Google Maps app, or in the browser when it is not installed.
 * Handles the failure instead of checking first: that check needs a `<queries>` entry since Android 11.
 */
fun openGoogleMapsNavigation(context: Context, target: GeoPoint, mode: TransitMode, noAppMessage: String) {
    val app = Intent(Intent.ACTION_VIEW, Uri.parse(googleNavigationUri(target, mode)))
        .setPackage(GOOGLE_MAPS_PACKAGE)
    try {
        context.startActivity(app)
    } catch (_: ActivityNotFoundException) {
        val browser = Intent(Intent.ACTION_VIEW, Uri.parse(googleMapsWebUrl(target, mode)))
        try {
            context.startActivity(browser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, noAppMessage, Toast.LENGTH_SHORT).show()
        }
    }
}

/** The lively "Navigeer in Google Maps" pill. */
@Composable
fun NavigateInMapsPill(target: GeoPoint, mode: TransitMode, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val s = currentStrings
    OneUiButton(
        text = s.navigateInGoogleMaps,
        onClick = { openGoogleMapsNavigation(context, target, mode, s.noMapsApp) },
        icon = Icons.Rounded.Navigation,
        modifier = modifier,
    )
}
