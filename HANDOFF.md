# Nanartravel — Active Handoff

- **Active branch:** `redesign` (`minSdk 37` / Android 17+)
- **Current version:** `1.0.0-alpha36` (`versionCode = 53`) — Map close animation, S23U map polish & interactive schematic, and semantic route deduplication complete
- **Signing key:** `release.jks` (`CN=Anuoar Nicolaas`, SHA-1 `78:C5:6F:ED:5B:57:87:92:FC:1A:0F:A9:17:F0:7B:F4:B0:1F:40:82`)

## Open Items (Real-Phone Verification)
- [ ] **Google Cloud Maps API key restriction:** Add release SHA-1 (`78:C5:6F:ED:5B:57:87:92:FC:1A:0F:A9:17:F0:7B:F4:B0:1F:40:82`) and restrict key to `Maps SDK for Android` only.
- [ ] **Real-phone smoke check (`alpha36`):**
  - Open & close full-screen route map on Galaxy S23 Ultra (and main phone): verify map tiles + contrast route lines + stop markers render immediately, closing slides cleanly off the bottom edge without stalling over `JourneyDetailSheet`, Recenter works, interactive schematic pinch/pan/double-tap & `Try live map` retry pill work, and verify GCP SHA-1 if Google tiles still fall back on S23U.
  - Planner & Saved: verify starting from GPS at a saved street address suppresses duplicate frequent-route suggestions and highlights the saved route pill/bookmark.
  - Tap bus, tram, metro, and train departures to verify all-mode upcoming stops + `Scheduled` vs `On time` badges.
  - Planner: verify blank home (`Where do you want to go?` without unsolicited commute hero) and trailing `X` clear button.
  - Saved & Places: verify renamed places survive an APK upgrade and the alerts hint `X` dismissal persists.
  - Live trip battery & now-bar check (`TripTrackingService`, `AlightingReminders`, widgets).

## Recent Completed Milestones
- **Map Craft & Route Deduplication (`1.0.0-alpha36`, 53):** Removed `graphicsLayer` wrapper in `SheetHost` for `hasPlatformMap` entries, fixed `LiquidPage` close slide to full page height with clean off-screen `SurfaceView` teardown and zero frame-0 flash, warmed `MapsInitializer.Renderer.LATEST` in `NanartravelApplication`, added Recenter button in `JourneyMapPage`; upgraded `TransitRouteMap` (non-sticky Play Services check, explicit gesture settings, non-fighting 2D/3D camera, contrast polyline casing, cached `MapStopBitmaps` origin/transfer/destination markers, and `Try live map` retry pill) and `SchematicRouteMap` (pinch-to-zoom, pan, double-tap zoom/reset, cartographic grid, stop markers, smooth leg focus); added `RouteMatcher` semantic endpoint/route matching across `RouteHistoryRepository`, `SavedRouteRepository`, `PlannerViewModel`, `PlannerCards`, and `SavedViewModel` so GPS street variants and saved-place aliases deduplicate cleanly against saved routes.
- **Blank Map Fix (`1.0.0-alpha35`, 52):** Removed `graphicsLayer` compositing and `IntOffset(0, 100_000)` offscreen jump for `hasPlatformMap` pages in `LiquidPageFrame` (deferring map mount until `motion.opened`), initialized `MapsInitializer.Renderer.LATEST` in `TransitRouteMap`, and added a 6 s non-blocking floating pill to switch to `SchematicRouteMap` if map tiles do not load.
- **Phase C5 (`1.0.0-alpha34`, 51):** Converted 76 `vehicle_*.png` sprites to WebP (`6.86 MB -> 1.53 MB`), extracted `LiveDepartureSource` from `LiveTransitRepository`, collapsed redundant `ThemeMode` into `AppearanceMode`, renamed `TrainDetailsLoader` -> `DepartureDetailsLoader`, and cleaned `NanartravelApplication` imports.
- **Phase C (`1.0.0-alpha33`, 50):** Repo & binary bloat purge (~49 MB untracked/deleted), `AGENTS.md`/`HANDOFF.md` consolidation, `*2` migration suffix & dead-parameter removal, DataStore removal (`SharedPreferences`-only `SettingsRepository`), hot-path `!!` removal in glass/UI, `appScope` injection, and decomposition of `AppStrings`, `LiveTransitRepository` (`StationDirectory`, `DisruptionFeed`), `DeparturesScreen` (`DepartureRow`, `DeparturesHeaderDock`), and `PlannerViewModel` (`PlannerLocationController`).
- **R29 (`1.0.0-alpha32`, 49):** Departures `CardShape` rows + `8.dp` spacing; all-mode vehicle route plans via `/api/v1/trip` (`TransitousMappers.mapTripToDetails`, `LiveTransitRepository.departureRouteDetails`); `isRealTime` propagation + OVapi/KV78 merge + honest `Scheduled` badge; blank Planner home without unsolicited `nextCommute` + `clearToStation` `X` button; R8-safe `JsonParser`/`JsonObject` label persistence in `SavedPlaces`; Saved copy cleanup + permanently dismissible `alertsHintDismissed`.
- **R28 (`1.0.0-alpha28`–`alpha31`, 45–48):** Low-power `Modifier.tactile` fix, 11 `GlassThemeStyle` themes, compact `JourneyOptionCard`, cached `LiquidShader`/blur optimization, and unified container-morphing bubble/sheet transitions.
- **R27 (`1.0.0-alpha27`, 44):** 19-model 3D vehicle fleet (`hero`, `track`, `map2d`, `map3d` `xxxhdpi` sprites) and shared `VehicleModels` resolver.
- **R24 (`1.0.0-alpha26`, 43):** `RouteHistoryRepository` + frequent-route recommendations, `shortestTravelTime`, and `leastWalking` routing options.
- **R22 (`1.0.0-alpha24`, 41):** `UpdateSummarySheet` + `AppUpdateHistory` (`AppUpdatesTest` enforces matching `BuildConfig.VERSION_CODE`/`VERSION_NAME` on every bump).
