package nl.nanartravel.app.alerts

import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.util.hhmm

/** What the ongoing trip notification says for one [TripStep]. Pure, so it is unit-tested with the steps. */
data class TripNotificationText(val title: String, val text: String)

object TripNotificationTexts {
    fun of(journey: Journey, step: TripStep, s: AppStrings): TripNotificationText {
        val leg = step.leg
        return when {
                step.kind == TripStepKind.ARRIVED || leg == null -> TripNotificationText(s.tripArrivedTitle, journey.to.name)
                step.kind == TripStepKind.GO_TO_STOP -> TripNotificationText(
                    s.tripGoToStopTitle(leg.from.name),
                    s.boardingSentence(leg.lineName, leg.direction, leg.actualDeparture.hhmm(), leg.departurePlatform),
                )
                step.kind == TripStepKind.BOARD -> TripNotificationText(
                    s.tripBoardTitle(leg.lineName, leg.direction),
                    s.boardingSentence(leg.lineName, leg.direction, leg.actualDeparture.hhmm(), leg.departurePlatform),
                )
                step.kind == TripStepKind.TRANSFER -> TripNotificationText(
                    s.tripTransferTitle(leg.from.name),
                    s.boardingSentence(leg.lineName, leg.direction, leg.actualDeparture.hhmm(), leg.departurePlatform),
                )
                !leg.isTransit -> TripNotificationText(s.tripWalkTitle(leg.to.name), leg.actualArrival.hhmm())
                else -> TripNotificationText(
                    s.tripMovingTitle(leg.lineName, leg.direction),
                    s.tripGetOffText(leg.to.name, leg.actualArrival.hhmm(), leg.arrivalPlatform),
                )
        }
    }
}
