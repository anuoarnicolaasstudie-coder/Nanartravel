package nl.nanartravel.app.widget

import android.content.Context
import android.util.SizeF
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
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.i18n.DutchStrings

private val previewTime = LocalDateTime.of(2026, 11, 13, 8, 25)

private fun previewTripState(): TripState {
    val repo = MockTransitRepository()
    val ut = repo.station("ut")!!
    val ehv = repo.station("ehv")!!
    val route = SavedRoute(1L, ut, ehv, pinned = true, platformAlerts = true)
    val journeys = JourneyPlanner(repo).plan("ut", "ehv", previewTime, TimeMode.DEPART)
    return TripState.Ready(
        route = route,
        journey = journeys.first(),
        alternatives = journeys.drop(1).take(2),
    )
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
    glassStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN,
    render: (Context, WidgetTheme) -> RemoteViews,
) {
    val backdrop = if (appearanceMode == AppearanceMode.DARK_AMOLED) Color(0xFF0A192F) else Color(0xFFDCE6F2)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
            .padding(16.dp),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val theme = WidgetTheme.of(
                    context = ctx,
                    appAppearance = appearanceMode,
                    appGlassStyle = glassStyle,
                )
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
private fun NextTripWidgetPreview(
    appearanceMode: AppearanceMode,
    size: SizeF = TripSizeClass.CARD_4X2.size,
    glassStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN,
) {
    val state = remember { previewTripState() }
    WidgetRemotePreview(appearanceMode, glassStyle) { ctx, theme ->
        NextTripViews.render(ctx, DutchStrings, theme, state, size)
    }
}

@Composable
private fun DeparturesWidgetPreview(
    appearanceMode: AppearanceMode,
    size: SizeF = BoardViews.SIZES[3],
    glassStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN,
) {
    val state = remember { previewBoardState() }
    WidgetRemotePreview(appearanceMode, glassStyle) { ctx, theme ->
        BoardViews.render(ctx, DutchStrings, theme, state, size)
    }
}

@Preview(name = "NextTrip 2x1 Pill", widthDp = 160, heightDp = 96)
@Composable
fun NextTripWidgetPillPreview() = NextTripWidgetPreview(AppearanceMode.DARK_AMOLED, TripSizeClass.PILL_2X1.size)

@Preview(name = "NextTrip 4x1 Bar", widthDp = 340, heightDp = 104)
@Composable
fun NextTripWidgetBarPreview() = NextTripWidgetPreview(AppearanceMode.DARK_AMOLED, TripSizeClass.BAR_4X1.size)

@Preview(name = "NextTrip 4x2 Light", widthDp = 340, heightDp = 204)
@Composable
fun NextTripWidgetLightPreview() = NextTripWidgetPreview(AppearanceMode.LIGHT, TripSizeClass.CARD_4X2.size)

@Preview(name = "NextTrip 4x2 Dark", widthDp = 340, heightDp = 204)
@Composable
fun NextTripWidgetDarkPreview() = NextTripWidgetPreview(AppearanceMode.DARK_AMOLED, TripSizeClass.CARD_4X2.size)

@Preview(name = "NextTrip 4x4 Expanded Cobalt", widthDp = 340, heightDp = 320)
@Composable
fun NextTripWidgetExpandedPreview() =
    NextTripWidgetPreview(AppearanceMode.DARK_AMOLED, TripSizeClass.EXPANDED_4X4.size, GlassThemeStyle.COBALT)

@Preview(name = "Departures 2x2 Compact", widthDp = 190, heightDp = 160)
@Composable
fun DeparturesWidgetCompactPreview() = DeparturesWidgetPreview(AppearanceMode.DARK_AMOLED, BoardViews.COMPACT_2X2)

@Preview(name = "Departures Widget Light", widthDp = 340, heightDp = 240)
@Composable
fun DeparturesWidgetLightPreview() = DeparturesWidgetPreview(AppearanceMode.LIGHT)

@Preview(name = "Departures Widget Dark", widthDp = 340, heightDp = 240)
@Composable
fun DeparturesWidgetDarkPreview() = DeparturesWidgetPreview(AppearanceMode.DARK_AMOLED)
