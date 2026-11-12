# Phase 7: motion and liquid glass (proposal, 2026-11-11)

**Status: approved 2026-11-11. 7A to 7F done (see HANDOFF); 7G part 1 measured on the phone and fixed in 0.10.4, the re-check on the phone is left.** The user's brief: Nanartravel as the
anti-9292, "vibrant, tactile, organic and alive": interruptible spring physics, liquid glass with depth, spatial
continuity, living data, synchronized haptics. Audit first, then the architecture, then a roadmap.

## 1. Audit (what is there today)

UI code: about 13,000 lines in `ui/` (planner 4,200, components 3,600, map 1,000, departures 860, saved 850).
No navigation graph: four tabs in `NanartravelApp` behind one `AnimatedContent`. Compose BOM 2026.09.00 (animation
1.12.1, material3 1.4.0), `minSdk` 26, target 37. The user's phone runs Android 17.

| Pillar | What exists | Gap |
|---|---|---|
| Springs | `OneUiMotion.bounce()` (medium bouncy), springs in the nav capsule (0.78 / 420), list entrance (0.85 / 440), roll text, platform flip. 17 `spring()` calls. | 23 `tween()` calls in 13 files. Structural ones: the tab cross-fade (180 ms), header glow colour (650 ms), press overlay. No shared token names, every file picks its own numbers. |
| Interruptible | Springs retarget when their target changes. | Nothing is velocity-aware. Sheets are Material `ModalBottomSheet`s (its own drag physics, a separate window). No predictive back on sheets. |
| Press and squish | `oneUiBouncy`: scale to 0.94 / 0.97 + haptic tick, a 90 ms hold so quick taps in lists show. | No tilt toward the finger, no release overshoot tuned per size, the 90 ms hold is a workaround. |
| Glass | `Backdrop.kt`: a recorded `GraphicsLayer` (API 32+, 0.5x downsampled) sampled by `frostedGlass` / `glassSurface`, progressive blur via a mask, opaque `fallbackTint`, off with "Minder effecten" or battery saver (`PowerState.kt`). On: nav bar, Planner dock and folded pill, Departures station bar, title edge. Sheets blur the whole screen behind them (`HostViewBlur`). | No AGSL anywhere. No specular border (only a faint top light on cards, colour `glassStroke`). Cards are flat translucent fills. Sheets cannot sample a backdrop: they are another window. |
| Spatial continuity | `oneUiSheetMorphEntrance` (a scale-in, not a real morph), the search card folds into a pill (`MorphingPlannerBottomBar`), `animateItem()` in lists. | No `SharedTransitionLayout`. A card cannot morph into its sheet: shared elements cannot cross into a `ModalBottomSheet`'s window. Six sheets use `OneUiBottomSheet`. |
| Living data | `LivePulse.kt` (power-gated), the live train dot on the map, rolling digits, the platform flip. | Each pulse runs its own infinite animation. |
| Stagger | `oneUiListEntrance`: first 6 items, 24 ms apart, slide + scale + fade. | No blur-to-sharp, plays on every first composition rather than per data load. |
| Haptics | Press ticks, platform flip, wheel picker, pull-to-refresh threshold. 5 files, raw `HapticFeedbackType`s. | No semantic vocabulary (snap, commit, threshold, reject). Sheet snaps and toggles are silent. |
| Map | Google Maps in the journey sheet (gestures off) and a full-screen `Dialog`. | There is no screen where a sheet rides over a map, so "sheet progress drives map padding" has nowhere to live yet. Google's map draws outside Compose and cannot be blurred (CLAUDE.md). |

## 2. Constraints this design keeps (from CLAUDE.md, HANDOFF and the user)

- **Battery, as the user decided (2026-11-11): ambient motion is allowed.** The screen may stay alive while nobody
  touches it: glows drift, glass light wanders, live elements breathe. The user accepts the extra drain for that. What
  stays: all of it runs from one shared clock (one animation, however many things move), and it stops completely
  when the app is not on screen, with the screen off, with battery saver, and with "Minder effecten" (the user's own
  switch for a calm, cheap app). Ambient motion is slow, so it asks for a low frame rate where Android allows it
  (Android 15+), leaving 120 Hz for touch and scrolling. GPS and network stay as 6M left them: this is drawing only.
- Small text keeps 4.5:1 contrast on glass in both themes (why 6C dropped stronger glows).
- Controls stay in the bottom third. Every glass surface keeps an opaque `fallbackTint` (below Android 12L, previews,
  low power). Glass is drawn outside and after the layer it samples. The Google map is never blurred.
- AGSL (`RuntimeShader`) needs Android 13. Below that the same surface draws without the shader, never broken.
- `AppStrings` for all copy, files under 90 lines per edit, no new dependencies needed for any of this.

## 3. Architecture: `ui/motion` and `ui/glass`

### `ui/motion`
| File | What it holds |
|---|---|
| `MotionTokens.kt` | Named springs, the only place numbers live. `SnappyMicro` (touch-down, damping 0.7, stiffness 1500), `Bouncy` (release, 0.45 / 520), `FluidMorph` (size and shape changes, 0.82 / 380), `Settle` (sheets and anything flung, 0.9 / 300, takes the fling velocity), `Calm` (colour and alpha, 1.0 / 220). Alpha-only fades may stay short; no `tween()` moves or resizes anything. |
| `TactileScale.kt` | `Modifier.tactileScale(size = Small/Card, tilt = true)`: `pointerInput` press tracking (no 90 ms hold), `SnappyMicro` down, `Bouncy` up, a tilt of at most 3 degrees toward the touch point on cards, a press haptic. `oneUiBouncyClickable` becomes a thin wrapper, so the 40-odd call sites move over without edits. |
| `Haptics.kt` | `NanarHaptics`: semantic events (`press`, `snap`, `commit`, `toggleOn/Off`, `threshold`, `reject`) mapped to Compose `HapticFeedbackType`s. Follows the phone's own haptics setting. |
| `SheetPhysics.kt` | `LiquidSheetState` on `AnchoredDraggableState`: anchors, fling velocity, `Settle` spring, predictive back (`PredictiveBackHandler`: the sheet follows the back gesture and can be pulled back). Exposes `progress` (0 to 1) as one `State<Float>` that dim, blur, parallax and map padding read in the draw phase only, so a drag never recomposes the screen. |
| `Spatial.kt` | The root `SharedTransitionLayout` with `LocalSharedScope`, and `Modifier.sharedJourney(id, part)` keys (container, times, line badges, ribbon). The tab transition becomes a spring slide + scale by tab direction. |
| `Pour.kt` | `Modifier.pourIn(index, generation)`: spring stagger (slide, scale, fade, and from Android 12 a blur that sharpens), first 8 items, once per new answer (a `generation` key), not when scrolling back. No blur in low power. |
| `AmbientClock.kt` | One shared clock at the root (`LocalAmbientClock`), read only in the draw phase so it never recomposes a screen. It drives two kinds of motion: **ambient** (the canvas glows drifting, the glass light wandering, a slow sheen on glass edges) and **live** (`Modifier.breathing()`, `LivePulse`, live markers). Ten moving things cost one animation. Stops when the app leaves the screen, with the screen off, battery saver or "Minder effecten"; then everything rests in a still, finished pose. |

### `ui/glass`
| File | What it holds |
|---|---|
| `Backdrop.kt` | Moved from `ui/components` unchanged: recording, `frostedGlass`, `glassSurface`, `LocalScreenBackdrop`. |
| `LiquidGlass.kt` | `Modifier.liquidGlass(shape, depth, backdrop, fallbackTint)`. Depths: `Chrome` (nav bar), `Dock` (text on it, heavier tint), `Sheet`, `Card`. `Card` does no live blur (too many offscreen layers in a list): translucent fill plus the specular border, which reads as glass at a fraction of the cost. |
| `SpecularBorder.kt` | A 1 dp gradient stroke, bright at the top left, gone toward the bottom right. The light angle comes from `LocalGlassLight`: it wanders slowly on the ambient clock and leans toward scroll and touch. A gradient's end points, no shader, no extra layer. |
| `GlassShaders.kt` | AGSL, Android 13+, only on `Chrome`, `Dock` and `Sheet`: a rim lens (the backdrop slightly bent at the edge, as Liquid Glass does), a faint chromatic split on the rim, chained after the blur with `RenderEffect.createChainEffect`. Off in low power. |
| `AmbientGlow.kt` | The canvas glows take colour from what is on screen (the first journey's line colour, a delay's amber), change it with `Calm`, and drift slowly on the ambient clock. Capped so text keeps 4.5:1. |

## 4. Roadmap (each step ships on its own, with a version bump and an emulator check)

1. **7A Foundation, no visible redesign:** motion tokens, `tactileScale` behind `oneUiBouncyClickable`, haptics,
   the ambient clock (with its stop conditions), the structural tweens to springs. Check that with "Minder effecten"
   on, or the app in the background, no frames are drawn at all.
2. **7B Glass foundation:** move `Backdrop`, add `liquidGlass` and the specular border to the nav bar, dock, station bar
   and cards, AGSL rim on nav bar and dock.
3. **7C In-window liquid sheet:** `LiquidSheet` replaces `ModalBottomSheet`, journey sheet first. It can then sample the
   screen's backdrop (real glass instead of blurring the whole window), follow the finger's velocity and the back
   gesture, and drive dim and blur from its drag. The time, options and station sheets follow, and the search dock
   morphs into them.
4. **7D Route card to timeline:** shared bounds on the card, shared elements on the times, line badges and ribbon.
5. **7E Living containers and stagger:** `pourIn` on journeys and departures; delay chips, platform changes and the
   alert banner resize with `FluidMorph` and a short ripple instead of jumping.
6. **7F Map harmony:** the full-screen map becomes an in-window screen with a draggable leg sheet; its drag sets the
   camera padding. Live markers breathe on the shared clock.
7. **7G Measure on the phone:** `dumpsys gfxinfo` jank on Planner scroll and sheet drag, and battery over 10 minutes on
   the Planner with ambient motion on and with "Minder effecten" on, so the cost of the living screen is a number the
   user can weigh. Tune what costs too much.

## 5. Decisions for the user
- **In-window sheets (7C).** Needed for card-to-sheet morphs, real glass on sheets and velocity drag. Back, the
  keyboard and accessibility then become the app's job instead of Material's. Recommended.
- **AGSL only on Android 13+.** Older phones get the same glass without the rim lens.
- **What may move while idle: decided 2026-11-11, ambient motion is allowed** (see section 2), within the stop
  conditions there. "Minder effecten" is the way back to a still, cheap app.
