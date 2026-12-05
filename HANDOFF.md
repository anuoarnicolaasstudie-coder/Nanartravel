# Nanartravel — 9292 upgrade handoff

**Read this first if you are continuing this work (any AI model or human).**
It is updated after every completed step, so the checklist below is the source of truth.
The project is a git repo (`main` / `claude-fable-audit` / `redesign`) since 2026-11-08: `git log` and `git diff` show what changed.

## NOW: Phase R: Nanartravel 1.0 — Liquid One UI rebuild (branch `redesign`)
Full UI layer rebuild on `minSdk 37` (Android 17+), starting at `1.0.0-alpha01` (versionCode 18). Keep `data/`, `alerts/`, `widget/`, `util/`, ViewModel logic/`UiState`, and `ui/i18n` (`AppStrings` is at the 245-field JVM limit, so new copy goes in nested `LiquidStrings`).
- **New rules:**
  - **One `LiquidState` per tab** (`LocalTabLiquid`): content, dock, and nav bar/banner are siblings; **never nest `liquefiable`** (debug crashes via `TraversableNode`). At most 3 live `liquid` nodes sampling at once; sheets reuse the tab's 1/4-size blurred layer.
  - **Materials table** (only place glass numbers live): `Chrome` (nav bar: frost 18dp, refr 0.10, curve 0.25, edge 0.10, sat 1.10, disp 0.04, luma clamp 0..0.30 dark / 0.65..1.0 light; bubble drawn in-shader) | `Dock` (dock/footers with text: 14dp, 0.06, 0.18, 0.08, 1.25, 0.03) | `Panel` (banner/snackbar/add: 12dp, 0.08, 0.22, 0.10, 1.30, 0.04) | `Control` (buttons/chips on glass: 6dp, 0.14, 0.30, 0.14, 1.35, 0.05) | `Lens` (switch/segment thumbs: 1dp, 0.18, 0.35, 0.15, 1.40, 0.05) | `Sheet` (28dp, 0.03, 0.12, 0.08, 1.20, 0.02).
  - **Palette:** Obsidian (dark) / Porcelain (light), monochrome ink primary actions, **blue signal colour kept per user decision** (`#5AA9FF` dark / `#0055C8` light). Every text/background pair >= 4.5:1.
- [x] R0. Branch `redesign` from `claude-fable-audit`, `minSdk 37`, `1.0.0-alpha01` (18), update `HANDOFF.md` + `CLAUDE.md`, 8 before-previews captured into `docs/redesign/before/`.
- [x] R1. `ui/liquid/` engine (`LiquidState`, `LiquidScope`, `LiquidNode`, `LiquidShader`, `LiquidLight`, `LiquidPress`, debug `LiquidLab`, `LiquidMaterialTest`, `NestedLiquefiableTest`). Version 1.0.0-alpha02 (19).
- [x] R2. `ui/design/` + `ui/motion/` (`NanarTheme` Obsidian/Porcelain, `Shapes` Squircle, `LivingCanvas`, `Tactile`, `PressLight`, `Haptics` + `EnvelopeHaptics`, `FrameRate`, `PaletteContrastTest`, `EnvelopeHapticsTest`, `TactileMathTest`).
- [x] R3. `ui/kit/` component kit + `ui/i18n/LiquidStrings.kt` + `NavScrubTest` + `KitGallery.kt` 6 light/dark `@Preview`s in `docs/redesign/after/` (`LiquidButton`, chips, `LiquidSwitch`, `LiquidSegmented`, `LiquidCard`, `LargeTitle`, `LiquidDock`, `LiquidNavBar`, `LiquidSheet`/`SheetHost`/`LiquidPage`, `LiquidBanner`/`Snackbar`, `PullToRefresh`, `WheelPicker`, `Skeleton`, `EmptyState`, `Badges`). Version 1.0.0-alpha03 (20).
- [x] R4. `ui/shell/` (`AppShell`, `TabHost`, `ShellBack`, `ShellPermissions`), per-tab `LiquidState`, old screens hosted inside new shell, `ShellTabMappingTest`. Version 1.0.0-alpha04 (21).
- [x] R5. `ui/planner2/` (viewing area, hero, results, dock, sheets growing from dock, `PlannerHelpersTest`, `PlannerPreviews`). Version 1.0.0-alpha05 (22).
- [x] R6. `ui/journey/` (timeline, lite-mode map card, footer capsule, live map page with glass-without-backdrop controls, `JourneyPreviews`). Version 1.0.0-alpha05 (22).
- [x] R7. `ui/departures2/` (station header, board rows, expanding details, mode chips, Departures/Arrivals segment, station dock, `DeparturesPreviews`). Version 1.0.0-alpha05 (22).
- [x] R8. `ui/saved2/`, `ui/settings2/`, and `widget/` + `alerts/` Obsidian/Porcelain colour tokens. Version 1.0.0-alpha06 (23).
- [x] R9. Remove old `ui/components/*`, `ui/glass/*`, `ui/theme/*`, old screens; rename `*2` packages back; update `NanartravelPreviews.kt`, `HANDOFF.md`, `CLAUDE.md`. Version 1.0.0-alpha07 (24).
- [x] R9b. `util/FieldTraces.kt` (`ProfilingManager` triggers), `ui/settings2/TracesCard.kt`, `FileProvider` manifest path, `FieldTraceIndexTest`. Version 1.0.0-alpha06 (23).
- [~] R10. Measure & polish. Emulator (`emulator-5554`, SwiftShader) verified: Light/Dark tabs, `JourneyDetailSheet`, `JourneyMapPage`, `LargeTitle` top scrim, `DropletRefreshIndicator`, debug `LiquidLabActivity` AGSL shader, `Settings`/`Widget` `@Preview`s, 0 `logcat` errors, 42 test classes (244 tests, 0 failures); `gfxinfo` 2s idle (`Reduce effects` = 0, Planner = 31, Sheet = 23 frames) & scroll (Planner 49 frames / 11 jank, 50th GPU 17ms; Departures 52 frames / 10 jank, 50th GPU 18ms). Still awaiting user OK: real phone (S25 Ultra) `gfxinfo`, tactile feel, sunlight contrast check, Perfetto cold-start trace. Version 1.0.0-alpha08 (25).
- [x] R11. Transfer margin for Transitous searches (`additionalTransferTime = 2 + transferBufferMinutes` in `TransitousApiService` / `LiveTransitRepository`, removing `minTransferTime` pass-through); removed `NsApiService` default bodies (`getArrivals`, `getTripsWithOptions`, `getStationDisruptions`) so Retrofit executes real HTTP calls; `LiveTransitRepositoryTest` verified. Version `1.0.0-alpha09` (26).
- [x] R12. Nav bar bubble: single-node `Chrome` shader bubble (`lensRect`, `lensSpec` in `LiquidShader`), clamped `lensRectFor` velocity stretch, draw-phase `lensAnim` + plain ref velocity + `emphasis`, `NanarSprings.glide()`, scrub commits on release; `NavScrubTest`.
- [x] R13. Bar continuity on tab switch (`tabBlend` dual-source backdrop in `AppShell`/`LiquidNode`/`LiquidOverlay`), `Chrome` legibility (`18.dp`/`1.10f` + luma clamp + `0.62f`/`0.72f` tint, `ChromeContrastTest`), `1400f` exit fade-through in `oneUiTabFadeThrough`. Version `1.0.0-alpha11` (28).
- [x] R14. Dock morph on one progress value: `LiquidDock` custom `Layout` + `DockMorphShape` + sequential content alpha + `KitGallery` `0`/`0.5`/`1` light/dark previews. Version `1.0.0-alpha12` (29).
- [x] R15. Compact itinerary timeline in the journey sheet: pure `JourneyTimeline.kt` + 8-case `JourneyTimelineTest`, one `LiquidCard` timeline (`703.6dp` in `JourneySampleDoorToDoorLightPreview`), merged intra-station transfers, deleted legacy cards. Version `1.0.0-alpha13` (30).
- [~] R16. Verify & polish. Debug `LiquidLab` `"Nav bar bench"`, 12 Compose previews (`android preview render`), emulator (`emulator-5554`, SwiftShader) `screenrecord` (Light/Dark tabs, `LiquidDock` morph, `JourneyDetailSheet`), live GPS + `additionalTransferTime` check, 0 `logcat` errors, 44 test classes (`257` tests, `0` failures), `gfxinfo` (`Reduce effects` ON idle = `0` frames; `Planner` idle `30` / scroll `29`; `Sheet` idle `22` / scroll `21`; tab switches `46`). Awaiting user OK on phone: bubble feel, sunlight Planner legibility, compact real trip sheet, and GPS transfer search. Version `1.0.0-alpha14` (31).
- [~] R16b. Edge blur & Departures dock polish (`1.0.0-alpha15`, versionCode 32): replaced solid top and bottom `colors.canvas` bars in `LiquidViewingLayout` (`LargeTitle.kt`) with `LiquidEdgeBlur` (half-res `tabLiquid.layer` `BlurEffect` + `DstIn` feathered cutoff) so cards pass cleanly behind `LiquidDock` and `LiquidNavBar`; capped `DeparturesDock2` search chip (`widthIn(max = 208.dp)`) with `TextOverflow.Ellipsis` in `LiquidChip` (`LiquidButtons.kt`) and applied `fadingScrollEdges` (`PlannerHelpers.kt`) + `fullBleedHorizontal(14.dp)` in `DeparturesScreen.kt` so `"Near me"` / `"In de buurt"` is unclipped. Verified with Compose previews in `docs/redesign/after/`, unit tests, and signed `assembleRelease`. Awaiting user check on phone.
- [~] R16c. Scroll performance optimization (`1.0.0-alpha17`, versionCode 34): eliminated per-frame `LiquidLight` shader cache misses (quantized scroll sweep + single `directionFor` pass + pre-allocated key/rect buffers and cached `BlurEffect` in `LiquidNode`, cached `RimDrawer` paints), reordered `LiquidPress.isActive`/`PressLight` checks and consumed-drag cancellation, moved `tactile` high-frame-rate vote out of composition (`FrameRate`/`Tactile`), added top-of-list `LocalAllowPourIn` guard (`PourIn`/`LargeTitle`), consolidated `LiquidCard`/`squircleSurface`/`JourneyRibbon2` into cached draws without CPU border bitmaps or `onGloballyPositioned` bounds maps (`BoundsCapture`), skipped hidden-slot measurement at settled `LiquidDock` bounds and `collectLatest` in isolated `BottomOverlayHost`, downscaled/cached `LiquidEdgeBlur`, bumped `Squircle.outlineCache` capacity to 128 (`Shapes`), replaced static `PlannerHero` eyebrow `RollingDigitsText` with `Text` (`PlannerDisruptions`), dropped duplicate background `LivingCanvas` in `AppShell`, and gated `PlatformBadge`/`DelayChip`/`DepartureRow2` animations behind live updates (`changeKey != null` check in `PlatformBadge`). Verified with `./gradlew.bat assembleDebug testDebugUnitTest --console=plain`, signed `assembleRelease`, and `apksigner verify`; awaiting user feel test on phone.
- [~] R16d. Scroll review fixes & deeper Planner scroll optimizations (`1.0.0-alpha18`, versionCode 35): fixed `DelayChip` early-return losing `0 -> >0` transition tracking (`LiquidBadges`), replaced composition-time `LiveChangeTracker.update` mutation with abort-safe `peek` + `SideEffect` (`LiquidBadges`/`DeparturesScreen`), stabilized `LivePlatformBadge` `LaunchedEffect` against `reducedMotion` re-triggers, keyed `SavedRouteCards` live trackers with `(route.id, nextJourney.id)`, gated `AppShell.BottomOverlayHost` dock-height spring tracking behind active overlays, skipped flat-interior `sdNormal`/`facing` SDF evaluations in `LiquidShader`, moved `LiquidEdgeBlur` `DstIn` compositing into the `0.25x` `GraphicsLayer` (`LargeTitle`), split `LiquidDock` slots into restartable `@Composable` functions, merged `LiquidCard` base+sheen into a single gradient outline fill, deferred `PressState` `Animatable`/snapshot allocation until actual press (`PressLight`/`Tactile`), replaced `Modifier.composed` `plannerFadingScrollEdges` with a cached-brush `ModifierNodeElement` (`PlannerHelpers`), skipped 1-leg `FlowRow` in `JourneyFlowRow2` (`PlannerCards`), memoized `PlannerScreen` dock/header callbacks, and fixed `SecurityException` in `NanarEnvelopeHaptics` by adding `VIBRATE` permission + defensive fallback (`AndroidManifest`/`Haptics`). Verified by `./gradlew.bat assembleDebug testDebugUnitTest assembleRelease`, `apksigner verify`, and emulator (`Medium_Phone_API_37.0`) `dumpsys gfxinfo`.
- [~] R17. 9292-style `JourneyDetailSheet` full page & scroll lag elimination (`1.0.0-alpha19`, versionCode 36): moved `JourneyDetailSheet` from drag-to-dismiss `LiquidSheet` into full-screen `LiquidPage` (stopping accidental upward-scroll dismissal and halting behind-scene draw/blur via `pageCovers`), added `HorizontalPager` + `JourneyPageTopBar` with plan switcher strip (`PlannerScreen` passes `state.journeys` + `onSelectJourney`), kept canvas `SchematicRouteMap` in scrolling `JourneyMapCard` (`JourneyMapPage` still opens full `TransitRouteMap`), removed per-frame `TimelineRail` dash allocations for solid rails, replaced 10-segment `JourneyRollingText` header animations with tabular `Text`, and hardened stacked `LiquidPage`/`LiquidSheet` visibility (`SheetHost`).
- [~] R18. Unlimited saved places + 9292-style Saved / My routes (`1.0.0-alpha20`, versionCode 37): removed the 2-place limit by adding `extraPlaces` list CRUD/persistence in `SavedPlaces`, `PlannerViewModel`, `SettingsCards`/`SettingsScreen`, `PlannerDock`, and `StationPickerSheet`; split `SavedScreen` into separate **Saved routes** (scheduled/saved journeys + empty hint card) and **My routes** (regular commute routes with 9292-style vertical endpoint schematic, direction swap button via `SavedRouteRepository.swap`, pin, alerts toggle, delete, and multiple clickable upcoming transfer/departure time rows in `SavedRouteCard` / `SavedRouteTimeRows`).
- [~] R19. 9292-style GPS + blank destination launch & smooth sheet dismissal (`1.0.0-alpha21`, versionCode 38): added `Station.Empty` / `Station.isBlank` (`Models`), localized destination placeholder/prompt (`LiquidStrings`), started Planner at `Current location -> Station.Empty` on GPS start / >30 min resume without auto-searching or persisting blank destinations (`PlannerViewModel`, `PlannerDock`, `PlannerDisruptions`, `PlannerScreen`, `StartAtLocationTest`), and eliminated the planner sheet closing blackout by sliding `LiquidSheet` cleanly instead of clipping content out with `morphContent`/`sheetMorphClip` and cross-fading `sheetBehindBlur` (`LiquidSheet`, `SheetHost`).
- [~] R20. Full-screen route map loading & camera fix, `JourneyDetailSheet` full-bleed glass scroll, and Apple-style Light Mode Liquid Glass depth/optics (`1.0.0-alpha22`, versionCode 39): fixed `TransitRouteMap` (`onMapLoaded` deadlock replaced with `LaunchedEffect(Unit)` + `rememberUpdatedState` + Mercator `overviewCameraFor` + `onReselect` / leg-card camera focus in `RouteMapModel`/`LiquidSelection`/`JourneyMapPage`/`RouteMapModelTest`), converted `JourneyDetailSheet`/`JourneyPageTopBar`/`JourneyFooter` to edge-to-edge scrolling beneath translucent top/bottom `LiquidEdgeBlur` + blurred reminder panel (`LargeTitle.LiquidEdgeBlur` made public), and added light-mode outer ambient+contact `DropShadowPainter` (`LiquidNode`), dual-tone specular+cool hairline `RimDrawer`, Fresnel bevel + shaded active `lensSpec` pill in `LiquidShader`, rebalanced translucent light tints/recessed `LocalInsideLiquidGlass` chip fills across `NanarTheme`/`GlassPalettes`/`CanvasModifiers`/`LiquidButtons`/`LiquidDock`/`LiquidCards`/`LiquidSheet`/`SettingsCards`, plus `ChromeContrastTest` coverage across all 5 `GlassThemeStyle`s and `LiquidMaterialTest.scopeResetRestoresDropShadowFlag`.
- [~] R21. Routing optimization + Least transfers, get-off stop reminders, live notification tap-to-active-trip, Departures Near Me default + custom Saved Place names, and `LiquidSheet` 4-corner clip fix (`1.0.0-alpha23`, versionCode 40): raised Transitous `maxPreTransitTime`/`maxPostTransitTime` to `1500s` (keeping `600s` + fallback for `stopsNearby`) and added `JourneyOptimization` (`pruneWastefulAccessHops`, `dropStrictlyDominated`, `preferFewestTransfers`) plus `JourneyOptions.fewestTransfers` + `RoutingOptionStrings` toggle in `PlannerPickers`; added persisted `alightingRemindersEnabled` toggle (`SettingsRepository`, `SettingsScreen`, `JourneyFooter`), pure GPS + penultimate-stop + timetable-fallback `AlightingReminders` with `ALIGHTING_APPROACH` wake/GPS, dedicated `IMPORTANCE_HIGH` channel `alighting_reminders` (`ALIGHTING_ID = 4_245`), and `TripIntents.openActiveTrip` (`EXTRA_OPEN_ACTIVE_TRIP`) -> `ActiveTripNavigation` -> `AppShell` root `JourneyDetailSheet` for cold/warm starts (including unsaved Planner trips); defaulted `DeparturesViewModel` to `"Near me"` when location permission is granted with graceful fallback; added backwards-compatible custom `placeLabels` in `SavedPlaces` with rename/custom-name input across `SettingsScreen`, `SettingsCards`, `PlannerDock`, `PlannerScreen`, and `StationPickerSheet` (`LiquidStrings`); clipped `LiquidSheet` children cleanly to `SheetShape` after `.liquid(...)` without clipping outer light-mode drop shadow. Verified with `assembleDebug`, `testDebugUnitTest`, signed `assembleRelease`, and `apksigner verify`.
- [~] R22. Liquid Glass Update Summary & Redesign Update History (`1.0.0-alpha24`, versionCode 41): added `UpdateSummarySheet` (`ui/updates/UpdateSummarySheet.kt`, `AppUpdateModels.kt`, `AppUpdateHistory.kt`, `ui/i18n/UpdateStrings.kt`) presenting plain-language NL/EN summaries of latest changes + full redesign-onward update history (`alpha08`–`alpha24`), persisted `lastSeenUpdateVersionCode` / `markUpdateVersionSeen` in `SettingsRepository`, auto-shown on version bump in `AppShell` (skipping deep links / active trip launch), and always reachable from Settings (`"What's new"` row + tappable version badge). On every future release bump, add a plain-language entry to `AppUpdateHistory.kt` matching `BuildConfig.VERSION_CODE` / `VERSION_NAME` (`AppUpdatesTest` enforces it).
- [~] R23. Smoked Liquid Glass primary buttons & active pills (`1.0.0-alpha25`, versionCode 42): replaced opaque `c.ink` capsule fills on `LiquidButtonStyle.Ink` and selected `LiquidChip` (`LiquidButtons.kt`) with translucent `smokedInkGlass` (`LiquidMaterial.Control` + top catch-light sheen + light-mode theme `ink = textPrimary` harmonization in `NanarTheme.kt` + live `sheetLiquid` backdrop wiring on `Start trip` in `JourneyFooter.kt`), polished `LiquidButtonStyle.Signal` and non-ink selected `LiquidChip` rims, and added translucent WCAG `>= 4.5:1` contrast test coverage across all 5 themes × 2 modes × 3 `GlassIntensity` levels (`PaletteContrastTest.kt`).
- [~] R24. Route History + Smart Frequent-Route Recommendations, Shortest Travel Time, and Least Walking (`1.0.0-alpha26`, versionCode 43): added `RouteHistoryRepository` (`SharedPrefsRouteHistoryStore`, 50-route hard cap without silent eviction, 2-week vs 1-month max auto-delete pruning, GPS endpoint normalization, and 3+ trip smart recommendations skipping saved/dismissed routes), `HistoryStrings` (NL/EN), foreground `pruneExpired()`, Saved tab recommendation & Route History UI (`SavedViewModel`, `SavedHistoryCards`, `SavedScreen`), Planner recording + `FrequentRouteRecommendationCard` (`PlannerViewModel`, `PlannerCards`, `PlannerScreen`), and Settings retention/clear card (`SettingsCards`, `SettingsScreen`, `AppShell`, `TabHost`); added `JourneyOptions.shortestTravelTime` (`filterShortestTravelTime` filtering slower trips while preserving delayed shortest & disrupted routes) and `JourneyOptions.leastWalking` (tight Transitous walk caps, no transit-to-longer-walk pruning, and `preferLeastWalking` minimizing total walk across first mile, transfers, and last mile) with `RoutingOptionStrings` toggles in `PlannerPickers` and `LiveTransitRepository`; added plain-language `1.0.0-alpha26` update entry in `AppUpdateHistory`. Verified with `assembleDebug`, `testDebugUnitTest`, signed `assembleRelease`, and `apksigner verify`.
- [x] R25. Dutch city bus & tram 3D Live Update sprites: added `utrecht_uov_bus.glb`, `gvb_bus_citea.glb`, `gvb_tram_15g.glb`, `htm_bus_ecitaro.glb`, and `htm_tram_avenio.glb` to `tools/vehicle-sprites/models/`, added headless `--export` support to `tools/vehicle-sprites/` (`serve.py`, `page.js`, `studio.js`, `vehicles.js`), exported 10 `xxxhdpi` sprites (`vehicle_{uov_bus,gvb_bus,gvb_tram,htm_bus,htm_tram}_{hero,track}.png`), and wired `(mode, operator)` matching through `VehicleSprites`, `TripTrack`, `TripIcons`, `TripNotifications`, `TripMissedNotifications`, and `NsApiMappers` (`U-bus`/`U-link`/`HTMBuzz` + `U-OV` before `Qbuzz`).
- [x] R26. Remove fake-3D notification art + add pre-rendered 3D map markers: deleted code-drawn `HeroDetails`, `HeroVehicle`, `TopDownVehicle`, and `VehiclePaint`, simplified `VehicleArt` to glossy circular Material glyph tracker badges (`ic_widget_*` / `ic_trip_walk`), and changed `TripIcons.hero` to return `null` when no real 3D model exists; added `tools/vehicle-sprites/map_studio.js` (`map2d` top-down + `map3d` 12-angle 360° turntable) and exported 14 `xxxhdpi` sprites (`vehicle_{ns_ic,ns_spr,uov_bus,gvb_bus,gvb_tram,htm_bus,htm_tram}_{map2d,map3d}.png`), wired through `LiveVehicleMarker` (`mode`/`operator`/`brandColor`), `MapVehicleSprites`, `MapVehicleBitmaps`, and `TransitRouteMap` (`FlatVehiclePuck` fallback for unmodeled rides).
- [x] R27. 12-vehicle 3D fleet expansion (`1.0.0-alpha27`, versionCode 44): added `ret_metro`, `ret_tram`, `ret_bus`, `gvb_metro`, `uov_tram`, `rnet_bus`, `arriva_bus`, `connexxion_bus`, `arriva_flirt`, `keolis_blauwnet_flirt`, `ns_icng`, and `ns_sng` to `tools/vehicle-sprites/models/`, exported 48 `xxxhdpi` sprites (`hero`, `track`, `map2d`, `map3d` = 76 total across 19 models), added shared `VehicleModel`/`VehicleModels` resolver (`data/model/VehicleModel.kt`) + persisted/live NS `trainType` enrichment on `JourneyLeg`/`JourneyDetailSheet`, updated `VehicleSprites`/`MapVehicleSprites`/`TripTrack`/`TripIcons`/`LiveVehicleMarker` + `AppUpdateHistory.kt`.
- [x] R28. Low Power Mode fix, compact 9292-inspired Planner cards, routing/live-update reliability, 11 Liquid Glass themes, and app-wide optimization (`1.0.0-alpha28`, versionCode 45): fixed `Modifier.tactile` dropping upstream modifiers in low power/reduced motion (`Tactile.kt`), added opaque theme-matched low-power fallbacks & skipped offscreen blur/fog (`NanarTheme`, `LiquidNode`, `LiquidState`, `ui/kit`, `ui/journey`, `ui/map`), expanded `GlassThemeStyle` to 11 themes (`OBSIDIAN`, `GRAPHITE`, `COBALT`, `PETROL`, `INDIGO`, `BORDEAUX`, `PINE`, `GLACIER`, `AMETHYST`, `TITANIUM`, `COPPER` in `GlassPalettes.kt`, `ThemeStrings.kt`, `GlassThemePill.kt`, `SettingsScreen.kt`, and `docs/design/nanartravel_theme_lab.html`), redesigned `JourneyOptionCard2` (~84–92dp, 4–5 cards visible) with compact `CompactRideBadge`/`CompactStatusPill`/`CompactJourneySkeletonCard` + `PlannerPreviews`, eliminated per-scroll recompositions & main-thread I/O across `Planner`, `Departures`, `Saved`, `Settings`, `AppShell`, `TabHost`, `MainActivity`, and `widget/`, and hardened routing/live-updates (`JourneyLeg.cancelled`/`Journey.isCancelled`, stable IDs, viable-first merging, `JourneyOptimization` boundary/dominance/fewest-transfer fixes, chronological `later`/`earlier` paging, `LiveTransitRepository` `Deferred` coalescing & `CachingNsTrainInfoService`, parallel `LiveRides` with door-to-door delay sync & origin-board cancellation propagation, `LocationTracker` balanced/async geocoder fallback). Verified via `assembleDebug`, `testDebugUnitTest`, `lintDebug`, signed `assembleRelease` + `apksigner verify`, Compose previews, and live `emulator-5554` Petrol low-power QA.
- [~] R29. Departures polish, all-mode vehicle route plans, honest live status, Planner UX, place-label durability & Saved cleanup (`1.0.0-alpha32`, versionCode 49): switched `DepartureRow2` to `CardShape` with `8.dp` spacing (`DeparturesScreen`), added `/api/v1/trip` (`TransitousApiService`, `TransitousMappers.mapTripToDetails`, `LiveTransitRepository.departureRouteDetails`, `DepartureDetails2` all-mode stop expansion + unavailable fallback), propagated `isRealTime` with OVapi/KV78 regional merge (`Models`, `TransitousMappers`, `LiveTransitRepository`, `DeparturesScreen`, `DelayChip`, `JourneySheetHeader`), gated `nextCommute` when `to.isBlank` and added `clearToStation()` + `X` button (`PlannerViewModel`, `SettingsRepository`, `PlannerScreen`, `PlannerDock`, `TabHost`), replaced R8-fragile `TypeToken` JSON in `SavedPlaces.loadLabels()`/`persistLabels()` with `JsonParser`/`JsonObject` + `.commit()` + `proguard-rules.pro` + nullable `JourneyCodec` fields, and cleaned up `SavedScreen` repetition + permanently dismissible `alertsHintDismissed` (`SettingsRepository`, `SavedScreen`, `LiquidStrings`, `AppUpdateHistory`).
- [x] R29. Apple-style Liquid Glass bubble morphing & app-wide tactile spring micro-animations (`1.0.0-alpha29`, versionCode 46): added `shouldSnapMotion()` and `NanarSprings.liquidBubble()`/`liquidBubbleClose()`/`iconPop()` (`MotionTokens.kt`), built reusable `LiquidPopover` (`LiquidPopover.kt`, `LiquidPopoverMath.kt`, `LiquidNode` `layer.alpha` fading, `LocalLiquidInteractive` rapid mid-close tap passthrough) powering the Journey reminder bell droplet (`JourneyDetailSheet.kt`, `JourneyFooter.kt`), restored blackout-free origin-anchored `LiquidSheet` bubble morphing (`SheetMorphMath.kt`, `SheetMotion.kt` with `updateMotionMode` Low Power Mode persistence and overshoot-safe `TransformOrigin`) + `LiquidPage` origin lift (`GoogleMap`-safe), wired exact `BoundsCapture` `origin` rects on every sheet/page trigger across Planner, Departures, Saved, Settings, Journey, and Map, and added interruptible spring micro-animations app-wide (damped bell ring + glow, favorite heart pop, smooth refresh finish-turn, `+180°` swap spin resetting to `0°` at rest, rotating disclosure chevrons, nav tab icon pops, `GlassThemePill` & `GlassIntensityPreviewTile2` morphs, `UpdateSummarySheet` directional tabs, focused map legs, and instant snapping in Low Power / reduced motion). Verified via `assembleDebug`, `testDebugUnitTest` (61 classes / 390 tests, including `LiquidPopoverMathTest`, `SheetMorphMathTest`, `SheetMotionTest`, `JourneyMotionTest`), `lintDebug`, live `emulator-5554` Motion QA, signed `assembleRelease`, and `apksigner verify`.
- [x] R30. iOS 26.2 RC / ColorOS 17 liquid animation refinement & 120fps `Options` sheet lag elimination (`1.0.0-alpha30`, versionCode 47): cached `SheetHost` quarter-res `BehindBlurSnapshot` with `CompositingStrategy.Offscreen` (recording & blurring once per sheet open, GPU-animating `small.alpha` only), dropped `LiquidSheetFrame`'s duplicate AGSL `.liquid` pass, removed `SheetBody`'s `sheetContentLiquid` / `Offscreen` `DstIn` masks and mid-open `footerPx` relayout, gated `innerShadow`/`dropShadow` to settled state (`0` SW Path Mask churn during morphs), refactored `LiquidPopover` to static resting-size measure with 4-edge droplet containment (`LiquidPopoverMath.kt`) + cached `QuantizedBlurPool` (`QuantizedBlurPool.kt`, `remaining.pow(1.3f)` optical focus-in/un-focus blur, `null` at rest & low power), converted `JourneyOptionsSheet2` (`PlannerPickers.kt`) to keyed `LazyColumn` + per-field `@Stable JourneyOptionsDraft` + skippable cards, isolated sheet overlay state holders (`PlannerSheetsHost`, `DeparturesStationSheetHost`, `SavedDetailHost`, `SettingsSheetsHost`) eliminating behind-sheet recompositions, deferred station picker IME focus `180ms` + skipped frame-1 empty search (`StationPickerSheet`, `DeparturesStationSheet`), and refined Bell droplet socket tuck/rim (`JourneyFooter`), draw-phase pager chip focus (`JourneyPageTopBar`), staggered stops unveil (`TimelineRideRow`), `OptionsPill2` badge/icon morphs (`PlannerDock`), and quantized `DepartureDetails2` unveil. Verified via `assembleDebug`, `testDebugUnitTest` (62 classes / 395 tests), `lintDebug` (0 new warnings), `gfx_options.ps1` (`p50 150ms -> 101ms`, `p95 450ms -> 300ms`, `p99 1550ms -> 400ms` [3.9× tail-freeze cut], `2.9ms` median UI+Layout+Draw), live `emulator-5554` Motion QA, signed `assembleRelease`, and `apksigner verify`.
- [~] R31. Whole-app container-transform morphing & unified liquid glass source handoff (`1.0.0-alpha31`, versionCode 48): unified `ControlCapsule` -> Reminder `LiquidPopover` handoff (`LiquidPopoverPlacement.MorphAbove`, `LiquidPopoverHostState`, `sourceHandoff`, `sourceTint`/`sourceFallbackTint` draw-phase tint blend, `bellHighlighted`-matched `JourneyFooterCapsuleSourceGhost`, pivot-aware pinning, `0.001f` threshold, zero double-bubble & close button, Light Mode 6-layer GPU elevation shadow + directional cool hairline + top catch-light); replaced clamped-scale `LiquidSheet` morph with true world-bounds + undistorted corner-radius GPU clip morph + 4-edge proportional content containment (`ContainerMorphMath.kt`, `QuantizedRoundRectClipCache`, `isAnimating` overshoot guard, exact `0.001f` sourceHandoff opacity threshold), added zero-allocation `Modifier.morphSource(originKey, MorphSourceMode.Replace/Recess)` (`SheetHost.kt`) + `BehindBlurSnapshot` `hiddenOriginsSignature` trigger-swap refresh + stacked-sheet depth scaling + `originTint` blending + IME-locked closing insets + `SoftwareKeyboardController.hide()` + synchronous `StationPickerSheet`/`RenamePlaceSheet` dismiss + continuous Light/Dark Mode 6-layer GPU morph shadow, top catch-light, directional hairline, drag-persistent rim, and `SheetShape`-aligned 180ms `settleShadow` cross-fade (`LiquidScope.shadowAlpha`/`rimAlpha`, `LiquidNode`, `LiquidSheet.kt`, eliminating both open and close shadow/rim pops), fixed `SheetMotion` coupled `visualOffset` + C1 mid-open close + C0 predictive-back `reopen()` spring reversal (`SheetMotion.kt`, `SheetHost.reopenOrigin`/`reclaimClosingEntry`, `LocalLiquidInteractive` passthrough on closing `LiquidSheet`/`LiquidPage`/`LiquidCard`, `key(...)` + guarded dismiss + `reopenOrigin` across `PlannerScreen`, `SavedScreen`, `AddRouteSheet`, `DeparturesScreen`, `DepartureDisruptions`, `PlannerDisruptions`, `PlannerPickers`, `SettingsScreen`, and `AppShell`), upgraded pure-Compose `LiquidPage` (`JourneyDetailSheet`) to true ColorOS 17 / iOS card-to-page container transform with immediate `targetPage` origin sync, earlier closing chrome fade, `MorphSourceMode.Recess` transparent `PlannerHero` live bounds, live-refresh invalidation, row-level tall-card auto-reveal & `origin = null` fallback (`LiquidViewingLayout` `listState` + `exclude(WindowInsets.ime)`, `LiquidPage` closing-safe nullable origin update, `plannerJourneyListIndex`/`isLazyItemUnobstructed`/`savedRouteListIndex`/`savedRowOffsetInList`/`savedRowScrollOffsetPx` in `PlannerScreen`/`SavedScreen`/`SavedRouteCards`, keeping `JourneyMapPage` `hasPlatformMap = true` GoogleMap-safe + staggered control entrance), deferred `RenamePlaceSheet` IME focus `180ms`, added tactile `SettingsHero2` pill, eliminated `LiquidDock` `0.4..0.5` blank morph gap & overshoot brick-walling + coarse 8-step corners + added `springFrameRate`, refined `LiquidNavBar` `+` droplet budding & `snapMotion` consistency across scrub/low-power, `TabTransitions` glide, `LiquidPickers` pull-to-refresh droplet tension, and tactile `LiquidIconButton` dismiss on `LiquidBanner`/`LiquidSnackbar`. Verified via `assembleDebug`, `testDebugUnitTest` (64 classes / 419 tests / 0 failures), `lintDebug` (0 new warnings), live `emulator-5554` 4× slow-motion QA (Dark & Light modes: Bell capsule morph & Light Mode elevation shadow, offscreen Plan & Saved Row auto-reveal + live `ScheduledTrip` unsave `origin = null` slide-away, Light & Dark Mode `Time` settled-to-close shadow/rim continuity, live Gboard IME station-tap close with `mInputShown=true->false` and `show_ime_with_hard_keyboard=1` reset to `0`, mid-close `From->To` & `Options->Time` trigger swaps; 0 app `logcat` errors), signed `assembleRelease`, and `apksigner verify`. Awaiting real-phone (S25 Ultra) 120Hz feel check.

## Phase 6, field test (approved by the user on 2026-11-10: "Yes, all of it")
The user wants to hand a real APK to themself and their brother. The review behind this phase, with the method per
item, is in **[REVIEW_2026-11-10.md](REVIEW_2026-11-10.md)**. The user accepted its defaults: `minSdk` 26, the
destination at start is the last one used, the location permission is asked once at the first start, 30 minutes
away resets the origin to the current location, the PRD moved to `docs/`.

Another agent's pass (29 files, following the PRD now in `docs/`) was committed as `9a68ff1` and cleaned up in 6A.
The review lists what was kept and what was undone (W1 to W8).

- [x] 6A. Base committed (`9a68ff1`) and cleaned: the kit is gone, what was used lives in `ui/components/PowerState.kt`
  and `LivePulse.kt`. No display mode is forced any more. `@Immutable` is back on `Journey` and `JourneyLeg`. `minSdk` 26
  again. The low-power switch reads "Minder effecten". The PRD moved to `docs/` with a warning on top. Version 0.9.1 (2)
- [x] 6B. The Planner opens with the GPS position as its origin: `PlannerViewModel.startAtCurrentLocation` (once per
  start) and `onAppResumed` (30 min away is a new start, 2 min refreshes the fix), called from `ui/StartAtLocation.kt`.
  `LocationTracker.lastKnown` shows a position at once, `freshLocation` gives up after 8 s. `TripKey.gpsCell` puts the
  position, rounded to about 100 m, in the trip cache key. Setting "Start bij huidige locatie" (on). The permission is
  asked once, at the first start. A refusal for good opens the app's settings page (`util/AppSettingsLink.kt`).
  The location chip uses the same two steps (`locate`). Tests: `StartAtLocationTest`,
  `DoorToDoorNsDetailsTest.aMovedGpsPosition...`. Seen on the emulator (`emu geo fix 5.11 52.089`): a spinner in the
  From field, then "Huidige locatie • Stationshal, Utrecht" with NS details on the GPS journeys
- [x] 6C. More glass. Each screen records its list (`listBackdrop` in `OneUiViewingInteractionLayout`, handed down as
  `LocalScreenBackdrop`), so glass inside a screen can blur it: the Planner dock and folded pill (`SearchDock.kt`,
  new colour `dockGlass`), the Departures station bar, and the edge under the title (was a gradient). Sheets blur
  the screen behind them again and have a frosted container (`HostViewBlur`, `sheetGlass`), off in battery saver.
  The Planner dims itself 0.2 behind a sheet (0.55 without blur). Two soft glows low on the canvas give the dock
  colour to blur, cards have a faint top light. **Dropped from the plan:** stronger glows everywhere (small text on
  the canvas would fall under 4.5:1: it is 3.96 at a glow centre in light mode already), and blur under the dock
  (the gradient there still hides the slivers, and the app-wide edge fade already blurs that strip).
  Seen on the emulator in dark and light: dock, folded pill, sheet over a blurred Planner, station bar. **Not
  measured:** scroll jank (the emulator on this PC is too slow to say anything). Measure on the phone
- [x] 6D (the code part). Version 0.9.1 (2), shown in the Settings header (`AppStrings.versionLabel`). Raise
  `versionCode` and `versionName` in `app/build.gradle.kts` for every APK that is handed over. A crash is written to
  `filesDir/last_crash.txt` (`util/CrashLog.kt`, installed first in `NanartravelApplication`), and Settings then shows
  a card to share or clear it. Settings shows an amber card while the phone may pause the app in the background
  (`BackgroundLimitCard`, `isIgnoringBatteryOptimizations`), with a button to the app's settings page
- [ ] 6D, **for the user, before the first APK is shared** (see REVIEW section 6D for the commands):
  - [x] 6D1. Done 2026-11-10: `release.jks` (CN=Anuoar Nicolaas, SHA-1 `78:C5:6F:ED:5B:57:87:92:FC:1A:0F:A9:17:F0:7B:F4:B0:1F:40:82`)
    and `keystore.properties` exist, and `assembleRelease` signs with them. Back both up. Until then a release build is signed
    with this PC's debug key, and an APK signed with one key cannot be updated by one signed with another
  - [ ] 6D2. Add the release key's SHA-1 to the Maps API key in Google Cloud, or the map stays blank. In the same
    screen, restrict the key to "Maps SDK for Android" only (see "What the app costs" below)
  - [ ] 6D6. Phase 2 on a real phone: start a trip, a 5 minute reminder with the phone locked, a platform alert,
    the widget, a reboot
  - [ ] 6D7. Smoke test of the release build on a phone: NS search, GPS search, bus stop board, save a trip, kill
    and reopen it, open the map
- [x] 6E. One tap on Later or Earlier no longer starts up to five requests: `TransitRepository.isLoadingJourneys`
  tells `JourneyPlanner.later` and `earlier` that an empty answer is still on its way (`JourneyPlannerTest`). The
  platform alert banner sits above the dock on Planner and Departures (`LocalDockHeightSink`, `bannerLift`).
  **Left open:** a fresh install still starts with Eindhoven as the destination (the user chose "last destination"
  over an empty one, and a new install has no last one)

- [x] 6F. The map follows the real track (the user's report, 2026-11-10: lines cut straight across the map).
  `JourneyLeg.shape` holds the line a ride follows over the ground. `path` stays the stops, for distances and fares.
  Transitous sends it with every leg (`legGeometry`, an encoded polyline with **7** decimals, `RouteShapes.decodePolyline`).
  NS trips have none: `NsTrackShapeLoader` asks `v2/journey?train=` for every station the train passes (also
  `PASSING` ones, their code is the part of `id` before `_`) and then `Spoorkaart-API/api/v1/traject.geojson?stations=`
  for the rails. That API answers with an empty line for stations that are not neighbours, so all of them must be
  named. Two NS requests per train, when a journey sheet opens (`mapJourney` in `JourneyDetailSheet`), remembered
  for the session. Saved trips now store `shape` and `trainNumber`. Without an answer the map keeps straight lines.
  Tested live with curl (UT to EHV: 320 points from NS, 310 from Transitous) and in `RouteShapesTest`.
  **Not seen on a device yet.** Version 0.9.2 (3)

- [x] 6G. The launcher icon is the user's own artwork (2026-11-10): `docs/app-icon-source.jpg`, an isometric map with
  an NS train, a bus, the Dutch flag and the N in the bottom right corner. `tools/make-launcher-icon.ps1` (with
  `tools/LauncherIcon.cs`) makes `res/mipmap-*/ic_launcher_art.png` from it: the adaptive icon's foreground, full
  bleed, so the launcher's own shape crops it. The artwork is wider than tall (1390 x 1209 px), so the icon shows
  a 1300 px square of it: 90 px less on the left, and 31 px above and 60 px below where the edge pixels repeat.
  That keeps the N whole under a One UI squircle. A round launcher cuts into the N: that cannot be solved with
  this artwork. Do not squeeze the picture to fit. The old vector train is now `ic_launcher_monochrome.xml`
  (themed icons only). Splash and notification icon are unchanged. Checked as a squircle preview
  (`-PreviewDir`) and in the built APK. **Not seen on a home screen yet.** Version 0.9.3 (4)

- [x] 6H. Two reports from the user's phone (2026-11-10). (1) The Planner's quick chips (Current location, Home,
  Work) ended in a hard cut under Options. `Modifier.fadingScrollEdges` (`ui/components/FadingEdges.kt`) fades an
  end of a scrolling row while there is more to scroll that way, also on the picker's Home/Work row. (2) The widget
  did not show a newly saved route: it was only redrawn when the process started and by `TripCheckWorker`, and a
  failed journey request left it unchanged. `NanartravelApplication` now redraws it whenever the route it shows
  changes (`NextTripWidget.routeOf`), and `update` draws the route first and the times when they arrive.
  **Not seen on the phone yet.** Version 0.9.4 (5)

- [x] 6I. Two home screen widgets in the app's style (the user's request, 2026-11-10). Code in `widget/`, the Next
  trip provider stays `alerts/NextTripWidget` (placed widgets are bound to that class name).
  - **Next trip**: the pinned saved route (else the first). 2x1: departure time, delay, line and platform. 4x2:
    times door to door, status capsule (on time green, delay amber up to `MINOR_DELAY_MINUTES`, red above), the
    walk and each ride as line badges in their own colours, duration, platform (amber when changed), "Leave 15:30"
    when there is a walk first. A tap plans that route in the Planner (`MainActivity.EXTRA_SAVED_ROUTE_ID`).
  - **Departures**: the station last opened on the Departures tab (`SettingsRepository.boardStationJson`, never the
    GPS board), else the tab's first built-in station. Departures now also opens on that station. One to six rows by height, each with badge, destination,
    platform, planned time and delay or "cancelled". A refresh button, the time of the last fetch, a tap opens the tab.
  - Look: the app's glass fallback colours (a widget cannot blur), a faint blue glow top left, a hairline edge, the
    launcher's own corner radius from Android 12. The app's theme setting applies (`WidgetTheme`): "System" sends
    light and dark colours along from Android 12 so a theme switch needs no redraw. Copy in `ui/i18n/WidgetStrings.kt`.
  - The picker preview and the first draw are skeleton shapes, never made-up times.
  - **Refresh, kept light** (see the comment on `widget/Widgets`): no `updatePeriodMillis`. The app redraws when what
    a widget shows changes, `TripCheckWorker` every 15 min, and a non-waking `setWindow` alarm when the shown trip or
    top row has left (with the screen off it waits). The board reuses its last answer for 10 min while 3 rows are left.
  Version 0.9.5 (6)

- [x] 6J. The live trip as an Android 17 Live Update that follows the traveller (the user's request, 2026-11-10;
  **the user's phone runs Android 17**, API 37, which `compileSdk`/`targetSdk` already are).
  - **Look** (`TripNotifications`): `NotificationCompat.ProgressStyle` (androidx core 1.19.1), the system template a
    promoted notification must use (no custom views). The journey is one line: a segment per leg in its line's colour
    (walks grey), a point where each ride starts, a destination flag, and the traveller as the vehicle of the current
    leg in a disc of the line's colour (`TripIcons`, side views `ic_trip_bus/train/tram/metro`, `ic_trip_walk`).
    Status "Arrive 17:05 · On time" in the Android 17 semantic colours (`SEMANTIC_STYLE_SAFE/CAUTION/DANGER`). The
    chip (`setShortCriticalText`) shows minutes to the next step while tracked.
  - **Position** (`TripTracks`, pure, `TripTrackTest`): from GPS when the phone is on the leg's line
    (`TripGeometry.toleranceMeters`: 300 m on a real track, up to 2 km on straight stop-to-stop lines), else the clock.
  - **Tracking** (`TripTrackingService`): a `location` foreground service, started only by Start trip (Android allows
    while-in-use location for a service started from the screen), fixes every 10 s but only after 10 m moved, a tick
    every 20 s, live times every 3 min. Without location permission the trip runs on the clock as before.
    **Replaced in 6M:** that drained the battery. GPS now runs in short windows only.
  - **Missed ride** (`MissedRides`, pure, `MissedRidesTest`; `TripWatcher`): from 75 s (120 s since 6M) after a ride's live departure,
    for 15 min: still at the stop while the timetable has it 500 m gone, or off its line. Two fixes 30 s apart must
    agree. Still on a late previous ride means the connection is lost. `TripReplanner` asks the planner for the next
    trip from here (or from the late ride's last stop). The Live Update turns red with that trip, one alert rings
    (channel `trip_missed`), with "Take 17:08" (`ACTION_TAKE_ALTERNATIVE`; with the time, a longer label is cut off
    at three buttons) and "Other trips" (the Planner, `MainActivity.EXTRA_PLAN_FROM/TO`). Back on the ride after all
    clears it.
  - Arrival now has its own notification id, so stopping the trip no longer removes "You have arrived" at once.
  **Seen on the API 37 emulator** with live NS data: the promoted Live Update (walker on the line, train segment,
  boarding point, flag, "Arrive 17:55 · +4 min" in red), the "9 min" status bar chip, the service in the foreground
  with type location, a real miss (started the IC of 16:54, stayed at Utrecht Centraal: at 16:57 "Missed the IC 3559
  at 16:54", "Take the IC 2761 at 17:08 · Platform 15", chip "Missed"), and taking that trip. **Not seen yet**: the
  vehicle icon during a ride, Samsung's Now Bar, and a walk along real streets. Version 0.9.6 (7)

- [x] 6K. 3D-style vehicles in the Live Update (the user's request after Uber's Live Activity, 2026-11-10). A
  notification cannot run a 3D view, so `alerts/art/` paints them in code with light, shade, glass and soft shadows
  (`BlurMaskFilter` on a bitmap canvas), in the line's livery (`VehiclePaint.livery`: NS yellow with the NS blue band,
  else the line or operator colour). `TopDownVehicle` is the tracker on the line, seen from above, nose forward, in
  the tracker's 40 x 20 dp box. `HeroVehicle` (+ `HeroDetails`) is a 3/4 view in the header (`setLargeIcon`): the
  ride being travelled or the next one to catch, also the suggested ride on a missed alert. Walking is a glossy
  bubble with the walker. Tuned first as a canvas prototype in the browser (not kept). `VehicleArt` caches the
  bitmaps. The flat side glyphs `ic_trip_bus/train/tram/metro` are gone. Seen on the API 37 emulator: the 3D NS
  train in the header while walking to it, and the top-down train on the line during a ride, placed by GPS
  (`docs/live-trip`). Not seen: bus, tram and metro on a real trip, and Samsung's Now Bar. Version 0.9.7 (8)

- [x] 6L. Real 3D models for the Live Update vehicles (the user's request, 2026-11-10, replacing 6K's drawn art where
  a model exists). **Sprite studio** in `tools/vehicle-sprites`: `python tools/vehicle-sprites/serve.py` (or the
  `vehicle-sprites` entry in `.claude/launch.json`), open http://localhost:8777. Three.js (r169 from jsDelivr) loads
  each `.glb` in `models/` with neutral studio light (`RoomEnvironment`, `NeutralToneMapping`) and a contact shadow
  (`shadow.js`), in two locked views (`vehicles.js`, angles in model-viewer's camera-orbit terms): the header at
  -35deg 75deg (perspective, framed on the nose by `heroFocus`/`heroDistance`) and the line at 90deg 0deg (truly
  orthographic, nose right). The left end fades where the vehicle runs out of the picture. "Export all to the app"
  writes transparent PNGs at 4 px per dp into `res/drawable-xxxhdpi` (`vehicle_<id>_hero` 384x256 for 96x64 dp,
  `vehicle_<id>_track` 160x80 for the 40x20 dp tracker). Three.js rather than `<model-viewer>`: model-viewer has no
  orthographic camera, and the export needs exact framing.
  Models (SketchUp exports from the user, Y up, along X, materials made double-sided): `ns_ic_virm.glb` (VIRM-6) and
  `ns_spr_slt.glb` (SLT). `VehicleSprites` maps NS Intercity and Sprinter to them (only in NS yellow). **No models yet
  for bus, tram and metro** (`uov_bus.glb`, `gvb_tram.glb`, `ret_metro.glb` are listed in `vehicles.js`): those still
  use 6K's drawn art until the files are added, exported and mapped in `VehicleSprites`. Seen on the API 37
  emulator on a running IC 3575 (VIRM): the model in the header and from above on the line
  (`docs/live-trip/5-model-sprites.png`). The emulator's first minutes after a cold boot raise "not responding"
  dialogs (load above 30, also for System UI): wait them out. Version 0.9.8 (9)

- [x] 6M. Battery, live refresh and "not missed" (the user's phone report, 2026-11-11: 4.8% of the battery on a two
  hour trip, GPS on for 1 h 51 of it; times on the trip not updating; a wish to refresh by hand and to overrule a
  missed alert).
  - **Why times never updated:** `refreshedLive` planned the whole journey again from `journey.from`. From the GPS
    position that search starts wherever the traveller is by now, so it never returned the trip. Now a journey with a
    GPS end, or one the whole search no longer returns, is brought up to date **ride by ride**
    (`data/planning/LiveRides.kt`: one stop-to-stop request per ride not yet arrived, matched on planned departure
    plus train number, trip id or line). It keeps its id, walks and track. `LiveRidesTest`.
  - **Battery** (`TripSchedule`, pure, `TripScheduleTest`): GPS only while walking with the screen on
    (`TrackingNeed.WALK`) and for at most 4 minutes after a ride's departure plus 2 minutes of grace
    (`BOARDING_CHECK`, ends at once when the traveller is seen on the ride). During a ride the vehicle's place on the
    line is the timetable with live delays. `TripFixes` switches the fused provider; `TripMemory` drops a fix after
    45 s so an old one cannot pin the train at its first stop. No 20 s timer any more: with the screen off nothing
    runs between alarms, with it on the trip redraws every 30 s. Live times: at every step, when the screen comes on
    (if older than 90 s), and in between at half the time to the next step (3 to 15 min, `TripSchedule.nextWake`).
    The status bar chip is the system's own chronometer (no `setShortCriticalText`), so it needs no redraws.
  - **Refresh by hand:** a Refresh action on the Live Update (`TripReceiver.ACTION_REFRESH`) and a refresh button in
    the journey sheet (`JourneySheetActions`, `JourneyTripControls.refreshJourney`), for any journey not yet arrived.
    Both skip the cache (`TransitRepository.expireJourneys`). The notification shows when times were last checked
    ("Arrive 17:05 · On time · ↻ 16:41"). The sheet of a trip in progress follows the notification's journey.
  - **Missed alert:** "I'm on it" (`ACTION_NOT_MISSED`, `ActiveTripController.dismissMissed`) takes it back and that
    ride is not checked again (`TripMemory.settledRides`). "Other trips" is now a tap on the alert itself. Before an
    alert, the times are asked for once more: a ride that turns out late is not missed. Grace 75 s to 120 s.
  - Also: the Settings header shows the app's name instead of "Settings" twice.
  **Seen on the API 37 emulator** with live NS data: GPS on while walking with the screen on, off within a second of
  the screen going off, off for the 10 minutes waiting at the station, on again exactly at departure + 2 min for the
  check, off for good after "I'm on it". A real miss with the screen off (IC 3553, "Take the IC 2755 at 15:34"),
  "I'm on it" taking it back (`docs/live-trip/6-*`, `7-*`), Refresh on the notification (↻ 21:41 to 21:43) and in
  the sheet ("Trip updated at 21:43"). **Not measured yet:** the battery on the phone itself. Version 0.9.9 (10)

## Phase 7: motion and liquid glass (approved 2026-11-11, plan in [docs/PHASE7_MOTION_GLASS.md](docs/PHASE7_MOTION_GLASS.md))
The user allowed ambient motion (it may move while idle), within the stop conditions in the plan's section 2.
- [x] 7A. Motion foundation, `ui/motion`. `NanarSprings` (snappyMicro, bouncy, fluidMorph, settle, calm): the only place
  spring numbers live; `OneUiMotion.bounce()` now points at `bouncy`. `tactileScale` (`TactileSize.Control` 0.94,
  `Card` 0.97 with a 3 degree lean toward the finger): driven by the press events, a release waits until the squish
  has landed (at most 80 ms) instead of a fixed hold. `oneUiBouncy` / `oneUiBouncyClickable` delegate to it, so no
  call site changed. `NanarHaptic` (Press, Step, Threshold, ToggleOn/Off, Commit, Reject, Alert): every haptic goes
  through it; new: Commit on Start trip, on saving a trip, on fresh times; Reject on a refresh without an answer.
  `AmbientClock` (`rememberAmbientClock` in `NanartravelApp`, `LocalAmbientClock`): one clock, ticks only while a user
  is subscribed and the app is started, stops with battery saver or "Minder effecten". `liveTransitPulse` runs on it
  and asks `preferredFrameRate(FrameRateCategory.Normal)`. Tweens that moved things are springs now: tab switch (a
  6% glide by tab direction, scale 0.985, fade), header glow, sheet behind-blur, chip-row edges. Left as tweens on
  purpose: opacity fades, the map draw-in, the loading shimmer and refresh spinner loops.
  **Measured on the API 37 emulator, frames in 10 s:** Planner with the live pill 439, app in the background 0,
  "Minder effecten" on 15 (the minute and countdown updates). Version 0.10.0 (11)
- [x] 7B. Glass foundation, `ui/glass`. `Backdrop.kt` moved there from `ui/components` (all imports updated).
  `GlassLight` (`LocalGlassLight`, one per app): the light every glass edge catches, from the top left, wandering 9
  degrees on the ambient clock and sweeping 14 degrees with the screen's scroll (`OneUiViewingInteractionLayout`
  sets `scrollSource`). `specularBorder`: a gradient made once per size and only rotated per frame; when moving it
  sits between two `graphicsLayer`s, so a frame redraws only the 1 dp edge, never the blur or the text under it.
  It replaces the flat strokes on `glassSurface` and `SquircleCard`; chips (`frostedCapsule`) keep their static edge.
  `GlassShaders`: the AGSL rim lens (bend 7 dp over a 16 dp rim, a slight colour split), Android 13+, chained after
  the blur on the blur's own layer (`FrostedGlassNode.applyEffect`, rebuilt only when the glass's place in its layer
  changes; the corner radius is read from the shape's outline). `liquidGlass(depth)`: `Chrome` (nav bar) and `Dock`
  (search dock, station bar) have the lens, `Panel` not. **Checked on the API 37 emulator:** a debug build that tinted
  the rim red showed it exactly along the dock and the nav bar (`docs/phase7/7b-lens-rim-test.png`); at 7 dp the bend
  is subtle over the dark blur, as meant. Frames in 10 s: Planner 272, Settings 548 (the glass light), background 0.
  Version 0.10.1 (12)
- [x] 7C (part 1). In-window liquid sheet, journey sheet first. `LiquidSheet` (`ui/components`) is a portal: the
  screen keeps it in composition, the host at the app root (`LiquidSheetScene` in `NanartravelApp`, around screens,
  edge fade and nav bar) draws it as the top layer of the same window. Without a host (previews) it falls back to
  `OneUiBottomSheet`. Its content composes at the root, so it sees the app's composition locals, not the screen's.
  `SheetMotion` (`ui/motion`): one `Animatable` offset, `NanarSprings.settle`, rubber band above rest (6% max),
  closes when flung down (> 1600 px/s) or let go past 30% (`closesOnRelease`, unit tested), haptic `Threshold` when
  crossing it. `SheetMotion.nestedScroll`: pulling down with the content at its top drags the sheet; pushing up lifts
  it first. `PredictiveBackHandler` shrinks it toward its bottom edge. The app behind blurs (28 dp, Android 12+, not
  with low power), shrinks to 0.96 and leaves accessibility (`clearAndSetSemantics`) frame by frame with
  `host.progress`; the sheet is a pane (`paneTitle`, dismiss action "Close"). The planner's own dim and scale are
  gone. **Design choice:** the sheet does not sample the backdrop with `liquidGlass`: the app behind is already
  blurred as one layer, so a second blur would cost a full-screen pass for no visible gain. It is `sheetGlass` over
  that blur, with the moving light (`specularBorder`) on its edge. **Bug found and fixed in testing:** a drag or
  fling that closed the sheet must call the screen's dismiss directly, not the animated dismiss (that one is a no-op
  while closing), or the planner keeps the journey selected and the next tap does nothing.
  **Checked on the API 37 emulator:** opens, follows a drag in its content and on its handle, springs back, closes
  on a drag past 30%, back, the close button and a scrim tap; the planner then opens it again. Flick velocity can't
  be checked there: `adb input swipe` lifts more than 40 ms after its last move, so Compose reports 0 px/s. Check
  a flick on the phone. Frames in 10 s with the sheet open: 174 (the light on its edge). Version 0.10.2 (13)
- [x] 7C (part 2). Every sheet is a `LiquidSheet` now (time, options, station picker, add route, disruptions);
  `OneUiBottomSheet` is left only as the fallback without a host (previews). `LiquidSheet(origin = rect)`: a sheet
  opened from a control grows out of that control's bounds (root coordinates) and folds back into it when closed by a
  button, back or a tap outside; a drag or fling still slides it down. `SheetMotion(morphs)` adds a `morph`
  Animatable (`fluidMorph`); `sheetSurface` (`SheetMorph.kt`) clips the pane to a rounded rect lerped from the origin
  to the sheet, content fades in over the second half (`morphContent`), the moving edge light joins once settled. The
  planner's time, options and station sheets grow out of the search dock (`DockBounds`, kept outside state so the
  shrinking app behind does not recompose the planner). **Rule:** a sheet's content composes at the root, after the
  screen: a `FocusRequester` in it must be requested from inside the content (the station picker does that now).
  Checked on the API 37 emulator: options grows out of the dock (caught mid-morph exactly on the dock's bounds),
  folds back on Back; the station search types with the keyboard up and the sheet above it.
- [x] 7D. Route card to sheet: the journey sheet grows out of the tapped route card (`cardAt`, by journey id, dropped
  when the card leaves the list). **Not done, on purpose:** shared elements for the times, badges and ribbon. The
  card and the sheet live in different compositions (screen and root layer), so `SharedTransitionLayout` would have
  to wrap both and every animated scope; the container morph gives the continuity at a fraction of the risk.
- [x] 7E. `pourIn` (`ui/motion/PourIn.kt`) replaces the list entrance: 28 dp in dp (was 24 px), 38 ms steps, 7 rows,
  spring 0.74/360; `oneUiListEntrance` delegates to it. `PlatformBadge` fades its colours and resizes on
  `fluidMorph`, and a ring spreads out from it once when the platform changes (`changeRipple`, still at rest). The
  alert banner enters and leaves on springs and grows with a longer text.
- [x] 7F. The journey map is a `LiquidPage` (full screen in the app's window, `LiquidPage.kt`) instead of a `Dialog`:
  it rises on a spring, the back gesture lowers it (by layout, since a map ignores layer transforms), and while it is
  all the way up the app behind is not drawn (`host.pageCovers`). Its legs fold away with a drag down on the controls
  or a tap on the handle (`LegStripFold.kt`); the camera padding follows when they settle, not per frame. Live
  vehicles get a breathing halo (`LiveVehicleHalo`, a `Circle`) stepped to 12 sizes per 2.4 s, about five map
  redraws a second, still with low power. Checked on the emulator: opens, folds (the Google logo moves down with
  the padding), Back returns to the journey sheet. The halo needs a live vehicle: check it on the phone.
  Frames in 10 s: Planner 271 (as in 7B), options sheet open 188. Version 0.10.3 (14)
- [~] 7G. Measure on the user's phone (needs the user: never drive their phone unasked).
  **Done 2026-11-12, part 1** (Galaxy S25 Ultra, 1440x3120 at 120 Hz, release 0.10.3, with the user's OK; the user
  then needed the phone back, so the rest ran on the emulator). Planner fine: 3.6% janky scrolling, idle 0.2%. An
  open journey sheet was not: 69% janky dragging and 95% janky at rest, frames of 30 to 36 ms, the render thread
  spending about 16 ms per frame issuing commands. Three causes, all fixed in 0.10.4 (15):
  1. Anything that asked for a frame re-blurred the whole screen behind the sheet (28 dp, about 105 px on that
     phone). `SheetBehindBlur.kt` now records the app once and blurs it in a quarter-size layer, stretched back:
     same look, a sixteenth of the work. Emulator, sheet at rest: 84 ms frames became 18 ms; dragging 75 became 35.
  2. The ambient clock asked for every frame (120 a second). The glass light now steps (`AmbientClock.steppedWave`,
     120 steps per 11 s, about 11 redraws a second), the live pulse too (28 steps per 1.4 s), and the app behind an
     open sheet gets a held clock (`AmbientClock.heldWhen { host.covering }`), still under the blur. Planner at rest:
     626 frames in 5 s became 150 on the phone.
  3. The journey sheet drew every frame by itself: the refresh button's infinite spin ran while not refreshing
     (now only while refreshing), and the map card was a live `GoogleMap` (it renders continuously, and every map
     frame is a frame of the app). The card is a preview without gestures, so it is now **lite mode**
     (`GoogleMapOptions().liteMode(!interactive)`, no draw-in animation, no halo; the full-screen map stays live).
     A journey sheet at rest now draws about 11 frames a second instead of 59.
  **Still to do on the phone:** install 0.10.4 and run the same measurements (the commands above: gfxinfo reset,
  then scroll or drag, then `dumpsys gfxinfo`); **check the lite map card shows the route, in light and dark mode**
  (the emulator draws no Google map tiles at all, so it could not check this); a quick flick on a sheet; a live
  vehicle's halo on the full-screen map; battery after 10 minutes on the Planner, with and without
  "Minder effecten".

**What the app costs (checked 2026-11-10): nothing.** No backend, account, ads, store listing or paid SDK.
- Google Maps: the map is the `Maps SDK` SKU, which Google lists as unlimited at no cost. It stays that as long as
  the app uses **no map ID** (cloud styling makes it `Dynamic Maps`, 10,000 free loads a month, then paid), no
  Street View, and no Google web service (Places, Directions, Geocoding). Addresses come from Android's own
  `Geocoder` and from Transitous, navigation is an intent to the Google Maps app. Keep it that way. The lite-mode
  map card (since 0.10.4) is the same SKU: Google merged Mobile Native Static and Dynamic Maps into `Maps SDK`.
- The Maps key is inside every APK that is handed over. Restricted to this app (package and SHA-1, see 6D2) and
  to "Maps SDK for Android" only, a copied key cannot run up a bill.
- NS API (free subscription, calls are limited by NS), Transitous and OVapi (free, see Data rules).
- Without a Maps key the app still works, on `SchematicRouteMap`.

**Standing instruction from the user:** after every change to the app, raise `versionCode` and `versionName` and
build the signed release (`assembleRelease`), unasked. Check with `apksigner verify --print-certs` that the signer is
`CN=Anuoar Nicolaas` and not the debug key.

**Emulator pass on 2026-11-10** (debug build, `Medium_Phone_API_37.0`, started with `-no-window -gpu host`): all of
the above opened and looked right. Found and fixed there: the folded pill showed only the origin when that was a GPS
address (each end now gets half the room, and the pill shows only the time), and slivers of the list showed between
the dock and the navigation bar (the gradient under the dock is solid sooner).
**Still to do on a real phone:** the first-start permission question on a fresh install | scroll jank with the
release build (`dumpsys gfxinfo nl.nanartravel.app`, REVIEW 6C has the budget) | the start after 30 minutes away |
the crash report card (it only shows after a real crash).
**Noticed, not changed:** halfway a scroll the fading header (notice pill, disruption banner) shows through under the
saved route pills. That is the viewing area's parallax, older than Phase 6. The Settings header says "Settings" twice.

## Phase G: app-wide liquid glass (2026-11-12, the user's plan "Nanartravel app wide liquid glass.md", "implement it")
Version 0.11.0 (16). The user's four decisions taken as the plan recommended: sheets now sample a backdrop (reverses
7C, without a second blur), `minSdk 35`, a glass intensity setting, and G7 (glass over the map) left for later.
- [ ] G0. Baseline on the phone: still open, the user needs to run it (7G part 2 above).
- [x] G1. No cut-offs in sheets. `SheetBody.kt`: the content fills the sheet and scrolls under a floating handle (on
  a band of glass the content dissolves under) and an optional `footer` (`LiquidSheet(footer = ...)`, glass that
  samples the sheet's own content). Sheets add `Modifier.sheetInsets()` inside their scroll, so the first and last
  items rest clear. Journey actions and the Options sheet's Cancel/Apply are footers; the station results fade under
  the search field (`fadingTopEdge`). All six sheets use the insets.
- [x] G2. `minSdk 35` (the S25 and newer). Every `SDK_INT` gate is gone (16, also in alerts and widgets); the
  `fallbackTint` paths stay for "Minder effecten", battery saver and previews.
- [x] G3. `glass/GlassTokens.kt`: `GlassDepth` now carries blur, lens rim and bend (Chrome, Dock, Panel with lens
  on, Sheet, Control). `GlassIntensity` (Clear / Balanced / Frosted) scales every glass tint and the lens; Settings
  has it under "Minder effecten" (`settings.glassIntensity`, `LocalGlassIntensity`).
- [x] G4. Light for the glass: the bands behind the title edge and the dock glow 1.3x and 1.7x stronger (capped at
  42%), the Planner's foot glow takes the first journey's colour (`footGlow`), the app behind a sheet is lifted
  (saturation 1.5, x1.18 brighter in dark; 1.35 in light), scrims 35% to 20% (dark) and 18% to 14% (light).
- [x] G5. Sheets are lensed glass: `SheetGlass.kt` draws the already blurred app behind (`host.behindLayer`, a
  quarter size) where it shows behind the sheet, through the lens (`GlassShaders.lens`, no blur) on a quarter-size
  copy of the sheet, under a tint from 58% (short) to 84% (full height) in dark, 70% to 88% in light.
- [x] G6. Glass controls and lively touch: every button (`PressableSurface` -> `glassControl`) has the moving
  specular edge; the journey's refresh, heart and bell share one `controlCapsule` (real glass over the timeline in
  the footer). Every press (`tactileScale`, `PressLight.kt`): a light blooms under the finger, builds while held and
  spreads into a ring on release; buttons follow the finger like jelly (cards a third as much), then spring back.
  Off with low power, except the squish.
- [x] G6b (0.11.1, 2026-11-13, from the user's "Android Liquid Glass Development Guide"). The guide's library
  (`io.github.fletchmckee.liquid` 1.1.1) needs Kotlin stdlib 2.3.0 and JetBrains Compose 1.10 and would be a second
  glass engine, against Phase 7's no-new-dependencies rule; its model is ours (`liquefiable` = `backdropSource`,
  `liquid` = `frostedGlass`). Its optics are now in our shader instead: `GlassShaders.liquid` has a magnifying face
  (`refraction`), the curved rim (`rim`, `bend`), colour split (`dispersion`) and a rim lit from the top left
  (`edge`); each `GlassDepth` carries all of them plus `saturation`, within the guide's ranges. Frost is lighter so
  the glass shows what it bends (Chrome 28 to 16 dp, Dock 24, Panel 20, Control 12), and Clear / Frosted also scale
  the frost (0.6x / 1.4x). Checked on the emulator in dark mode: shader compiles, no crash, bars and sheets render.
- [ ] G7. Glass over the map: not done (recommended only if missed).
- [~] G8. Contrast reasoned for the brightest glow behind a dark sheet (textSecondary about 5:1). Emulator pass
  (release 0.11.0, light and dark): the journey sheet scrolls under the handle and footer with no hard line, the
  footer capsule and the press light show, a dark sheet is tinted glass instead of black, the Settings row works.
  A sheet at rest draws 59 frames in 5 s (0.10.4: 57). Hit on the way: `AppStrings` cannot grow (JVM limit, see
  CLAUDE.md); the new copy is `EffectsStrings`. Still to do on the phone: gfxinfo against G0, contrast by eye in both
  themes, the press light and jelly by hand.

## Phases 0 to 5: review plan (done)
**Goal, in the user's words:** "a nicer 9292 app that fits my Samsung phone's UI aesthetics", for personal use and maybe a
few friends or family. **Not a commercial or public product.** So no store listing, backend, analytics or crash service.

**The user has authorised every phase below: do not ask before continuing to the next one.** They expect rate limits
to interrupt the work, so this file must always show where things stand.

**How to continue (any AI model):**
1. Take the first unticked box below. Read the file map and the matching item in "Critical review".
2. Do only that item. Keep every file write or edit under 90 lines per tool call.
3. Run the build (see Build). Fix failures. Check it on the emulator if the item changes the UI or behaviour.
4. Tick the box, add anything the next person must know, and `git commit`. Then take the next box.

**Emulator rules (learned the hard way):** the user's own phone may be attached over wireless adb. Run `adb devices` and
always use `adb -s emulator-5554`. Do not use the IDE's screenshot or input tools then: they act on the phone. Screenshots:
`adb -s emulator-5554 shell screencap -p /sdcard/s.png`, `adb -s emulator-5554 pull /sdcard/s.png <temp file>`, then read the
file. Send one or two inputs at a time and check the top activity first: a blind tap script once ended up in a Google sign-in
prompt. Text typed before a sheet opens lands on the screen and can flip the theme.

**Data rules:** Transitous allows non-commercial use, needs attribution and a contact in the User-Agent, and treats more
than 720 `/plan` calls a day as heavy, so stay light. Never put the user's email in a request unless they ask.

`REQUEST_CONTACT` in `local.properties` is optional: an email or website for the Transitous User-Agent, the user's to choose.

**Checking UI without the emulator (preferred on this PC):** the PC has 15.5 GB RAM and often under 2 GB free, and the emulator
then thrashes ("System UI isn't responding"). Use the IDE's Compose preview renderer instead: build first, then render a
`@Preview`. **It recompiles only the file it renders**, other files come from the last build, so a preview that must show a
change in `X.kt` has to live in `X.kt` (see `PreviewSearchCardNarrow` in `PlannerScreen.kt`). App-wide previews are in
`ui/NanartravelPreviews.kt`. Use the emulator only for behaviour (navigation, network, notifications), with `-memory 2048`.

**Emulator speed:** after an install it can stay on the splash for 15 s or more with a load above 10, and the keyboard drops
keystrokes the first time it opens. Wait, look at a screenshot, and retype. This is not an app bug.

### Phase 0: safety
Checked on the emulator: 0b (Tiel, Station with 7 repeated trips no longer crashes), 0d, 0f, and the Room 2 to 3 migration (all 4
routes kept). The rest is covered by unit tests or reading the code, and should be looked at on the next emulator pass.
- [x] 0a. Git repo (branch `main`) with `local.properties` and signing keys ignored. Commit after every ticked box. Before
  each commit, check that `git grep --cached` finds neither key from `local.properties`. The zip snapshots are no longer needed.
- [x] 0b. Crash fix: repeated trips on a Transitous board (test stop: Tiel, Station)
- [x] 0c. Saved routes with a searched stop or address survive a restart (`fromStationJson`, `toStationJson`, Room v3)
- [x] 0d. Back goes to the Planner tab before leaving the app
- [x] 0e. First run: no seeded routes, language follows the device, no notification prompt at start, last search remembered
- [x] 0f. Nav bar no longer shifts on the Saved tab: the add button floats above it
- [x] 0g. Departure rows expand to show the whole message
- [x] 0h. The Next trip pill describes that trip, not the current search
- [x] 0i. Missed connections are shown, using NS `changePossible` and `reachable` as well
- [x] 0j. A trip with a cancelled leg is no longer offered
- [x] 0k. Reminders read live data when they fire, and the Settings switch works
- [x] 0l. Platform alerts stop polling in the background, the banner expires, no repeats after a restart
- [x] 0m. Add-route searches online, the picker has searching and no-results states
- [x] 0n. Journey cards show the busiest train's crowd level
- [x] 0o. Settings: data sources and attribution, plus a contact option for the Transitous User-Agent

### Phase 1: fast and clear
Checked in Compose previews (Planner, narrow Planner, search card, Saved, Departures). Not measured yet: the idle frame
count (1a), which needs a real device: `dumpsys gfxinfo nl.nanartravel.app reset`, wait 20 s, read it (was 252 frames).
**Memory:** during a build the emulator's system server crashes (`Can't find service: package`). So build, then
`./gradlew.bat --stop`, wait for `adb shell service check package` to say found, then install.
- [x] 1a. Clock split from data: `minuteTickerFlow` (`util/Time.kt`), `rememberSecondsUntil` and `heroCountdown` ("In 8 min",
  seconds only in the last minute) in `PlannerControls.kt`. Departures shows HH:mm
- [x] 1b. Transitous-only routes refresh every 3 min (`TRANSITOUS_REFRESH_MINUTES`), platform alerts every 60 s
- [x] 1c. Smaller Planner header (`viewingFraction` on `OneUiViewingInteractionLayout`), `OptionsPill` replaces the
  first/last mile pills, the first journey now shows on screen
- [x] 1d. Centred `ResultsPagerButton` pills, tighter journey card padding
- [x] 1e. Journey sheet: itinerary first, map last, no navigate button on the map card (the walk cards have one)
- [x] 1f. Saved: header shows the next saved trip, no "0 routes" flash (`isLoaded`), one-line route titles, clearer pin label
- [x] 1g. Departures: filters only for modes on the board, delays of 3 min or less amber (`MINOR_DELAY_MINUTES`), HH:mm clock
- [x] 1h. Settings: smaller header, no titles repeated inside cards. Theme button removed from the top bar
- [x] 1i. Picker: Home, Work and recent places (`SavedPlaces`, `PlaceShortcuts.kt`), cleared in Settings (`PlacesCard.kt`)
- [x] 1j. Contrast at least 4.5:1 (light tertiary, amber, on-time and dark tertiary darkened), icon buttons and segments 48 dp,
  chips take touches over 48 dp, no truncating "First mile" pills

### Phase 2: trip companion
Built and unit-tested. **Not seen on a device yet** (notifications, WorkManager, location and network cannot be checked in a
preview). Check on the user's phone or a working emulator: start a trip, watch the notification change at each step.
- [x] 2a. Start trip: `ActiveTripController`, `TripProgress` (pure, tested), `TripNotificationTexts`, `TripNotifications`
  (ongoing, `setRequestPromotedOngoing`, chronometer countdown, Stop action), `TripReceiver` (alarm at each step change,
  live refresh via `liveVersionOf`). No service: the system ticks the countdown. Button in `JourneyDetailSheet`.
  Manifest has `POST_PROMOTED_NOTIFICATIONS`. Now Bar on One UI not verified
- [x] 2b. The pinned trip is door to door (`withAccessLegs`), and says "Leave in" when there is a first stretch
- [x] 2c. A missed transfer shows "Replan from <station>", which sets From to it at the current time
- [x] 2d. `TripCheckWorker` every 15 min with network: alert routes and saved trips leaving within 3 h. Replaces polling
  for the closed app; `PlatformAlertWatcher.checkJourney` is shared
- [x] 2e. "Near me" chip on Departures: GPS position as the board, Transitous `nearbyStoptimes` 400 m, stop name per row
- [x] 2f. Opening an NS train row loads its next stops and make-up (`NsTrainInfoService`, `TrainDetails`, `DepartureDetails`)
- [x] 2g. Home screen widget (`NextTripWidget`, refreshed by `TripCheckWorker` and on app open) and app shortcuts (`shortcuts.xml`)

### Phase 3: signature design
- [x] 3a. Journey ribbon: legs sized by time in real line colours (Transitous `routeColor`)
- [x] 3b. Card morphs into the sheet, tab fade-through, list entrance
- [x] 3c. Living header: glow follows status and time of day (`HeaderMood`, `headerGlowColors`)
- [x] 3d. Platform flip: split-flap digit and its own haptic, only on a real change (`PlatformBadge`)
- [x] 3e. Train strip: real carriages and facilities in the journey sheet (`TrainStrip`, `CarriageUnit`)
- [x] 3f. Live dot: the train on map and timeline (`NsTrainInfoService.getVehicles`, `legProgressAt`, `livePositionsOf`)
- [x] 3g. Journey-shaped loading cards, route draw-in, animated splash (`JourneySkeletonCard`, `trimPoints`, `avd_splash_train.xml`)

### Phase 4: depth
- [x] 4a. OV-fiets stock and station facilities (`places-api/v2/ovfiets`, `places-api/v2/places`, `StationFacilities`)
- [x] 4b. Disruption overview (`v3/disruptions`, `v3/disruptions/station/{code}`, `DisruptionOverviewSheet`)
- [x] 4c. Via station, first class, discount (trip params `viaStation`, `travelClass`, `discount`, `TravelClass`, `FareDiscount`)
- [x] 4d. Share and add to calendar (`JourneyShareActions`, NS `shareUrl`), arrivals board (`v2/arrivals`, `BoardMode`)
- [x] 4e. Signed release build with R8 for the user's phone and for sharing with friends and family (`assembleRelease`, `proguard-rules.pro`, optional `keystore.properties`)

### Phase 5: audit (2026-11-09, branch `claude-fable-audit`)
A full read of the data, alerts, view model and map code, and a sample of the big screens. The user approved every item.
Compiled, unit-tested, and verified on the emulator (Planner dock open/folded with solid backing and bottom blur fade,
Departures dock, journey sheet pinned actions + reminder panel, full-screen map with bottom Back and solid 2D/3D switch,
2D pan stability, 3D chase view centered on the live vehicle puck).
- [x] 5a. No simulated vehicle: the map shows a train where the NS feed says it is, any other ride only while it is underway
  (`liveVehiclesOf`, `VehicleFix`). `simulatedRouteProgressFlow` and `interpolateVehicleAlongJourney` are gone
- [x] 5b. The 2D overview fits the route once and no longer undoes a pan or zoom when the vehicle moves. Only the 3D
  chase follows it. The route draw-in has its own effect, so it cannot stop halfway (`TransitRouteMap`)
- [x] 5c. Train positions refresh every 15 s while the journey sheet is open, in one request for position and heading, and
  only from 30 min before departure until arrival (`tracksLiveTrains`, `loadVehicles`)
- [x] 5d. Saving a trip is safe against two quick taps (`ScheduledTripRepository.writes`)
- [x] 5e. A failed disruptions request keeps what was known and retries after 15 s. It used to show "no disruptions" for 2 min
- [x] 5f. The "Disruptions & works" switch applies at once in Planner and Departures (it is a flow input now)
- [x] 5g. `PlatformAlertWatcher`: announced keys are ordered and locked, the oldest are forgotten. `appScope` logs a failed
  job and carries on. Both `!!` in app code are gone
- [x] 5h. Map: vehicle markers are no longer redrawn on every move, and a drawn line keeps its list of points.
  `tripControls` callbacks are built once (`tripActions` in `NanartravelApp`)
- [x] 5i. Cache: a Transitous-only route, and a search more than 15 min from now, are kept for one refresh window (175 s)
  and no longer fetched again every minute. Answers older than 10 min are dropped (`tripTtlMs`, `evictOldTrips`)
- [x] 5j. `TransitRepository` reads never wait and the new `fetch...` functions do (see CLAUDE.md, Architecture). No
  `runBlocking` or thread check is left. `PlannerViewModel` works out its state on `Dispatchers.Default`
- [x] 5k. Full-screen map: Back sits with the 2D/3D switch at the bottom
- [x] 5l. Journey sheet: Start trip, save and reminder are pinned at the bottom (`JourneySheetActions`), and the reminder
  choices open right above them. Close stays in the header. The sheet opens to full height, as half open the pinned
  actions would be off screen
- [x] 5m. **Reverses 1c, at the user's request:** the Planner search card and the Departures station bar are docked above
  the navigation bar (`bottomDock` in `OneUiViewingInteractionLayout`). Scrolling folds the Planner's card to one line
  (`CompactSearchBar`), a tap on it goes back to the top. Under 600 dp of height it is always folded
- [x] 5n. Sheet corners 34 to 28 dp (`SheetShape`)
- [x] 5o. Removed: `Nanartravel3DRouteMap.kt` (unused) and `PlatformAlertWatcher.simulate()`. Cleartext HTTP is allowed
  for `v0.ovapi.nl` only (`res/xml/network_security_config.xml`). The User-Agent carries the real `versionName`

Left for later, on purpose: Kotlin 2.2.10 is why `maps-compose` is pinned (the stdlib already resolves to 2.3.21),
`exportSchema = false` means the Room migrations have no automatic test, and the platform alert banner can cover the
bottom of the docked search card while an alert is showing. `JourneyPlanner.later` and `earlier` still try up to five
times further away while the first answer is loading, so one tap on Later can start five requests.

## Rules from the user (do not break these)
- **Every file write/edit must be under 90 lines per tool call** (they time out otherwise).
  Split long files into small ones, or write the first chunk and append with further edits.
- All UI copy goes through **`AppStrings`** (Dutch and English, `ui/i18n`). Never hardcode a sentence, also not in
  a content description, toast, notification or mapper. Style is One UI 9 (see `ui/components`, `Nanar.colors`).
- Finish by running `./gradlew.bat assembleDebug testDebugUnitTest` and fixing every failure.

## Build
The shell has no `JAVA_HOME`. Set it per command, do not change it globally:
```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'; ./gradlew.bat assembleDebug testDebugUnitTest --console=plain
```
Baseline before this work: BUILD SUCCESSFUL, all tests green.

Build pitfalls learned the hard way:
- Run builds **in the background and poll** (`runInBackground`, short waits). Tool calls that block for about a
  minute or more time out. Do not use the IDE `gradle_build` tool: it times out while Gradle keeps running.
- **Never run two builds at once**: they race in `app/build` (`stripDebugDebugSymbols` NoSuchFileException).
- `maps-compose` is pinned to **8.3.1**. 8.4.0 and later are built with Kotlin 2.4, which the project's Kotlin
  2.2.10 compiler cannot read (`Unresolved reference 'with'` everywhere is that symptom).

## Environment facts
- `local.properties` holds `NS_API_KEY` and `MAPS_API_KEY`. Both are set. Never print or commit them.
- Emulator `emulator-5554` is attached and usable for testing.
- Baseline APK (Room DB **version 1**) for the migration test:
  `%TEMP%\nanartravel-baseline\app-debug-v1db.apk`. Install it, launch, install the new build, launch:
  the seeded saved routes must survive.

## Critical review (2026-11-05)
Tested on the emulator and read in the code. Timing figures are from the emulator's debug build, so they overstate it.

**Bugs reproduced:** opening Tiel, Station crashes (`Key ... was already used`, 3 of 39 sampled stops had the trigger) | a saved
route to a searched address disappears after a restart and cannot be deleted (5 became 4) | Back leaves the app from every
tab | new users get 4 seeded routes with alerts on, Dutch on an English device, and a notification prompt at once | the nav
bar shifts on Saved, so a tap on Settings hits a gap | departure messages are cut off and cannot be opened | the Next trip
pill shows the status of the current search.

**Bugs from the code, not triggered live:** transfer time forced to at least the walk, so a missed connection never shows,
and NS `changePossible` and `reachable` are ignored | a trip with a cancelled leg shows the other legs as if it works |
reminders use the saved snapshot | the reminder switch in Settings is never read | platform alerts die with the process, poll
every 30 s in the background until then, and the banner never expires | add-route cannot search online, and search has no
loading or empty state | journey cards hide the crowd level when the first leg is a tram or bus.

**Design:** the first journey starts about 85% down the Planner, unreadable at 150% text, and in landscape the search card is
hidden | the pinned countdown and the search compete as two trips | the journey sheet opens on a map and a big Google Maps
button, with the train further down | Saved has four overlapping ideas (bookmark, heart, pin, bell) and a header saying "4 saved
routes" under "Saved routes" under "Saved" | Departures treats +1 min like +27 min, ticks seconds, and offers IC filters on bus
stops | Settings has a third of the screen empty and names each section twice | the theme button is a stray top-right control |
contrast: light "On time" 3.37:1, light tertiary 3.24:1, light amber 3.99:1, dark tertiary 4.0:1 (small text needs 4.5:1) | pin and
delete are 40 dp and time controls 44 dp (48 recommended) | "First mile" is jargon and truncates.

**Keep:** no fake data, the loading and offline states, press feedback, the gliding nav capsule, the wheel picker, the transfer
card, light mode, and the map's route fit.

**Performance:** 252 frames in 20 idle seconds (rolling digits every second) and the Planner recalculates on the main thread
every second. 56% of idle and 68% of scrolling frames janky, cold start 2.7 to 7.7 s. Re-measure on the user's S25 Ultra with a
release build before trusting these.

**Data the NS key can read (all tested, 200):** `v2/arrivals`, `v2/journey?train=`, `v2/price` (with first-class difference),
`v3/disruptions/station/{code}`, trip params `viaStation`, `discount`, `travelClass`, `excludeHighSpeedTrains` (accepted, not
checked that results change), `virtual-train-api/api/v1/trein/{n}` (carriages, facilities, seats, bike spots),
`virtual-train-api/api/vehicle` (318 trains with position, speed, heading), `places-api/v2/ovfiets?station_code=`,
`places-api/v2/places`. Unused trip fields: `shareUrl`, `punctuality`, `bicycleSpotCount`, `shorterStock`, `partCancelled`.

**Transitous, tested:** `routeColor` on 773 of 1,212 departures, `stoptimes?center=&radius=&n=`, `map/stops`, `map/trips`,
`withFares=true` on `plan`. A cancelled trip is flagged by Transitous in 14 of 19 cases where OVapi says cancelled.

**Not verified:** Samsung's Now Bar support for third-party apps (test on the phone), and NS's own terms (behind the portal login).

## The request (5 upgrades)
1. **Motion**: reusable `Modifier.oneUiBouncyClickable` (buttons 0.94f, cards 0.97f,
   `spring(DampingRatioMediumBouncy, StiffnessMedium)`, `collectIsPressedAsState`, haptic ticks) on all
   buttons, `SquircleCard`s, route pills, toggles. `AnimatedContent` (vertical slide + fade) on time
   counters, delay badges, tab switches. `Modifier.animateItem()` on departure and trip lists.
2. **Planner**: time pill opens a bottom sheet with scroll-wheel hour/minute picker, `< Vandaag >` stepper,
   `Nu` / `Annuleren` / `OK`. "Opties" sheet: `Begin: Lopen/Fiets/OV-fiets`, `Eind: Lopen/Fiets`,
   `Toegankelijke reis`, `Haltes dichtbij`, extra transfer `0,2,5,10,15 min`. Results show `€ 12,40`
   estimates and `Eerder` / `Later` pagination.
3. **Reminders**: Room `ScheduledTripEntity` in `SavedRouteDb` (timed journey, heart/bell in
   `JourneyDetailSheet`). "Herinnering voor vertrek" `5/10/15/30 min` plus transfer alerts, via AlarmManager
   and `PlatformNotifier`. "Test vertrek-herinnering" button previews the countdown notification now.
4. **Map**: first/last-mile legs in the timeline (`6 min (400m) lopen -> Route >`). `TransitRouteMap`
   (`GoogleMap`): dotted walking, solid `#3E8BFF` rail, `#FFB300` bus, travel-time bubbles. Pill
   "Navigeer in Google Maps" on walking legs and the map card: `google.navigation:q=lat,lng&mode=w`,
   `setPackage("com.google.android.apps.maps")`, browser fallback.
5. **Verify**: `./gradlew.bat assembleDebug testDebugUnitTest`, fix everything.

Reference screenshots are 9292 (options screen, results, time dialog, journey timeline, full-screen map).

## Design decisions (already made, do not re-litigate)
- **`Journey` stays the domain object.** First/last-mile legs are `JourneyLeg`s with
  `accessRole = FIRST_MILE/LAST_MILE`, set by a pure function (`Journey.withAccessLegs(options)`).
- **A journey to or from a stop has no walk at that end** (user's explicit bug report, this replaces the earlier
  estimated walks around a made-up anchor point). Access legs exist only for the GPS position and addresses
  (`Station.isTransitStop == false`), plus real walks a planner returns to a different stop.
  `withoutWalksInsideStops` removes a walk that stays inside the requested station: Transitous gets coordinates
  for built-in stations and otherwise ends with `WALK Eindhoven Centraal -> END`. Search results go by stop id.
- **Controls at the bottom (2026-11-09).** The user's rule is One UI's: what you touch goes in the bottom third, what you
  read goes above it. This replaces 1c's "search card at the top so the first journey shows". Do not move the search
  card, the station bar, the sheet actions or the map's Back button up again.
- **`JourneyPlanner`** (`data/planning`) wraps `TransitRepository`: decorates, attaches fares, applies
  `Haltes dichtbij` (prefers walks up to 500 m) and does Eerder/Later paging (always `distinctBy { id }`,
  LazyColumn keys crash on duplicates). It no longer shifts the query time.
- **Options that change feasibility go to the repository** (`planJourneys(..., options)`): extra transfer
  time and accessibility (adds transfer buffer). Live NS: `addChangeTime`, `searchForAccessibleTrip`.
- **Walking times.** A planner's own walk is kept, unless the traveller chose another mode, the accessible option
  or another walking speed: then it is worked out from the distance. `Toegankelijke reis` adds 5 min transfer
  buffer and a slower walking pace.
- **No sample data in the app.** `MockTransitRepository` is for tests and previews only; `LiveTransitRepository` uses it just
  as the catalog of built-in stations. No answer means an empty list plus `DataSourceStatus.LOADING` or `OFFLINE`. A source
  answering "no journeys" counts as live. The last answer per search bridges a new minute and a lost connection (up to 60 min,
  departed trips are filtered out), under a notice that the times may be out of date. A failed source is retried after 15 s, or
  right away through `forceRefresh`. Built-in bus stops find their Transitous stop id by name, within 1.5 km of their position.
- **Crowd.** Show nothing rather than guess. NS sends `crowdForecast` on trips (LOW, MEDIUM, HIGH, UNKNOWN), not on departures.
- **NS links.** `api/v2/stations` is downloaded once, on the first search. Matching is by name, else within 300 m. Without it
  a station simply stays on Transitous. NS is only asked for routes where both ends have an NS code.
- **Place search.** Transitous returns only ten results, so `placeBias` 5 is what keeps other countries out, and the `country`
  filter removes the rest. Stops sort before addresses before removing duplicates by name, or the city of Dordrecht would
  hide its station. Cross-border stations such as Dusseldorf are not searchable.
- **NS details on other routes.** NS refuses coordinates for good: `API_KEY_NOT_ALLOWED_TO_PLAN_DOOR_TO_DOOR`, a limit of
  the key. So Transitous plans the route, and NS is asked station to station about each stretch of trains. A train is the same
  by number and planned time (NS may prefix 30). Routes appear first and fill in after, so NS never delays them. The fare is
  real only if NS has a trip with exactly those trains. With a bus or tram it goes in `liveTrainFareCents` and the total
  stays an estimate. A train NS calls off removes the route. Test with `adb -s emulator-5554` when a phone is also attached.
- **Train types.** Sneltrein counts as Intercity and Stoptrein as Sprinter, on both NS and Transitous data. Keep them aligned.
- **NS messages.** NS leaves a few in Dutch whatever language is asked for. New ones stay as sent and can be added to
  `EnglishServiceMessages`: a Dutch warning is better than a hidden one.
- **Disruptions.** NS gives the whole line (`section`) and the affected part (`consequence`). A train is affected when it
  covers part of that stretch, also without stopping there; starting or ending next to it does not count. NS replacement
  buses (mode bus, operator NS) match on the town before the comma in their stop name. Regular buses and trams never match.
  Announcements without sections match whole station names in the title. The planner header shows only what affects a
  journey on screen, and the `Storingen & werkzaamheden` setting also hides the warnings on cards.
- **Language.** `NsApiService` sends `Accept-Language` and `lang`, so NS returns English disruptions and messages.
  Changing language clears the caches and renames the notification channels (`NanartravelApplication`). View
  models and mappers hand over data, and the UI formats it through `ui/i18n/AppStringsFormats.kt`.
- **Fares** are estimates (`FareEstimator`): NS degressive per-km table over haversine distance x 1.15, bus
  base + per-km, OV-fiets rental surcharge. Shown as `€ 12,40*` with a footnote. A real NS `productFare`, when
  the API returns one, wins and drops the asterisk.
- **Map**: in-sheet preview with gestures off and a touch-eating overlay (a MapView inside a scrolling sheet
  fights for drags) plus a full-screen `Dialog` with gestures on and a leg strip, as in 9292.
  `SchematicRouteMap` (Canvas) is the fallback when the key is blank, in previews, or without Play services.
- **Reminders**: `AlarmManager`, exact when allowed, otherwise `setAndAllowWhileIdle`; the panel offers a link
  to the exact-alarm setting. Resync on app start, boot, and exact-alarm permission change. The reminder is
  relative to the door-to-door departure.
- **Scheduled trips** store the whole journey as JSON (`JourneyCodec`), so a saved trip can reopen its full
  timeline without the network. Room goes from v1 to v2 with a real migration (never destructive).
- **Press feedback**: `collectIsPressedAsState` alone misses quick taps inside a LazyColumn, because press and
  release are emitted within one frame. `oneUiBouncy` also holds the squish for 90 ms per `Press` interaction.
- **Search card**: the Vertrek/Aankomst segmented control moved into the time sheet (as in the screenshot),
  the pill shows the mode. The ±15 min buttons stay.

## File map (under `app/src/main/java/nl/nanartravel/app/`)
New:
- `ui/theme/OneUiMotion.kt`: press scales, the bounce spring, `oneUiRollTransition`
- `ui/components/OneUiBouncyClickable.kt`: `Modifier.oneUiBouncy`, `Modifier.oneUiBouncyClickable`
- `ui/components/OneUiRollingText.kt`: digits that roll, for clocks and countdowns
- `ui/components/OneUiWheelPicker.kt`: looping scroll wheel
- `data/model/Geo.kt` (`GeoPoint`), `data/model/JourneyOptions.kt` (`AccessMode`, `JourneyOptions`)
- `data/mock/MockCoordinates.kt`: station positions
- `data/planning/`: `AccessLegs.kt` (`withAccessLegs`), `FareEstimator.kt`, `JourneyPlanner.kt`
- `data/local/JourneyCodec.kt`, `data/repository/ScheduledTripRepository.kt`
- `alerts/`: `ReminderPlanner.kt` (pure), `AlarmReminderScheduler.kt`, `DepartureReminderReceiver.kt`
- `ui/trips/ScheduledTripsViewModel.kt` (also `JourneyTripControls`), `ui/saved/ScheduledTripCard.kt`
- `ui/planner/`: `DateTimePickerSheet.kt`, `JourneyOptionsSheet.kt`, `PlannerControls.kt`, `ReminderPanel.kt`,
  `AccessLegCard.kt`
- `ui/map/`: `RouteMapModel.kt` (pure), `GoogleMapsNavigation.kt`, `TransitRouteMap.kt`, `SchematicRouteMap.kt`,
  `TransitRouteMapCard.kt`, `TransitRouteMapDialog.kt`
- `util/Formatting.kt`

Changed: `data/local/SavedRouteDb.kt` (v2, `MIGRATION_1_2`), `data/model/Models.kt`, both transit repositories,
`data/remote/NsApi*`, `alerts/PlatformNotifier.kt`, `NanartravelApplication.kt`, `MainActivity.kt`,
`ui/NanartravelApp.kt`, `ui/NanartravelPreviews.kt`, `ui/planner/` (`PlannerScreen`, `PlannerViewModel`,
`JourneyDetailSheet`), `ui/saved/SavedScreen.kt`, `ui/departures/DeparturesScreen.kt`,
`ui/components/` (`Controls`, `Squircle`, `Badges`, `FloatingBar`, `OneUiScaffold`, `OneUiSheet`),
`AndroidManifest.xml`, `res/values/strings.xml`, `app/build.gradle.kts`, `gradle/libs.versions.toml`.

## Checklist (update after each step)
- [x] 0a. Baseline build green, baseline APK saved
- [x] 0b. Maps dependencies, manifest placeholder, permissions
- [x] 1a. `OneUiMotion`, `OneUiBouncyClickable`, `OneUiRollingText`
- [x] 1b. Applied to `PressableSurface`, `SquircleCard`, switch, segments, tabs, hero, rows
- [x] 1c. `AnimatedContent` on hero, delay chip, tabs, time rows, time pill; `animateItem()` on lists
- [x] 2a. Models: `GeoPoint`, `Station.location`, `JourneyOptions`, leg/journey fields, coordinates
- [x] 2b. Repos take options (mock + live), `JourneyPlanner`, `withAccessLegs`, `FareEstimator`
- [x] 2c. ViewModel: date+time, options, paging
- [x] 2d. UI: wheel picker + time sheet, options sheet, search card, price, Eerder/Later
- [x] 3a. Room v2 + migration, `JourneyCodec`, `ScheduledTripRepository` (verified `MIGRATION_1_2` matches `NanartravelDatabase_Impl`)
- [x] 3b. `ReminderPlanner`, `AlarmReminderScheduler`, `DepartureReminderReceiver`, `showReminder`, manifest
- [x] 3c. UI: heart/bell, `ReminderPanel`, test button, Saved-tab list, deep link from notification
- [x] 4a. `RouteMapModel`, `GoogleMapsNavigation`
- [x] 4b. `TransitRouteMap`, `SchematicRouteMap`, map card, full-screen dialog
- [x] 4c. Access-leg cards in the timeline, Navigeer pills
- [x] 5a. New unit tests written (`JourneyPlannerTest`, `FareEstimatorTest`, `JourneyCodecTest`,
  `ReminderPlannerTest`, `ScheduledTripRepositoryTest`, `RouteMapModelTest`, `PlannerViewModelTest`)
- [x] 5b. `assembleDebug testDebugUnitTest` green (re-run after any further change)
- [x] 5c. Emulator verified: Room migration from the baseline APK keeps all 4 routes, time sheet, options
  (live NS accepts the new params, real fare shown), reminder panel, test notification with countdown, alarm
  armed in `dumpsys alarm` and `DepartureReminderReceiver` broadcast tested, notification deep link opens
  `JourneyDetailSheet` on `Opgeslagen` tab, Saved-tab trip, real Google map with bubbles and dotted leg
  (in light and dark mode), Google Maps intent, and `Eerder` / `Later` pagination
- [x] 5d. Final review, unused imports cleaned up, this file marked complete
- [x] 6a. v0.9 Beta — Live Dutch Bus, Tram & Metro Integration (`TransitousApiService`, `OvApiService`, `NsApiService` with `User-Agent: Nanartravel/0.9-beta (Android; nl.nanartravel.app)`, regional operators GVB/RET/HTM/Arriva/Qbuzz/EBS/Connexxion, live NL station & stop autocomplete)
- [x] 6b. v0.9 Beta — Precise Location Permission & Door-to-Door GPS Routing (`LocationTracker` with `FusedLocationProviderClient` + `Geocoder`, 1-tap `"Huidige locatie"` chip in `PlannerScreen` & `StationPickerSheet`, exact `originLat`/`originLng` & `destinationLat`/`destinationLng`)
- [x] 6c. v0.9 Beta — Live NS Disruptions, Calamities & Maintenance (`GET api/v3/disruptions?isActive=true`, `CollapsibleDisruptionBanner` in Viewing Area header, `InlineTripDisruptionCard` on affected journeys in `PlannerScreen` & `JourneyDetailSheet`)
- [x] 6d. v0.9 Beta — One UI Pull-to-Refresh (`OneUiPullToRefreshBox` with `#17171A` container, `#3E8BFF` electric-blue arc indicator, and haptic threshold tick on `PlannerScreen`, `DeparturesScreen`, and `SavedScreen`)
- [x] 6e. v0.9 Beta — Beta Polish (removed `"Test spooralert"`, `"Test vertrek-herinnering"`, `"Tik voor stap-voor-stap tijdlijn"`, and `"Offline Mock"` debug pills)
- [x] 6f. v0.9 Beta — Dedicated `SettingsScreen` (`Instellingen`) via the 4th bottom tab (the top-right gear was removed in 7b) with instant `Nederlands` / `English` switch (`AppStrings` / `LocalAppStrings`), theme selector, notification master switches, and default walking speed (`WalkingSpeed`)
- [x] 7a. English everywhere: all hardcoded copy moved to `AppStrings`, plus NS text, notifications and date, price and hour formats
- [x] 7b. Top-right settings button removed, settings only in the bottom bar
- [x] 7c. Plan card: `JourneyFlowRow` (every step, chevrons that wrap with the next step), `JourneySummaryRow` (no orphan arrow)
- [x] 7d. Journey sheet: `LegHeader` shows the service and destination large, as in 9292
- [x] 7e. Bogus walk at a station removed (see design decisions). Trips saved earlier are cleaned when read (`JourneyCodec`)
- [x] 7f. `assembleDebug testDebugUnitTest` green, verified on the emulator in English for current location to Eindhoven Centraal

- [x] 8a. Disruptions only warn when a journey uses the affected stretch (`AffectedSection`), see design decisions
- [x] 8b. No more fake location: without a position the search stays as it was and a toast says why
- [x] 8c. Unknown operators get neutral `Operator.OTHER` and their own name (`JourneyLeg.operatorName`), not NS branding
- [x] 8d. Search results labelled by kind: station, stop, or address (`Station.isAddress`, `stationIcon`)
- [x] 11a. No made-up crowd levels: `crowd` is nullable and only NS trip forecasts fill it. NS departure boards send none
- [x] 11b. Searched train stations link to NS (`NsStationIndex`, `Station.nsCode`), and the pill says `Live` for other sources
- [x] 11c. Cancelled departures: struck-through time, red label, counted in the header. NS operator abbreviations understood
- [x] 12a. Cancelled buses and trams: `cancelled`/`tripCancelled` from Transitous reach the board, verified at Amsterdam,
  Zaanstraat. Routes over a cancelled leg are dropped, and OVapi's `CANCEL` status is read
- [x] 12b. GPS and address routes get NS details per train (`NsTrainDetails.kt`, `NsTrainLookup.kt`), see design decisions
- [x] 10a. Place search limited to the Netherlands and biased to the GPS position or the middle of the country. Addresses
  show their town. Results stay out of the station lists until chosen, and typing waits 250 ms and cancels the previous search
- [x] 10b. Train types: Transitous regional rail split by route name, NS replacement buses (`BST`, `BSN`) count as buses,
  departure badges show the real category
- [x] 10c. The NS messages that stay Dutch in English are translated by `serviceMessage`
- [x] 9a. Sample data never reaches the traveller: loading, offline and stale states in Planner, Departures and Saved
  (`DataStateCards.kt`), verified on the emulator in airplane mode, also the recovery with `Try again`

Known, not changed yet:
- Transitous misses some cancellations: of 19 trips OVapi called off, it flagged 14. OVapi cannot fill the gap: the
  fallback in `regionalDepartures` sends it Transitous ids and gets 404, so it never answers (found 2026-11-05). Only stops
  with an id like `nl-OpenOV_NL:S:50000370` contain the OVapi code, most do not. Its parser also invents platform "A".
- A train NS does not mention stays as Transitous gave it (8 of 73 legs in the measurement, mostly short hops NS plans
  differently). Whether NS `trips` ever flags a cancelled train is unconfirmed: 123 trips showed none.
- NS numbers some trains with a 30 in front, so the app can show `IC 303553`. This is what NS sends, also on station routes.
- Trips saved before this change can still show "Quiet", until they are pruned 24 hours after arrival.

Fixes that came out of emulator testing:
- NS returns trips from *before* the requested time. `JourneyPlanner.plan` and `nextJourney` now drop them (it
  showed journeys that had already left, and the hero read "Over 00:00"). Baseline had the "Over 00:00" bug too.
- Full-screen map: `contentPadding` keeps the route clear of the back button and strip; dialog window sets its own
  status bar icon colour. Reminder selector is a one-row segmented control.

Testing tips: `uiautomator dump` fails on this app because the UI ticks every second, so use screenshots and
coordinates (device pixels are screenshot pixels x 1.2). Screens need a moment: take the screenshot after a wait.
The IDE's AI policy blocks reading `app/build/test-results`; test failures are in the Gradle console output.

