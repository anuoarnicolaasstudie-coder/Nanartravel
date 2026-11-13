# Nanartravel

Native Android public transit app (a personal 9292 replacement for the Netherlands), Kotlin + Jetpack Compose.
Single Gradle module `:app`, package `nl.nanartravel.app`, minSdk 37 (Android 17 and up), compile/target SDK 37.

**Read [HANDOFF.md](HANDOFF.md) before changing anything.** It holds the user's rules, the status checklist,
design decisions that must not be re-litigated, and emulator and data-source rules. Keep it current.

## Hard rules
- **Every file write or edit stays under 90 lines per tool call** (larger ones time out). Split or append.
- `AppStrings` is full: a data class's `copy` may take at most 245 fields, or the class fails to load
  (`ClassFormatError`, every test fails). New copy goes in a nested group such as `EffectsStrings` or `TripLiveStrings`.
- All UI copy goes through `AppStrings` (`ui/i18n`, Dutch and English). Never hardcode a sentence, also not in
  content descriptions, toasts, notifications or mappers.
- No sample or made-up data reaches the traveller. `MockTransitRepository` is for tests and previews only.
- Never print or commit `local.properties` (`NS_API_KEY`, `MAPS_API_KEY`) or `keystore.properties`.
- Emulator: always `adb -s emulator-5554`; the user's own phone may be attached over wireless adb.

## Build and test (Windows, PowerShell)
The shell has no `JAVA_HOME`. Set it per command, never globally:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
./gradlew.bat compileDebugKotlin --console=plain    # fast compile check
./gradlew.bat assembleDebug --console=plain         # debug APK
./gradlew.bat testDebugUnitTest --console=plain     # JVM unit tests (app/src/test)
./gradlew.bat assembleDebug testDebugUnitTest --console=plain   # required before calling work done
```

- Run builds in the background and wait for the notification; blocking calls over about a minute time out.
- Never run two builds at once (they race in `app/build`).
- Single test class: `./gradlew.bat testDebugUnitTest --tests "nl.nanartravel.app.data.planning.JourneyPlannerTest"`.

## Tech stack
- Kotlin 2.2.10, AGP 9.5, KSP, version catalog in `gradle/libs.versions.toml`.
- Jetpack Compose (Material 3 via the Compose BOM) with a custom One UI layer in `ui/components` and `ui/theme`.
- Coroutines and Flow; MVVM with `ViewModel` + `StateFlow`, collected with lifecycle-aware Compose APIs.
- Room (`data/local`, real migrations only, never destructive), Retrofit + Gson + OkHttp (`data/remote`).
- WorkManager, AlarmManager and notifications in `alerts/` (reminders, platform alerts, trip companion, widget).
- Google Maps Compose (`maps-compose`, **pinned to 8.3.1**: 8.4.0+ needs a Kotlin 2.4 compiler) plus
  `android-maps-utils` and Play services location.
- No DI framework: dependencies are built in `NanartravelApplication` and handed to the view models.

## Architecture
- `data/model`: domain objects. `Journey` and `JourneyLeg` are the core; keep them the domain object.
- `data/remote`: NS, Transitous and OVapi services, models and mappers. `data/repository`: `LiveTransitRepository`
  (sources, caching, offline states), saved routes, scheduled trips, settings. `data/planning`: `JourneyPlanner`,
  access legs, fares (pure functions, unit tested).
- `TransitRepository` has two kinds of reads. `planJourneys`, `departures`, `arrivals` and `nextJourney` never
  wait: they return what is cached on any thread and start a background load, which screens pick up through
  `dataRefreshEvents`. The `fetch...` functions are `suspend` and wait for the answer, for work without a screen
  (notifications, the widget, `TripCheckWorker`). Never use `runBlocking` or a thread check to choose.
- `ui/<feature>`: `planner`, `departures`, `saved`, `settings`, `trips`, `map`. View models and mappers hand over
  data; the UI formats it through `ui/i18n/AppStringsFormats.kt`.
- Data sources: NS API (trains, disruptions, fares), Transitous (bus, tram, metro, door to door; non-commercial,
  attribution required, keep requests light), OVapi.

## Maps
- `ui/map/TransitRouteMap.kt`: the journey map. `MapViewMode.OVERVIEW_2D` (`tilt = 0f`, fit to route bounds) and
  `CHASE_3D` (`tilt = 60f`, zoom 17.5, camera bearing follows the vehicle).
- Extruded 3D buildings with `MapProperties(isBuildingEnabled = true, isIndoorEnabled = true)`.
- Bearings: `TransitMapUtils.calculateBearing` (`SphericalUtil.computeHeading`, normalised to 0..360). Vehicle
  markers are `flat = true` and rotated by the bearing.
- The overview fits the route once per route, leg and mode. Only the 3D chase follows the vehicle: never key the
  overview camera on a vehicle position, or the map undoes every pan and zoom.
- Vehicles on the map are real: `liveVehiclesOf` shows a train where the NS feed says it is and any other ride
  only while it is underway. Never draw a simulated vehicle.
- `SchematicRouteMap` (Canvas) is the fallback without a Maps key, in previews, or without Play services.
- A map inside a scrolling sheet has gestures off; the full-screen `Dialog` has gestures on.
- Hoist `MapProperties` and `MapUiSettings` to constants or `remember`, and `remember` polyline point lists:
  new instances on every recomposition make the map re-apply them.

## UI/UX: Samsung One UI principles
- **One-handed reach.** Interactive controls (buttons, toggles, search fields, navigation) belong in the bottom
  third of the screen. The upper area is for viewing: large titles, status, maps. `OneUiViewingInteractionLayout`
  in `ui/components/OneUiScaffold.kt` implements this split, and its `bottomDock` slot holds a screen's main
  controls above the navigation bar (the Planner's search card, the Departures station bar). Sheets pin their
  actions at the bottom (`JourneySheetActions`), and the full-screen map keeps Back with its bottom controls.
- **Large rounded corners**, `24.dp` to `28.dp` on cards and sheets (`CardShape` 26, `SheetShape` 28, `PillShape`).
  Reuse the shared shapes in `ui/components/Squircle.kt` instead of ad-hoc radii.
- **High-contrast dark mode.** Colours come from `Nanar.colors`, never hardcoded in screens. Small text needs at
  least 4.5:1 contrast in both themes.
- Touch targets at least 48 dp. Press feedback through `Modifier.oneUiBouncyClickable` (`ui/components`).
- Check UI with Compose previews first (`ui/NanartravelPreviews.kt`); the emulator is for behaviour only.

## Glass and blur
- **Phase R (`redesign` branch) rules** (rebuilding into `ui/liquid`, replacing `ui/glass` by R9):
  - **One `LiquidState` per tab** (`LocalTabLiquid`). Content, dock, and nav bar/banner are siblings — never nest `liquefiable` inside another `liquefiable` (debug crashes via `TraversableNode`; release logs and skips capture).
  - Use the 6 material presets (`Chrome`, `Dock`, `Panel`, `Control`, `Lens`, `Sheet`) instead of ad-hoc glass numbers. Keep at most 3 live `liquid` nodes sampling at once per screen.
- Real backdrop blur is `Modifier.frostedGlass` / `glassSurface` (`ui/components/Backdrop.kt`). A glass surface samples a
  recorded layer (`backdropSource`) and must be drawn **outside and after** that layer, or the layer contains itself.
- Two layers exist: the app-wide one in `NanartravelApp` (navigation bar, alert banner, bottom edge fade) and one per
  screen around its list (`listBackdrop` in `OneUiViewingInteractionLayout`, read through `LocalScreenBackdrop`) for
  glass inside a screen: the Planner dock, the Departures station bar, the edge under the title.
- Glass that carries text uses the heavier `dockGlass` tint. Always pass an opaque `fallbackTint`: it shows in battery
  saver, with "Minder effecten" on (`LocalNanarPowerState`) and in previews.
- Sheets live in the app's window (`LiquidSheet`). The app behind is blurred once, at a quarter size
  (`SheetBehindBlur`), and that same layer is every sheet's backdrop (`SheetGlass`, lens only): never add a second
  full-screen blur. Inside a sheet, content scrolls under the floating handle and `footer`; add `Modifier.sheetInsets()`
  inside a sheet's scroll. Glass numbers live in `glass/GlassTokens.kt` (frost, refraction, rim, bend,
  dispersion, edge, saturation per depth), scaled by the traveller's `GlassIntensity`; the optics are one AGSL shader,
  `GlassShaders.liquid`. No glass library: the engine is ours.
- Press feedback is `tactileScale` (`motion/`): squish, light under the finger, jelly. New controls get it through
  `PressableSurface` or `oneUiBouncy`; don't build a separate press effect.
- Nothing can blur the Google map (it draws outside Compose). Controls over the map stay solid.
- Never pick a display mode or refresh rate for the phone. One UI does that from the traveller's own setting.

## Starting at the current location
- `PlannerViewModel.startAtCurrentLocation` runs once per app start (from `ui/StartAtLocation.kt`), `onAppResumed`
  handles coming back. The last known position shows at once, a fresh fix follows and only moves the search when it
  is more than 100 m away. A choice by the traveller always wins over a fix that arrives later.
- The GPS station always has the same id. `TripKey.gpsCell` is what tells the trip cache that the traveller has moved.
