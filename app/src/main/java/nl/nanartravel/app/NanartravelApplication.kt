package nl.nanartravel.app

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.room.Room
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.MapsInitializer
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.nanartravel.app.alerts.ActiveTripController
import nl.nanartravel.app.alerts.AlarmReminderScheduler
import nl.nanartravel.app.alerts.PlatformAlertWatcher
import nl.nanartravel.app.alerts.PlatformNotifier
import nl.nanartravel.app.alerts.NextTripWidget
import nl.nanartravel.app.widget.Widgets
import nl.nanartravel.app.alerts.TripCheckWorker
import nl.nanartravel.app.data.local.MIGRATION_1_2
import nl.nanartravel.app.data.local.MIGRATION_2_3
import nl.nanartravel.app.data.local.NanartravelDatabase
import nl.nanartravel.app.data.location.LocationTracker
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.remote.CachingNsTrainInfoService
import nl.nanartravel.app.data.remote.GtfsRtSource
import nl.nanartravel.app.data.remote.NsApiService
import nl.nanartravel.app.data.remote.NsTrackShapeLoader
import nl.nanartravel.app.data.remote.NsTrainInfoService
import nl.nanartravel.app.data.remote.OpenOvGtfsRtClient
import nl.nanartravel.app.data.remote.OvApiService
import nl.nanartravel.app.data.remote.TransitousApiService
import nl.nanartravel.app.data.repository.LiveTransitRepository
import nl.nanartravel.app.data.repository.RouteHistoryRepository
import nl.nanartravel.app.data.repository.SavedPlaces
import nl.nanartravel.app.data.repository.SavedRouteRepository
import nl.nanartravel.app.data.repository.SharedPrefsPlaceStore
import nl.nanartravel.app.data.repository.SharedPrefsRouteHistoryStore
import nl.nanartravel.app.data.repository.ScheduledTripRepository
import nl.nanartravel.app.data.repository.SettingsRepository
import nl.nanartravel.app.data.repository.TransitRepository
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.CrashLog
import nl.nanartravel.app.util.FieldTraces
import nl.nanartravel.app.util.nlNow

/** Manual dependency container (no DI framework needed for this app size). */
class AppContainer(context: Context) {
    /**
     * Background work that outlives a screen: alerts, alarms, the widget. A failure there is logged and that job
     * ends, instead of taking the whole app down with it.
     */
    val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error ->
            Log.e("Nanartravel", "Background job failed", error)
        },
    )

    /** Dedicated I/O coroutine scope so blocking HTTP / protobuf work never starves [Dispatchers.Default]. */
    val ioScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            Log.e("Nanartravel", "I/O job failed", error)
        },
    )
    val settings = SettingsRepository(context)
    val savedPlaces = SavedPlaces(SharedPrefsPlaceStore(context))
    val routeHistory = RouteHistoryRepository(SharedPrefsRouteHistoryStore(context))
    val trainInfo: NsTrainInfoService = CachingNsTrainInfoService(
        delegate = NsTrainInfoService.create(languageProvider = { settings.language.value.code }),
        scope = ioScope,
    )
    val gtfsRt: GtfsRtSource = OpenOvGtfsRtClient.create()
    val transit: TransitRepository = LiveTransitRepository(
        nsApi = NsApiService.create(languageProvider = { settings.language.value.code }),
        transitousApi = TransitousApiService.create(),
        ovApi = OvApiService.create(),
        gtfsRt = gtfsRt,
        ioScope = ioScope,
        onExpireTrainInfo = { (trainInfo as? CachingNsTrainInfoService)?.expire() },
    )
    val planner = JourneyPlanner(transit)
    val trackShapes = NsTrackShapeLoader(trainInfo, scope = ioScope)
    private val database = Room.databaseBuilder(context, NanartravelDatabase::class.java, "nanartravel.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
        .build()
    val locationTracker = LocationTracker(context)
    val savedRoutes = SavedRouteRepository(database.savedRouteDao(), transit::station, transit::registerDynamicStation)
    val notifier = PlatformNotifier(context) { stringsFor(settings.language.value) }
    val alertWatcher = PlatformAlertWatcher(transit, savedRoutes, notifier, settings = settings)
    val reminderScheduler = AlarmReminderScheduler(context)
    val activeTrip = ActiveTripController(context) { stringsFor(settings.language.value) }
    val scheduledTrips = ScheduledTripRepository(database.scheduledTripDao(), reminderScheduler)
}

class NanartravelApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // First, so a crash while the app is still starting is kept too.
        CrashLog.install(this)
        FieldTraces.install(this)
        if (BuildConfig.MAPS_API_KEY.isNotBlank()) {
            runCatching {
                if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this) == ConnectionResult.SUCCESS) {
                    MapsInitializer.initialize(this, MapsInitializer.Renderer.LATEST) { }
                }
            }
        }
        container = AppContainer(this)
        container.notifier.createChannel()
        container.appScope.launch {
            container.scheduledTrips.pruneFinished(nlNow())
            container.scheduledTrips.resyncAlarms()
        }
        TripCheckWorker.schedule(this)
        // The widgets, at start and whenever what they show changes: any saved route (since each widget instance
        // can pin its own route), the board station, theme, glass style, or language changes.
        val looks = combine(
            container.settings.appearanceMode,
            container.settings.glassThemeStyle,
            container.settings.language,
        ) { appearance, glassStyle, language ->
            Triple(appearance, glassStyle, language)
        }
        container.appScope.launch {
            container.savedRoutes.routes
                .map { routes -> routes.map { listOf(it.id, it.from.id, it.to.id, it.pinned) } }
                .combine(looks) { routeSnapshot, look -> routeSnapshot to look }
                .distinctUntilChanged()
                .collectLatest { Widgets.updateTrip(this@NanartravelApplication, container) }
        }
        container.appScope.launch {
            container.settings.boardStationJson
                .combine(looks) { station, look -> station to look }
                .distinctUntilChanged()
                .collectLatest { Widgets.updateBoard(this@NanartravelApplication, container) }
        }
        // Only while the app is on screen: a poll every 30 seconds in the background costs battery and data.
        container.appScope.launch {
            ProcessLifecycleOwner.get().lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.routeHistory.pruneExpired()
                container.alertWatcher.watch()
            }
        }
        // Text from outside the app follows the language too: channel names and what NS sends.
        container.appScope.launch {
            container.settings.language.drop(1).collect {
                container.notifier.createChannel()
                container.transit.forceRefresh()
            }
        }
    }
}
