package nl.nanartravel.app.widget

import android.content.Context
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.i18n.DutchStrings

private val previewTime = LocalDateTime.of(2026, 11, 13, 8, 25)

private fun previewTripState(): TripState {
    val repo = MockTransitRepository()
    val ut = repo.station("ut")!!
    val ehv = repo.station("ehv")!!
    val route = SavedRoute(1L, ut, ehv, pinned = true, platformAlerts = true)
    val journey = JourneyPlanner(repo).plan("ut", "ehv", previewTime, TimeMode.DEPART).first()
    return TripState.Ready(route = route, journey = journey)
}

private fun previewBoardState(): BoardState {
    val repo = MockTransitRepository()
    val ut = repo.station("ut")!!
    val departures = repo.departures(ut.id, previewTime, limit = 6)
    return BoardState.Ready(
        station = ut,
        departures = departures,
        updatedAt = "08:25",
        offline = false,
    )
}

@Composable
private fun WidgetRemotePreview(
    appearanceMode: AppearanceMode,
    render: (Context, WidgetTheme) -> RemoteViews,
) {
    val backdrop = if (appearanceMode == AppearanceMode.DARK_AMOLED) Color(0xFF050507) else Color(0xFFF2F3F5)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
            .padding(16.dp),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val theme = WidgetTheme.of(ctx, appearanceMode)
                val views = render(ctx, theme)
                FrameLayout(ctx).apply {
                    addView(
                        views.apply(ctx, this),
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun NextTripWidgetPreview(appearanceMode: AppearanceMode) {
    val state = remember { previewTripState() }
    WidgetRemotePreview(appearanceMode) { ctx, theme ->
        NextTripViews.render(ctx, DutchStrings, theme, state, NextTripViews.LARGE)
    }
}

@Composable
private fun DeparturesWidgetPreview(appearanceMode: AppearanceMode) {
    val state = remember { previewBoardState() }
    WidgetRemotePreview(appearanceMode) { ctx, theme ->
        BoardViews.render(ctx, DutchStrings, theme, state, BoardViews.SIZES[2])
    }
}

@Preview(name = "NextTrip Widget Light", widthDp = 320, heightDp = 204)
@Composable
fun NextTripWidgetLightPreview() = NextTripWidgetPreview(AppearanceMode.LIGHT)

@Preview(name = "NextTrip Widget Dark", widthDp = 320, heightDp = 204)
@Composable
fun NextTripWidgetDarkPreview() = NextTripWidgetPreview(AppearanceMode.DARK_AMOLED)

@Preview(name = "Departures Widget Light", widthDp = 320, heightDp = 240)
@Composable
fun DeparturesWidgetLightPreview() = DeparturesWidgetPreview(AppearanceMode.LIGHT)

@Preview(name = "Departures Widget Dark", widthDp = 320, heightDp = 240)
@Composable
fun DeparturesWidgetDarkPreview() = DeparturesWidgetPreview(AppearanceMode.DARK_AMOLED)
