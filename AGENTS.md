# Nanartravel — Agent Instructions (Single Source of Truth)

Native Android public transit app (personal Dutch 9292 replacement), Kotlin + Jetpack Compose (`:app`, `nl.nanartravel.app`, `minSdk = 37`, `compileSdk = 37`, `targetSdk = 37`).
See [HANDOFF.md](HANDOFF.md) for current version, active open items, and recent milestones.

## Workflow: Gemini App (Planner & Reviewer) vs. Antigravity (Executor)
- Gemini app handles architecture, planning, and code review; Antigravity executes plans cleanly, verifies builds/tests, updates `HANDOFF.md`, and commits.
- **Branch sync:** Always commit and push changes to `redesign`, and keep `main` and `gemini_code_integration` fast-forwarded and pushed to the same commit on `origin` so the Gemini app always reads the latest code.

## Hard Rules
- **Zero hardcoded UI copy:** All NL/EN strings live in `ui/i18n/` (`AppStrings` composed of `AppStringsSections` + `AppStringsNl`/`AppStringsEn`, plus `LiquidStrings` and sibling groups).
- **No mock data in production:** `MockTransitRepository` is for tests and `@Preview`s only.
- **Secrets:** Never print or commit `local.properties` (`NS_API_KEY`, `MAPS_API_KEY`), `keystore.properties`, `release.jks`, or `*.apk`.
- **Keep `maps-compose` pinned to `8.3.1`:** 8.4.0+ requires Kotlin 2.4 (`gradle/libs.versions.toml` uses Kotlin 2.2.10).
- **Emulator target:** Always pass `adb -s emulator-5554` (user's phone may be attached over wireless ADB).
- **Release standing rule:** After app code changes meant for the phone, bump `versionCode` + `versionName` in `app/build.gradle.kts`, add a matching entry to `AppUpdateHistory.kt` (`AppUpdatesTest` enforces this), run `./gradlew.bat assembleRelease`, and verify `apksigner verify --print-certs` reports `CN=Anuoar Nicolaas`.
- **Plain-language update notes (`AppUpdateHistory.kt`):** Keep all NL/EN update notices short, simple, and focused on everyday user benefits (what's new, faster, smaller, or fixed)—never include class/method names, file formats, or internal engineering jargon (`APK`, `WebP`, `enum`, `coroutine`, `redraws`, etc.).

## Build & Test (Windows PowerShell)
Set `JAVA_HOME` per command; never run two Gradle builds concurrently:
```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
./gradlew.bat compileDebugKotlin --console=plain
./gradlew.bat assembleDebug testDebugUnitTest --console=plain
./gradlew.bat assembleRelease --console=plain
```

## Tech Stack & Architecture
- **Stack:** Kotlin 2.2.10, AGP 9.5.1, KSP 2.3.13, Compose BOM `2026.09.00`, Material 3, Room (`data/local`, real migrations only), Retrofit + Gson + OkHttp (`data/remote`), WorkManager, Play Services Location, Maps Compose 8.3.1. Dependencies are wired manually in `NanartravelApplication` (`AppContainer`).
- **Data layer:** `data/model` (`Journey`, `JourneyLeg`, `Departure`, `Station`), `data/remote` (NS API, Transitous/MOTIS, OVapi), `data/repository` (`LiveTransitRepository`, `SavedPlaces`, `SavedRouteRepository`, `ScheduledTripRepository`, `RouteHistoryRepository`, `SettingsRepository`), `data/planning` (`JourneyPlanner`, `AccessLegs`, `FareEstimator`, `JourneyOptimization`, `LiveRides`).
- **Sync vs. Suspend contract:** `planJourneys`, `departures`, `arrivals`, and `nextJourney` never block—they return cached data and trigger background loads via `dataRefreshEvents`. Background workers/notifications/widgets use `suspend fun fetch...`. Never use `runBlocking` to bridge them.
- **Alerts & Widgets:** `alerts/` (`TripTrackingService`, `TripWatcher`, `TripNotifications`, `AlightingReminders`, `PlatformAlertWatcher`) and `widget/` (Glance-free RemoteViews widgets).

## Liquid One UI, Glass & Maps
- **One `LiquidState` per tab (`LocalTabLiquid`):** Content (`Modifier.liquefiable`), dock, banners, and `LiquidNavBar` (`Modifier.liquid`) are siblings—**never nest `liquefiable`**. Keep at most 3 live `liquid` nodes sampling simultaneously.
- **6 Materials (`ui/liquid/LiquidScope.kt`):** `Chrome`, `Dock`, `Panel`, `Control`, `Lens`, `Sheet`. Always provide an opaque `fallbackTint` for battery saver / `LocalNanarPowerState` / previews.
- **Shapes & Palette (`ui/design/`):** `CardShape`, `InnerCardShape`, `SheetShape`, `Capsule`, `NanarDesign.colors` (Obsidian/Porcelain + 11 `GlassThemeStyle` themes, >= 4.5:1 contrast).
- **Sheets (`ui/kit/LiquidSheet.kt`, `SheetHost.kt`):** Rendered in `LiquidSheetScene` over one 1/4-size behind-blur (`SheetBehindBlur`); use `Modifier.sheetInsets()` inside scrollable content.
- **Maps (`ui/map/TransitRouteMap.kt`):** `OVERVIEW_2D` + `CHASE_3D`, extruded 3D buildings, no Map ID (keeps `Maps SDK` free tier), `SchematicRouteMap` fallback without key/Play Services, controls over maps pass `liquidState = null`.
- **GPS Start (`PlannerViewModel` / `StartAtLocation.kt`):** Shows last-known fix at once with blank destination (`Station.Empty`), updates only if moved >100 m, and `TripKey.gpsCell` keys cached trips by ~100 m cell.
