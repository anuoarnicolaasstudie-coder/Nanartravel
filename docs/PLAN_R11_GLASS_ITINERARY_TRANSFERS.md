# Plan R11 to R16: safer transfers, smooth glass, compact itinerary

Written 2026-11-14 from the user's phone recording and screenshots (release 1.0.0-alpha08, versionCode 25,
Galaxy S25 Ultra, dark mode). Branch `redesign`. **Nothing in this plan is implemented yet.**

Read `CLAUDE.md` and `HANDOFF.md` first. The rules there apply to every step, in particular:

- Every file write or edit stays under 90 lines per tool call.
- All UI copy goes through `AppStrings` (Dutch and English). `AppStrings` is full: new copy goes in a nested
  group such as `LiquidStrings`.
- No made-up data reaches the traveller. Emulator only with `adb -s emulator-5554`.
- One `LiquidState` per tab, never nest `liquefiable`, at most 3 live `liquid` nodes sampling per screen.
- Before calling a phase done: `./gradlew.bat assembleDebug testDebugUnitTest --console=plain` (set `JAVA_HOME`
  per command, run in the background, never two builds at once).
- After each phase: tick it in `HANDOFF.md`, raise `versionCode` and `versionName`, build the signed release,
  commit.

Do the phases in order. Each one is independent enough to ship on its own. Add this checklist to `HANDOFF.md`
under "NOW" when you start:

- [ ] R11. Transfer margin for Transitous searches
- [ ] R12. Nav bar bubble: drawn in the bar's shader, real velocity stretch, clamped
- [ ] R13. Bar continuity on tab switch, Chrome legibility, tab fade-through
- [ ] R14. Dock morph on one progress value
- [ ] R15. Compact itinerary timeline in the journey sheet
- [ ] R16. Verify on emulator and phone, update docs, release

---

## R11. Transfer margin for Transitous searches

### What the user saw
For a door-to-door trip from Sittard to Utrecht on Saturday 2026-11-14 at 06:20, the app offered a rail
replacement bus to Roermond with a 3 minute transfer to IC 2922 (2 minute walk, flagged "Tight transfer"), then
a 3 minute transfer at Utrecht Centraal with a 3 minute walk. 9292 offered the bus to Weert with a 7 minute
transfer onto the same IC 2922, arriving in Utrecht at the same time (08:21).

### Cause (reproduced live against `api.transitous.org/api/v1/plan`)
- A search from a GPS position or address goes to Transitous only: NS refuses those ends
  (`LiveTransitRepository.kt:291`, `:546`).
- The request sends no transfer margin. `minTransferTime` is only sent when the traveller picked "extra transfer
  time", and it defaults to 0 (`LiveTransitRepository.kt:550-557`, `TransitousApiService.kt:18-25`).
- With the defaults, MOTIS treats the walk time itself as enough: bus arrives Roermond 06:57, walk 2 min, train
  07:00 is accepted. The Weert bus leaves Sittard at the same minute (06:25) and catches the same train, so both
  trips tie on departure, arrival and transfers, and MOTIS returns the Roermond one.
- Same request with `additionalTransferTime=2` returns exactly the 9292 trip: bus 06:25 to Weert 07:07, walk
  4 min, IC 2922 at 07:14, Utrecht 08:21. Verified for all five results in the window.
- Second bug: the option is documented as "margin a transfer must leave on top of the walk"
  (`JourneyOptions.kt:53`) but is sent as `minTransferTime`, which is a floor on the whole transfer, not a margin.
  Choosing "+2 min" would still allow the 3 minute Roermond transfer.

MOTIS parameters (from its `openapi.yaml`): `minTransferTime` (floor per transfer, default 0),
`additionalTransferTime` (minutes reserved on top of each transfer's walk, default 0), `transferTimeFactor`
(multiplies the walk, default 1.0).

### Steps
1. `TransitousApiService.plan`: add `@Query("additionalTransferTime") additionalTransferTime: Int? = null`.
   Keep `minTransferTime` in the signature but stop passing it.
2. `LiveTransitRepository.fetchTripsRemote`: send
   `additionalTransferTime = TRANSITOUS_TRANSFER_MARGIN_MINUTES + key.transferBufferMinutes` with the new
   constant set to 2. Remove the `minTransferTime` argument. `TripKey` already holds the buffer, so the cache
   key needs no change. The number of requests does not change (Transitous usage stays light).
3. NS searches keep `addChangeTime` as they are: NS applies its own transfer rules.
4. Test in `LiveTransitRepositoryTest` (or next to it) with a fake `TransitousApiService`: the default options
   send 2, "+5 min" sends 7, an accessible journey sends 7, and `minTransferTime` is never sent.
5. Leave the "Tight transfer" label logic (`TransferInfo.slackMinutes`, `JourneyLegParts.kt:262-274`) as is: with
   the margin, a planned transfer is never tight, so the label now only appears when live delays eat the margin.

### Done when
- The unit test passes.
- On the emulator, a GPS search with the same shape (address to address with a bus to train transfer) shows no
  planned transfer whose window equals its walk.

### Not verified, check while you are here
- The Utrecht end of the user's trip (platform 5 to bus stop C10 in 3 minutes) was not re-run, to avoid sending
  the user's address to an outside service. The same margin should push it to the next bus; confirm on device.
- `NsApiService.getTripsWithOptions` (`NsApiService.kt:41-51`) has a default body that calls `getTrips` without
  `viaStation`, `travelClass` and `discount`, and `getArrivals` has a default body returning an empty response.
  If Retrofit runs these as JVM default methods (likely with Kotlin 2.2's `-jvm-default=enable`), those options
  never reach NS and the arrivals board stays empty. Check with an OkHttp logging run or a MockWebServer test
  before changing anything.

---

## R12. Nav bar bubble

### What the recording shows (30 fps frames around each tab switch)
| Seen | Cause |
|---|---|
| Sharp page text ("5 min >", "Rotterdam C") and solid yellow or red inside the bubble | The bubble is its own `liquid` node sampling the raw page with `LiquidMaterial.Lens`: 1 dp frost, 0.18 refraction, 1.40 saturation (`LiquidNavBar.kt:365-383`). It is a magnifier into the page, not glass on the bar. |
| Bubble gets wide before it moves, then snaps narrow | `scrubVelocity = distance * 6f` is set once before `animateTo` and zeroed after it (`LiquidNavBar.kt:205-213`). |
| Capsule ends turn oval, content inside distorts | The stretch is `graphicsLayer { scaleX; scaleY }` on the sampling node (`LiquidNavBar.kt:372-375`), which scales the outline and the sampled backdrop. |
| Bubble overshoots into the next tab and outside the bar | `NanarSprings.bouncy()` (damping 0.45) and no clamp on the position. |
| Icon and label switch at once while the bubble lags | `selected = tab == currentTab` flips instantly (`LiquidNavBar.kt:390`). |
| Whole bar recomposes per pointer event | `lensStretchForVelocity(scrubVelocity)` and `lensAnim.isRunning` are read in composition (`LiquidNavBar.kt:279-280`). |

### Steps
1. **Bubble inside the bar's shader.** In `LiquidShader.kt` add uniforms `lensRect` (float4, in layer pixels) and
   `lensAmt` (0 = no bubble). After the existing colour is computed, evaluate a second capsule SDF for `lensRect`.
   Inside it: sample `content` a little magnified around the bubble centre (start at 6%), lift the result toward
   white (start at 12% in dark, 55% in light), and add a rim highlight using the existing `lightDir`. Anti-alias
   the edge with `smoothstep` over about 1.5 px. Because `content` here is the bar's already blurred backdrop, no
   sharp text can appear.
2. **Scope and node.** `LiquidScope` gets `var lens: LiquidLensSpec?` (a small class holding a
   `() -> Rect` in node-local pixels plus tint strength). `LiquidNode.applyEffect` maps the rect into layer space
   like `rect`, passes it on, and adds the five floats to `effectKey`. `reset()` clears it.
3. **Fallback path.** With low power, previews or `state == null` there is no shader: draw the bubble as a plain
   capsule (`drawRoundRect`, radius half the height) in the fallback colour that the old Lens used.
4. **Remove the Lens node** from `LiquidNavBar` (the `Box` at `:365-383`). The bar is now one sampling node.
   `LiquidMaterial.Lens` stays for switch and segment thumbs.
5. **Geometry as a pure function** in `LiquidNavBar.kt`:
   `lensRectFor(position, velocityTabsPerSec, segWidthPx, heightPx, tabCount): Rect`. Width grows with
   `abs(velocity)` (cap +35%), and the growth goes to the leading side so the trailing edge lags. Clamp the result
   to `0..tabCount * segWidth`. Replace `lensStretchForVelocity`. Unit test next to `NavScrubTest`: never leaves
   the bar, width equals `segWidth` at rest, symmetric for both directions and for RTL.
6. **Real velocity, read in draw.** Use `lensAnim.velocity` (and the pointer velocity while scrubbing, kept in a
   plain field, not snapshot state read in composition). The `lens` lambda reads them, so only the draw phase
   reruns per frame. Delete the `scrubVelocity` composition reads.
7. **Spring.** Add `NanarSprings.glide()` (start at damping 0.78, stiffness 420) and use it for the bubble. Leave
   `bouncy()` alone for other users.
8. **Emphasis follows the bubble.** `LiquidNavTabItem` takes `emphasis: () -> Float`
   (`1 - abs(lensAnim.value - index)`, clamped 0..1) and applies colour and icon scale from it in a
   `graphicsLayer` / draw-phase read. `selected` stays for semantics only. Cross-fade the outlined and filled
   icon by the same value.
9. **Scrub commits on release.** While dragging, move only the bubble and tick the haptic at each boundary. Call
   `onSelectTab` once when the finger lifts. Today every boundary swaps the whole screen mid-drag.

### Done when
- Frame-stepping an emulator recording of ten tab switches shows: no text inside the bubble, the bubble never
  crosses the bar's edge, one small overshoot at most, no width jump at the start or end.
- `Reduce effects` on: plain capsule bubble, still moves, no shader.
- New and existing unit tests pass.

---

## R13. Bar continuity, legibility, tab transition

### What the recording shows
- On a tab switch the bar's colours jump in one frame (yellow to dark), with one near-black frame at 51.10 s.
  `activeTabLiquid = tabLiquidStates[currentTab]` swaps the backdrop instantly while the page cross-fades
  (`AppShell.kt:204`, used at `:252`, `:256`, `:264`).
- On the Planner the whole bar is a saturated yellow smear from the NS pills under it. Chrome is thin: tint
  alpha 0.42 dark / 0.52 light (`NanarTheme.kt:107`, `:148`), frost 10 dp, saturation 1.30 (`LiquidScope.kt:21`).
  Grey labels on that yellow fall below 4.5:1.
- For about 0.4 s both pages, both docks included, are drawn on top of each other half transparent
  (`TabTransitions.kt:26-29`, both fades on `NanarSprings.calm()`).

### Steps
1. **Blend two backdrops during a switch.** In `AppShell` keep `previousTab` and a `tabBlend` `Animatable`
   (snap to 0 on a tab change, animate to 1 with the same spec as the page fade-in, then set
   `previousTab = currentTab`). Pass both states and the blend to `LiquidNavBar`, `LiquidBanner` and
   `LiquidSnackbar`.
2. `LiquidScope` gets `blendState: LiquidState?` and `blend: Float`. In `LiquidNode.prepareBackdropLayer`, inside
   the one `layer.record`, draw the primary source, then the second source through a `saveLayer` with
   `alpha = blend` (each source has its own `sourceCoordinates`, so compute its own origin). One blur pass, as
   now. A source whose coordinates are detached or whose layer is null is skipped.
3. **Chrome legibility.** These are starting values, tune them in `LiquidLab`:
   - `LiquidMaterial.Chrome`: frost 10 to 18 dp (above 16 dp the backdrop is recorded at quarter size, so this is
     also cheaper), saturation 1.30 to 1.10.
   - `chromeTint` alpha: dark 0.42 to 0.62, light 0.52 to 0.72.
   - Shader: a `lumaRange` uniform (float2). After saturation, clamp the backdrop's luma into the range (dark
     theme: at most about 0.30, light theme: at least about 0.65) by scaling the colour. Other materials pass
     0..1 and are unchanged.
4. Mirror the clamp and tint as a pure Kotlin function and add `ChromeContrastTest` in the style of
   `PaletteContrastTest`: `textSecondary` over the composited bar keeps at least 4.5:1 for backdrops of NS yellow
   `#FFC917`, red `#E0241B`, white and black, in both themes.
5. **Tab transition as a fade-through.** In `oneUiTabFadeThrough`: the outgoing page fades out fast (a spring
   around stiffness 1400, about 100 ms), the incoming page fades in on `calm()`. Keep the 6% glide and the 0.985
   scale. `LivingCanvas` sits behind both, so the screen never dips to black.
6. Update the materials table in `HANDOFF.md` ("Materials table") and in `CLAUDE.md` if numbers are listed there.

### Done when
- Frame-stepping a tab switch shows the bar's backdrop changing over several frames with no single-frame jump
  and no dark frame.
- `ChromeContrastTest` passes.
- Labels stay readable with the Planner's yellow pills scrolled under the bar (screenshot in both themes).

---

## R14. Dock morph

### What the recording shows
- Mid-fold the Planner dock is a blob with a huge corner radius. `dockShape` flips from `Squircle` to `Capsule`
  the moment `collapsed` changes, while `animateContentSize` is still at full height, and the width flips
  between `fillMaxWidth` and `wrapContentWidth` the same way (`LiquidDock.kt:61-75`).
- The pill's text and the card's text are drawn on top of each other: the two contents cross-fade together
  (`LiquidDock.kt:108-118`).

### Steps
1. One `progress` value (`animateFloatAsState`, `NanarSprings.fluidMorph()`, 0 = card, 1 = pill) drives
   everything.
2. Replace `animateContentSize` and the width switch with a `layout` modifier that measures both contents
   (the hidden one too) and lerps width and height by `progress`. Compose both contents in a `Box`; no
   `AnimatedContent`.
3. Shape: always a rounded rectangle with radius `lerp(NanarRadii.Sheet, height / 2, progress)`, clamped to half
   the current height. Build it in the `liquid` block from the draw-phase size so it follows every frame without
   recomposition. `clip` uses the same shape.
4. Content alpha in sequence: card `1 - progress / 0.4`, pill `(progress - 0.5) / 0.5`, both clamped. The
   hidden content gets `clearAndSetSemantics {}` and takes no touches.
5. Keep `onBoundsChanged`, the press state and the 48 dp minimum height. Check `DeparturesScreen.kt:346`, the
   second user of `LiquidDock`.
6. Preview in `KitGallery.kt` at progress 0, 0.5 and 1.

### Done when
- Frame-stepping a fold shows a rounded rectangle that shrinks smoothly, with never more than one content
  legible.
- Sheets that grow out of the dock (`DockBounds`) still start from the right rectangle.

---

## R15. Compact itinerary timeline

### Goal
The user likes how 9292 shows a whole trip on one screen. Keep Nanartravel's look (Obsidian / Porcelain, line
colours, liquid footer, large corners) and its features, but lay the journey sheet out as one continuous
timeline. The sample trip (2 walks, 3 rides, 2 transfers) takes about 2,090 dp today, 2.5 screens. Target: about
800 dp.

Why it is tall today (`JourneyDetailSheet.kt:139-264`): a 2-line `headlineSmall` title, a separate summary card,
a Share / Calendar button row, then one `LiquidCard` (18 dp padding, 12 dp gaps) per step, with 22 sp leg
titles, a 48 dp disc, a full-width "Navigate in Google Maps" button on every walk and transfer, a progress bar
per transfer, and platforms repeated in a pill and in the transfer card.

### Layout
```
Stationsstraat, Sittard → Van Vollenhovenlaan 655          [x]
06:20 → 08:35  [On time]
2 h 15 min · 2 transfers · €34.80*
┌──────────────────────────────────────────────────────────┐
│ 06:20  ○  Stationsstraat, Sittard                        │
│   🚶   ┆  5 min walk · 297 m                         [➤] │
│ 06:25  ●  Sittard                                        │
│  (🚌)  ┃  NS Express bus                          👤··   │
│        ┃  To Roermond · 32 min                           │
│ 06:57  ●  Roermond                                       │
│   🚶   ┆  2 min walk · 3 min to transfer  [Tight]    [➤] │
│ 07:00  ●  Roermond                          [Platform 2] │
│  (🚆)  ┃  NS Intercity 2922                       👤··   │
│        ┃  To Enkhuizen · 1 h 21 min · 3 stops ⌄          │
│ 08:21  ●  Utrecht Centraal                  [Platform 5] │
│  ...                                                     │
└──────────────────────────────────────────────────────────┘
[ Share trip ]  [ Add to calendar ]
[ map card ]
```
Columns: time 44 dp (tabular digits, right aligned) | rail 20 dp | content (weight 1) | trailing.

| Row | Height | Content |
|---|---|---|
| Stop | 40 dp, 52 dp when delayed | Time (planned struck through above the actual in `delayRed` when delayed), node on the rail, name `titleSmall` one line with ellipsis, `PlatformBadge` trailing (keeps its change animation). |
| Ride | 56 dp folded | 28 dp mode disc in the time column in the line's colour, solid 4 dp rail in the line's colour. Line 1: leg title `titleSmall`. Line 2 `bodySmall` secondary: direction · duration · "3 stops ⌄". `CrowdIndicator` without label trailing. Tap anywhere to unfold. |
| Ride, unfolded | grows | Under the two lines: intermediate stops, `TrainStrip` with its summary, crowd label, "shorter train" warning. Everything `TransitLegCard` shows today. |
| Walk / transfer | 48 dp | Walk icon in the time column, dotted rail. Text: "5 min walk · 297 m" or `transferWalkSummary`. Status chip only when not relaxed: amber "Smooth", red "Tight" or "Missed". Trailing 48 dp icon button opens Google Maps navigation when there is a target. Tapping the row opens the route on the map (first and last mile only, as today). |
| Missed transfer | adds a row | The existing "Replan from X" button, full width, under the walk row. |

Rules:
- The live position dot (`legProgressAt`) moves along the ride row's rail segment.
- Each row draws its own rail half above and half below in `drawBehind`, so the line is continuous without
  measuring neighbours.
- A transfer inside one station (`leg.to.id == nextLeg.from.id`) is one merged row instead of stop, walk, stop:
  both times stacked in the time column, the station name, "3 min transfer", status chip, and both platforms as
  "5 → 7" in the trailing badge. Saves about 90 dp per transfer.
- Drop the "Platform 2 → Platform 5" pill and the transfer card's platform pill and progress bar: the stop rows
  already carry that, and the chip carries the urgency.
- Touch targets stay 48 dp; text pairs stay at least 4.5:1 in both themes.
- OV-fiets stock stays on the first or last mile row text, as today.

### Steps
1. **Pure model**, new `ui/journey/JourneyTimeline.kt`: `sealed interface TimelineRow` (`Stop`, `Ride`, `Walk`,
   `StationTransfer`) and `fun timelineRowsOf(journey: Journey): List<TimelineRow>`. Each row carries what it
   needs to draw, including the rail style above and below (line colour, dotted, or none). Move the transfer
   maths out of `JourneyDetailSheet.kt:227-245` into it. No Compose, no strings.
2. `JourneyTimelineTest`: door to door with first and last mile, station to station without walks, a transfer
   inside one station (merged row), a transfer between two stops (stop, walk, stop), a delayed stop, a changed
   platform, a missed connection, a single direct ride.
3. **Rows**, new `ui/journey/TimelineRows.kt` (stop, walk, merged transfer) and `TimelineRideRow.kt` (ride and
   its unfolded details), plus `TimelineRail.kt` for the `drawBehind` rail and node. Reuse `PlatformBadge`,
   `CrowdIndicator`, `DelayChip`, `TrainStrip`, `JourneyIconDisc`, `openGoogleMapsNavigation`.
4. **Header**, new `ui/journey/JourneySheetHeader.kt`: route on one line (`labelLarge`, secondary, ellipsis),
   then `JourneyRollingText` times with `DelayChip`, then duration · transfers · fare. Close button stays top
   right. The summary `LiquidCard` goes.
5. **Sheet**: in `JourneyDetailSheet` replace the per-step cards with one `LiquidCard`
   (`contentPadding` 12 dp horizontal, 8 dp vertical) holding the rows. Disruption cards stay above it. Share
   and Add to calendar become one row of two compact buttons under the timeline card, then the map card.
6. Copy: reuse existing strings where they fit (`transferWalkSummary`, `intermediateStopsLabel`, `tightTransfer`,
   `smoothTransfer`, `missedConnection`, `navigateInGoogleMaps` as the icon's content description). Anything new
   goes in `LiquidStrings`, in Dutch and English.
7. Previews in `JourneyPreviews.kt`, light and dark: the sample trip shape, a delayed trip with a changed
   platform, a missed connection, a direct train with the ride unfolded.
8. When the previews and the emulator match: delete `TransitLegCard`, `TransferWalkCard`, `JourneyAccessLegCard`,
   `JourneyLegHeader`, `JourneyProgressBar` and `NavigateInMapsButton` if nothing else uses them (grep first:
   `JourneyMapPage` and the Saved tab may).

### Done when
- The sample trip shape is at most about 820 dp from header to last stop in the preview.
- Every fact the old sheet showed is still reachable: times, delays, platforms and changes, crowd, train
  make-up, facilities, intermediate stops, walk time and distance, OV-fiets stock, transfer status, replan,
  navigate, route on map, share, calendar, live position.
- TalkBack reads each row as one sentence; every tappable thing is at least 48 dp.
- `JourneyTimelineTest` passes.

---

## R16. Verify and release
1. Add a "Nav bar bench" page to the debug `LiquidLab`: the real `LiquidNavBar` over backdrops that scroll NS
   yellow, red, white text and black, in both themes, with a button that cycles tabs every 600 ms.
2. Emulator: `adb -s emulator-5554 shell screenrecord`, pull the file, step through it frame by frame around
   each tab switch and dock fold. Compare against the "What the recording shows" lists above.
3. `gfxinfo` on the emulator for tab switches and a journey sheet scroll, against the R10 numbers in
   `HANDOFF.md`. The phone only with the user's OK.
4. Ask the user to check on the phone: bubble feel, bar legibility over the Planner list in sunlight, the
   compact sheet with a real trip, one GPS search with a transfer.
5. `HANDOFF.md`: tick R11 to R16, update the materials table and the rules that changed. `CLAUDE.md`: the nav
   bar is one `liquid` node with a shader bubble; the journey sheet is a timeline.

---

## Defaults chosen in this plan (change them if the user says otherwise)
- Transfer margin: 2 minutes on top of the walk for every Transitous search. The traveller's "extra transfer
  time" adds to it.
- Share and Add to calendar sit under the timeline, not in the footer: five icons do not fit beside Start trip
  on a 360 dp wide phone.
- Transfers inside one station are merged into one row (9292 keeps arrival and departure apart).
- The `Chrome` numbers that `HANDOFF.md` lists as settled are retuned: the user reported the bar as broken.

## Out of scope
- Planner result cards on the Planner tab (the user's request was about the trip detail).
- Glass over the Google map (still solid, see `CLAUDE.md`).
- Any new dependency. The shader work stays in `ui/liquid/LiquidShader.kt`.
