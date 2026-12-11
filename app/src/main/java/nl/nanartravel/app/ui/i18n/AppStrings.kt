package nl.nanartravel.app.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val label: String) {
    NL("nl", "Nederlands"),
    EN("en", "English"),
}

@Immutable
class AppStrings(
    val common: CommonStrings,
    val planner: PlannerStrings,
    val departures: DeparturesStrings,
    val saved: SavedStrings,
    val settings: SettingsStrings,
    val journey: JourneyStrings,
    val alerts: AlertsStrings,
) {
    val language: AppLanguage get() = common.language
    val tabPlanner: String get() = common.tabPlanner
    val tabDepartures: String get() = common.tabDepartures
    val tabSaved: String get() = common.tabSaved
    val tabSettings: String get() = common.tabSettings
    val fromLabel: String get() = planner.fromLabel
    val toLabel: String get() = planner.toLabel
    val swapLabel: String get() = planner.swapLabel
    val saveRouteLabel: String get() = planner.saveRouteLabel
    val routeSavedLabel: String get() = planner.routeSavedLabel
    val startOption: String get() = planner.startOption
    val endOption: String get() = planner.endOption
    val optionsTitle: String get() = planner.optionsTitle
    val optionsHeading: String get() = planner.optionsHeading
    val accessibleTripTitle: String get() = planner.accessibleTripTitle
    val accessibleTripSubtitle: String get() = planner.accessibleTripSubtitle
    val stopsNearbyTitle: String get() = planner.stopsNearbyTitle
    val stopsNearbySubtitle: String get() = planner.stopsNearbySubtitle
    val extraTransferLabel: String get() = planner.extraTransferLabel
    val cancel: String get() = common.cancel
    val apply: String get() = common.apply
    val now: String get() = common.now
    val ok: String get() = common.ok
    val earlier: String get() = planner.earlier
    val later: String get() = planner.later
    val travelAdviceHeader: (Int) -> String get() = planner.travelAdviceHeader
    val noJourneysTitle: String get() = planner.noJourneysTitle
    val noJourneysMessage: String get() = planner.noJourneysMessage
    val directConnection: String get() = planner.directConnection
    val transfersCount: (Int, String?) -> String get() = planner.transfersCount
    val estimatedFareNote: String get() = planner.estimatedFareNote
    val currentLocation: String get() = common.currentLocation
    val useCurrentLocation: String get() = common.useCurrentLocation
    val pickOriginTitle: String get() = planner.pickOriginTitle
    val pickDestinationTitle: String get() = planner.pickDestinationTitle
    val searchStationPlaceholder: String get() = planner.searchStationPlaceholder
    val trainStationSubtitle: String get() = planner.trainStationSubtitle
    val busTramStopSubtitle: String get() = planner.busTramStopSubtitle
    val nextTripPrefix: String get() = planner.nextTripPrefix
    val inPrefix: String get() = planner.inPrefix
    val leaveInPrefix: String get() = planner.leaveInPrefix
    val onTime: String get() = planner.onTime
    val noDelaysOnRoute: String get() = planner.noDelaysOnRoute
    val platformChangedBadge: String get() = planner.platformChangedBadge
    val stepByStepTitle: String get() = journey.stepByStepTitle
    val reminderTitle: String get() = alerts.reminderTitle
    val reminderSavesTripHint: String get() = alerts.reminderSavesTripHint
    val reminderTooSoonHint: String get() = alerts.reminderTooSoonHint
    val reminderOff: String get() = alerts.reminderOff
    val transferAlertsTitle: String get() = alerts.transferAlertsTitle
    val transferAlertsSubtitle: String get() = alerts.transferAlertsSubtitle
    val testReminderButton: String get() = alerts.testReminderButton
    val navigateInGoogleMaps: String get() = journey.navigateInGoogleMaps
    val showRoute: String get() = journey.showRoute
    val toYourDestination: String get() = journey.toYourDestination
    val towardsPrefix: String get() = journey.towardsPrefix
    val intermediateStopsLabel: (Int, Boolean) -> String get() = journey.intermediateStopsLabel
    val transferAtPrefix: String get() = journey.transferAtPrefix
    val allModesFilter: String get() = departures.allModesFilter
    val liveDeparturesEyebrow: (String) -> String get() = departures.liveDeparturesEyebrow
    val allDeparturesOnTime: String get() = departures.allDeparturesOnTime
    val noDeparturesTitle: String get() = departures.noDeparturesTitle
    val noDeparturesMessage: String get() = departures.noDeparturesMessage
    val savedRoutesEyebrow: String get() = saved.savedRoutesEyebrow
    val savedRoutesTitle: (Int) -> String get() = saved.savedRoutesTitle
    val myScheduledTripsHeader: String get() = saved.myScheduledTripsHeader
    val routesHeader: String get() = saved.routesHeader
    val noSavedRoutesTitle: String get() = saved.noSavedRoutesTitle
    val noSavedRoutesMessage: String get() = saved.noSavedRoutesMessage
    val platformAlertsTitle: String get() = settings.platformAlertsTitle
    val platformAlertsEnabledSub: String get() = settings.platformAlertsEnabledSub
    val platformAlertsDisabledSub: String get() = settings.platformAlertsDisabledSub
    val addFavoriteRouteTitle: String get() = saved.addFavoriteRouteTitle
    val pinInPlannerLabel: String get() = saved.pinInPlannerLabel
    val saveRouteButton: String get() = saved.saveRouteButton
    val settingsTitle: String get() = settings.settingsTitle
    val languageSectionTitle: String get() = settings.languageSectionTitle
    val themeSectionTitle: String get() = settings.themeSectionTitle
    val notificationsSectionTitle: String get() = settings.notificationsSectionTitle
    val commuteDefaultsSectionTitle: String get() = settings.commuteDefaultsSectionTitle
    val disruptionWarningsTitle: String get() = settings.disruptionWarningsTitle
    val disruptionWarningsSubtitle: String get() = settings.disruptionWarningsSubtitle
    val defaultWalkingSpeedLabel: String get() = settings.defaultWalkingSpeedLabel
    val disruptionsBannerTitle: (Int) -> String get() = departures.disruptionsBannerTitle
    val replacementBusLabel: String get() = departures.replacementBusLabel
    val expectedDurationLabel: String get() = departures.expectedDurationLabel
    val hourUnit: String get() = common.hourUnit
    val platformWord: String get() = common.platformWord
    val stopWord: String get() = common.stopWord
    val today: String get() = common.today
    val tomorrow: String get() = common.tomorrow
    val unknownDestination: String get() = departures.unknownDestination
    val durationUnknown: String get() = departures.durationUnknown
    val cancelledLabel: String get() = departures.cancelledLabel
    val back: String get() = common.back
    val close: String get() = common.close
    val toWord: String get() = common.toWord
    val arrivalLabel: String get() = planner.arrivalLabel
    val hourLabel: String get() = planner.hourLabel
    val minuteLabel: String get() = planner.minuteLabel
    val previousDay: String get() = planner.previousDay
    val nextDay: String get() = planner.nextDay
    val wheelOneLower: String get() = planner.wheelOneLower
    val wheelOneHigher: String get() = planner.wheelOneHigher
    val fifteenMinutesEarlier: String get() = planner.fifteenMinutesEarlier
    val fifteenMinutesLater: String get() = planner.fifteenMinutesLater
    val chooseDateTime: String get() = planner.chooseDateTime
    val nsNotice: (String) -> String get() = journey.nsNotice
    val delayAndPlatformChange: (Int) -> String get() = journey.delayAndPlatformChange
    val delayOnRoute: (Int) -> String get() = journey.delayOnRoute
    val earlyShort: (Int) -> String get() = journey.earlyShort
    val earlyFull: (Int) -> String get() = journey.earlyFull
    val earlyOnRoute: (Int) -> String get() = journey.earlyOnRoute
    val earlyAndPlatformChange: (Int) -> String get() = journey.earlyAndPlatformChange
    val departedLabel: String get() = journey.departedLabel
    val alreadyDepartedLabel: String get() = journey.alreadyDepartedLabel
    val departedDetailNotice: String get() = journey.departedDetailNotice
    val replanFromHere: String get() = journey.replanFromHere
    val liveTimesUpdated: String get() = journey.liveTimesUpdated
    val refreshFailedShort: String get() = journey.refreshFailedShort
    val platformChangeOnRoute: String get() = journey.platformChangeOnRoute
    val platformChangedFrom: (String, String) -> String get() = journey.platformChangedFrom
    val crowdLabel: String get() = journey.crowdLabel
    val saveTrip: String get() = journey.saveTrip
    val removeSavedTrip: String get() = journey.removeSavedTrip
    val directShort: String get() = journey.directShort
    val transfersShort: (Int) -> String get() = journey.transfersShort
    val expanded: String get() = common.expanded
    val collapsed: String get() = common.collapsed
    val transferWalkSummary: (Int, Long) -> String get() = journey.transferWalkSummary
    val walkingTime: (Int) -> String get() = journey.walkingTime
    val tightTransfer: String get() = journey.tightTransfer
    val missedConnection: String get() = journey.missedConnection
    val nextSavedTripEyebrow: (String) -> String get() = saved.nextSavedTripEyebrow
    val pinToPlannerHint: String get() = saved.pinToPlannerHint
    val homeLabel: String get() = planner.homeLabel
    val workLabel: String get() = planner.workLabel
    val setHome: String get() = planner.setHome
    val setWork: String get() = planner.setWork
    val chooseHomeHint: String get() = planner.chooseHomeHint
    val chooseWorkHint: String get() = planner.chooseWorkHint
    val searchHomePlaceholder: String get() = planner.searchHomePlaceholder
    val searchWorkPlaceholder: String get() = planner.searchWorkPlaceholder
    val clearSavedPlace: String get() = planner.clearSavedPlace
    val expandPlanner: String get() = planner.expandPlanner
    val recentPlacesHeader: String get() = planner.recentPlacesHeader
    val allStationsHeader: String get() = planner.allStationsHeader
    val clearPlace: String get() = planner.clearPlace
    val placesSectionTitle: String get() = settings.placesSectionTitle
    val searchingPlaces: String get() = planner.searchingPlaces
    val noPlacesFound: String get() = planner.noPlacesFound
    val showMore: String get() = planner.showMore
    val aboutSectionTitle: String get() = settings.aboutSectionTitle
    val versionLabel: (String, Int) -> String get() = settings.versionLabel
    val backgroundLimitTitle: String get() = settings.backgroundLimitTitle
    val backgroundLimitBody: String get() = settings.backgroundLimitBody
    val openSettingsLabel: String get() = settings.openSettingsLabel
    val crashReportTitle: String get() = settings.crashReportTitle
    val crashReportBody: String get() = settings.crashReportBody
    val shareCrashReport: String get() = settings.shareCrashReport
    val clearCrashReport: String get() = settings.clearCrashReport
    val dataSourcesBody: String get() = settings.dataSourcesBody
    val transitousSourcesLink: String get() = settings.transitousSourcesLink
    val openStreetMapLink: String get() = settings.openStreetMapLink
    val smoothTransfer: String get() = journey.smoothTransfer
    val relaxedTransfer: (Long) -> String get() = journey.relaxedTransfer
    val toPlace: (String) -> String get() = journey.toPlace
    val showRouteOnMap: String get() = journey.showRouteOnMap
    val exactAlarmHint: String get() = alerts.exactAlarmHint
    val exactAlarmButton: String get() = alerts.exactAlarmButton
    val expandMap: String get() = journey.expandMap
    val schematicMap: String get() = journey.schematicMap
    val noMapsApp: String get() = journey.noMapsApp
    val alertsActive: (Int) -> String get() = saved.alertsActive
    val enableAlertsHint: String get() = saved.enableAlertsHint
    val openInPlanner: String get() = saved.openInPlanner
    val showItinerary: String get() = saved.showItinerary
    val pin: String get() = saved.pin
    val unpin: String get() = saved.unpin
    val deleteRoute: String get() = saved.deleteRoute
    val alertsForRoute: (String) -> String get() = saved.alertsForRoute
    val deleteTrip: String get() = saved.deleteTrip
    val tripReminderSummary: (Int) -> String get() = saved.tripReminderSummary
    val transferAlertsOn: String get() = saved.transferAlertsOn
    val noReminder: String get() = saved.noReminder
    val platformChangesAtStation: (Int) -> String get() = departures.platformChangesAtStation
    val delayedDepartures: (Int) -> String get() = departures.delayedDepartures
    val earlyDepartures: (Int) -> String get() = departures.earlyDepartures
    val cancelledDepartures: (Int) -> String get() = departures.cancelledDepartures
    val addRouteLabel: String get() = saved.addRouteLabel
    val routesWithAlerts: (Int) -> String get() = saved.routesWithAlerts
    val platformChangeTitle: (String) -> String get() = alerts.platformChangeTitle
    val platformChangeText: (String, String, String, String, String) -> String get() = alerts.platformChangeText
    val dismissAlert: String get() = alerts.dismissAlert
    val notificationsOff: String get() = alerts.notificationsOff
    val channelPlatformName: String get() = alerts.channelPlatformName
    val channelPlatformDesc: String get() = alerts.channelPlatformDesc
    val channelReminderName: String get() = alerts.channelReminderName
    val channelReminderDesc: String get() = alerts.channelReminderDesc
    val leaveInTitle: (String, String) -> String get() = alerts.leaveInTitle
    val boardingSentence: (String, String, String, String?) -> String get() = alerts.boardingSentence
    val accessSentence: (String, String) -> String get() = alerts.accessSentence
    val transferSoonTitle: (String) -> String get() = alerts.transferSoonTitle
    val channelTripName: String get() = alerts.channelTripName
    val channelTripDesc: String get() = alerts.channelTripDesc
    val startTrip: String get() = alerts.startTrip
    val stopTrip: String get() = alerts.stopTrip
    val tripGoToStopTitle: (String) -> String get() = alerts.tripGoToStopTitle
    val tripBoardTitle: (String, String) -> String get() = alerts.tripBoardTitle
    val tripTransferTitle: (String) -> String get() = alerts.tripTransferTitle
    val tripMovingTitle: (String, String) -> String get() = alerts.tripMovingTitle
    val tripWalkTitle: (String) -> String get() = alerts.tripWalkTitle
    val tripGetOffText: (String, String, String?) -> String get() = alerts.tripGetOffText
    val tripArrivedTitle: String get() = alerts.tripArrivedTitle
    val replanFrom: (String) -> String get() = planner.replanFrom
    val nearMe: String get() = departures.nearMe
    val callsAtHeader: String get() = journey.callsAtHeader
    val carriagesLabel: (Int, Int?) -> String get() = journey.carriagesLabel
    val shorterTrain: String get() = journey.shorterTrain
    val facilityLabels: Map<String, String> get() = journey.facilityLabels
    val loadingTrainDetails: String get() = common.loadingTrainDetails
    val locationUnavailable: String get() = common.locationUnavailable
    val allowLocationInSettings: String get() = common.allowLocationInSettings
    val startAtLocationTitle: String get() = settings.startAtLocationTitle
    val startAtLocationSubtitle: String get() = settings.startAtLocationSubtitle
    val addressSubtitle: String get() = common.addressSubtitle
    val loadingJourneys: String get() = common.loadingJourneys
    val loadingDepartures: String get() = common.loadingDepartures
    val loadingLiveTimes: String get() = common.loadingLiveTimes
    val offlineTitle: String get() = common.offlineTitle
    val offlineMessage: String get() = common.offlineMessage
    val offlineStatus: String get() = common.offlineStatus
    val staleDataNotice: String get() = common.staleDataNotice
    val retry: String get() = common.retry
    val ovFietsStock: (Int) -> String get() = journey.ovFietsStock
    val allDisruptionsButton: (Int) -> String get() = departures.allDisruptionsButton
    val allDisruptionsSheetTitle: String get() = departures.allDisruptionsSheetTitle
    val viaStationLabel: String get() = planner.viaStationLabel
    val chooseViaStation: String get() = planner.chooseViaStation
    val clearViaStation: String get() = planner.clearViaStation
    val travelClassLabel: String get() = planner.travelClassLabel
    val discountLabel: String get() = planner.discountLabel
    val shareTrip: String get() = journey.shareTrip
    val addToCalendar: String get() = journey.addToCalendar
    val arrivalsBoardLabel: String get() = departures.arrivalsBoardLabel
    val departuresBoardLabel: String get() = departures.departuresBoardLabel
    val mapOverview2d: String get() = journey.mapOverview2d
    val mapChase3d: String get() = journey.mapChase3d
    val mapTitle: String get() = journey.mapTitle
    val mapShowLegs: String get() = journey.mapShowLegs
    val mapHideLegs: String get() = journey.mapHideLegs
    val effects: EffectsStrings get() = common.effects
    val lowPowerChipOn: String get() = settings.lowPowerChipOn
    val lowPowerChipOff: String get() = settings.lowPowerChipOff
    val lowPowerChipOs: String get() = settings.lowPowerChipOs

    override fun equals(other: Any?): Boolean =
        this === other || (
            other is AppStrings &&
                common == other.common &&
                planner == other.planner &&
                departures == other.departures &&
                saved == other.saved &&
                settings == other.settings &&
                journey == other.journey &&
                alerts == other.alerts
            )

    override fun hashCode(): Int {
        var result = common.hashCode()
        result = 31 * result + planner.hashCode()
        result = 31 * result + departures.hashCode()
        result = 31 * result + saved.hashCode()
        result = 31 * result + settings.hashCode()
        result = 31 * result + journey.hashCode()
        result = 31 * result + alerts.hashCode()
        return result
    }
}

val LocalAppStrings = staticCompositionLocalOf { DutchStrings }

fun stringsFor(language: AppLanguage): AppStrings =
    if (language == AppLanguage.EN) EnglishStrings else DutchStrings

val currentStrings: AppStrings
    @Composable get() = LocalAppStrings.current
