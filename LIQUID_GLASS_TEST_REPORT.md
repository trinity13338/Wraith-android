# Wraith Android 0.14.0-test4 — Liquid Glass

Branch: `liquid-glass`
Base: `bf5c541` (0.13.14, Matrix refresh-rate fix)
Version: `0.14.0-test4`, versionCode 98
Application id: `app.wraith.client`
Signing certificate: `50AB8F0E526C8910663F9545AA09AE67312A7518EEC75563254E1334289664BB` (same as 0.13.14)

Test APK: `Wraith-0.14.0-test4.apk`
SHA-256: `8da556ba53afe03f42b67d968943e22388aec8b6263869ced92bb6e5056ba618`

This branch is test-only. It has not been pushed or published.

## What changed

- `ui/LiquidGlass.kt`
  - Real backdrop capture with Compose `GraphicsLayer` (`rememberGraphicsLayer`, `DrawScope.record`, `drawLayer`).
  - `renderEffect` chain: AGSL lens over RenderEffect blur.
  - AGSL lens: rounded-rect SDF, convex squircle profile, Snell refraction (n = 1.5168), Fresnel-weighted rim, three RGB refraction taps for chromatic dispersion, dark-glass face tone curve, Blinn-Phong specular rim.
  - API 33+ full AGSL; API 31–32 blur only; API < 31 (and any surface without a backdrop) uses the tint/rim fallback.
  - **Interactive press**: `GlassPress` / `rememberGlassPress` collects `PressInteraction.Press/Release/Cancel`, remembers the touch position, and spring-animates the press amount on Compose's frame clock (no software FPS cap). Other pressable glass controls keep this feedback in 0.14.0-test4.
  - The AGSL `highlight` uniform is now updated on the cached shader just like `press` (highlight was removed from the effect key). This lets the navigation bubble animate its rim strength smoothly without recreating the RenderEffect.
  - `pressGlow` (the navigation lens uses 0.35 so its interior stays clear) and `chromaticRim` (offset warm/cool outlines for the subtle blue/yellow fringe) remain.
  - `glassOverlay` (no-backdrop fallback) also responds to press and chromatic rim.
- `ui/Components.kt`
  - **Bottom navigation is now one continuously morphing glass bubble**:
    - Every tab always shows an icon and a label in an equal-width slot.
    - The selected tab rests in a dark glass pill (`W.bg` tint, 0.90 tint alpha, highlight 0.35). The plain dark fill from 0.14.0-test3 is gone; the resting pill and the lifted lens are the same surface.
    - The bubble's fixed glass footprint is the lifted lens footprint; at rest it is scaled down to the pill. During lift it springs to the full footprint while the tint color interpolates from `W.bg` to `W.glassHigh`, tint alpha falls from 0.90 to 0.18, highlight rises from 0.35 to 1.15, press/clearness rises, and the chromatic rim appears. There is no cross-fade or swap.
    - Sizes: the resting pill is `slot - 12 dp` wide and `60 dp` high (6 dp inset top/bottom). The lifted lens is the resting pill plus 8 dp wide (`slot - 4 dp`, about 0.95–0.96 slot at current widths) and `74 dp` high (`bar + 2 dp`, 1 dp overhang top/bottom). The previous 1.44-slot slab is gone.
    - Velocity/travel stretch is capped: 5% for travel and 2.5% for velocity, total cap 8%, with a slight vertical squash while stretched. A stationary hold has no stretch and shows the compact lens immediately.
    - Springs: lift 750 stiffness / 0.82 damping; bubble center while lifted 1400 / 0.80; quick-tap and settling center 600 / 0.78; velocity stretch soft spring. Overshoot is small. The lifted lens grows out of the pill over roughly 60 fps frames and quick taps glide with a visible elongated intermediate pill.
    - Dragging follows the finger, highlights the tab under the lens, and emits `CLOCK_TICK` haptics when crossing tab boundaries. Release selects the tab under the lens, keeps the bubble at that tab, and shrinks/darkens it back into the resting pill.
    - Lens x is clamped inside the bar. With the compact width the first/last tab offset is only about 2 dp, so the edge-tab lens stays essentially under the finger.
    - Tabs retain labels, `Role.Tab`, selected semantics and individual click actions. The old shared nav press source is still gone because the lens interaction replaces it.
  - `FloatingNav` still has a separate round settings button, aligned to the 72 dp bar height, with its 4% press swell/clear/glow feedback.
  - Existing press feedback remains on `IconBtn`, `Pill`, `ConnectButton`, home/server cards, server rows, accent cards, segmented controls, `Tag` and the snackbar.
- `ui/Home.kt`
  - Comment/layout note for the 72 dp navigation; the 90 dp bottom content inset still clears it.
- `MainActivity.kt`
  - Background source capture and video fallback continue unchanged.
- `README.md`
  - Test-build note updated to 0.14.0-test4.

## API-level behavior

| API | Rendering |
| --- | --- |
| 33+ | Real backdrop + AGSL lens + blur + dispersion + dark face + rim |
| 31–32 | Real backdrop + RenderEffect blur + tint/rim (no AGSL) |
| 26–30 | Tint, sheen and rim only; no backdrop capture |

On every API the press feedback still clears the tint, adds the touch glow and strengthens the rim. The dark-face shader blend is AGSL-only (API 33+). The navigation bubble uses the same glass path; its tint/rim/chromatic transition is drawn in Compose and works on the blur and tint fallbacks too.

API 31 has a known Compose/RenderNode repaint caveat for continuously changing backdrops; it was not runtime-tested here (the available emulator image is API 34). API 31–32 and <31 paths compile but still need device/emulator runs. The `RuntimeShader` cache field is held as `Any?` and only cast inside an API 33 guard.

## Verification

- `./gradlew testDebugUnitTest assembleRelease` — passed.
  - `MatrixFieldTest` 3, `StarFieldTest` 1, `QrImageTest` 2: all passed.
  - `lintVitalRelease` passed.
- Signed APK verified with `apksigner`, `zipalign -c -p 4`, and `aapt2 dump badging`:
  - versionCode 98, versionName 0.14.0-test4, package `app.wraith.client`, same certificate.
- Installed on the `eexomi34` API 34 emulator (host GPU) over the previous test build; Settings reports `Wraith 0.14.0-test4`.
- Navigation gesture tested with adb:
  ```sh
  adb shell input motionevent DOWN 200 2180
  sleep 0.85
  adb exec-out screencap -p > nav-hold.png
  adb shell input motionevent MOVE 430 2180
  adb exec-out screencap -p > nav-drag-servers.png
  adb shell input motionevent MOVE 710 2180
  adb exec-out screencap -p > nav-drag-stats.png
  adb shell input motionevent UP 710 2180
  adb exec-out screencap -p > nav-settle.png
  ```
- Verified on the emulator:
  - Rest: icon + label for every tab, dark glass selected pill, glass capsule, separate settings button.
  - Hold: compact clear lens (about one slot, only 1 dp overhang each side), bright white rim, subtle blue/yellow fringe, refracted Matrix content, centered on the held tab. No dark pill remains under the lens.
  - Drag: lens follows across Home → Servers → Stats, highlights each tab, and the velocity stretch stays within a few percent.
  - Settle: releasing over Stats selects Stats and the lens contracts/darkens into the dark Stats pill; the Stats screen opens.
  - Quick taps Home/Servers and from Settings glide the same pill between tabs with a slight elongation. The 60 fps recording shows intermediate elongated pill frames rather than a jump.
  - The separate settings button still opens Settings.
  - Accessibility dump shows the selected tab node with `selected="true"`; labels and click actions are present.
  - `adb shell dumpsys vibrator_manager` recorded `TEXTURE_TICK` events from `app.wraith.client` during the test4 drags, confirming the boundary ticks.
  - For Matrix screenshots "Show IP and ping" was disabled so no exit IP is visible.
- 60 fps screen recording (host-GPU emulator) of tap, hold/lift, drag and release was extracted to native frames. A compact three-row filmstrip is included as `screenshots/nav-morph-frames.png`; it shows:
  - Tap Servers → Home: pill glides and elongates from about 1.83 s to 2.00 s.
  - Hold Home: rest pill grows/clears into the lens from about 3.47 s to 4.00 s.
  - Release over Stats: lens darkens and shrinks into the pill from about 5.17 s to 5.40 s.
- Glass regions update when the animated backdrop changes (the render effect follows the live source layer).
- Host-GPU emulator frame stats (NVIDIA RTX 4070 Ti via emulator; not a phone):

| Build / background | frames | p50 | p90 | p95 | p99 | janky (new metric) |
| --- | --- | --- | --- | --- | --- | --- |
| official 0.13.14 / aurora | 304 / 5s | 21 ms | 22 ms | 23 ms | 30 ms | 0 |
| 0.14.0-test / aurora | 302 / 5s | 23 ms | 26 ms | 28 ms | 30 ms | 0 |
| 0.14.0-test / Matrix | 302 / 5s | 22 ms | 27 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test2 / Matrix (resting) | 304 / 5s | 25 ms | 28 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test3 / Matrix (resting, new nav) | 303 / 5s | 26 ms | 29 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test4 / Matrix (resting, morphing bubble) | 304 / 5s | 25 ms | 28 ms | 29 ms | 31 ms | 0 |

The emulator run is not representative of a real 120 Hz phone. The test build uses about 12 glass layers on the connected Home screen now that the selected pill is itself a glass bubble. The host-GPU resting measurements stayed in the same range; real-device profiling is required before shipping.

## Known limitations / still to do

- The bubble uses one fixed glass footprint (the lifted-lens size) and scales it down for the resting pill. The backdrop sampling at rest therefore covers slightly more of the background than the visible pill; the dark resting tint masks this.
- Long-pressing **any** tab lifts a lens from that tab as an extension beyond the reference's selected-pill-only gesture.
- The nav lens samples the background layer, not scrollable screen content behind it. A second content source layer (or a Haze-style multi-area source graph) would be needed for full content-aware nav refraction.
- The segmented control still uses a shared interaction source, so its press glow is centred; the nav lens glow is centred on the moving bubble (which follows the finger).
- `server row` long-press is an existing feature: holding past the long-press timeout opens the actions sheet. The short press feedback is visible before that threshold.
- Dialogs and bottom sheets cannot sample the main window's backdrop with the current single-window capture; they get a matching tint/rim and the same press feedback, not refraction.
- Video backgrounds fall back by design.
- Some small content tiles (flag badges, accent icon tiles) intentionally stay solid to keep the layer count down.
- No adaptive quality throttle yet. If a physical device misses frames, the next step is to drop small chips/icon buttons to blur-only or the tint fallback at runtime.
- API 31 RenderNode repaint and API < 31 behavior are compiled but not runtime-tested.

## Screenshots

Bottom navigation (0.14.0-test4):

- `screenshots/nav-comparison.png` — six-panel rest / hold / drag / stretch / settle comparison
- `screenshots/nav-rest.png` — resting Home with dark glass selected pill
- `screenshots/nav-hold.png` — stationary hold, compact clear lens
- `screenshots/nav-drag-servers.png` — lens dragged to Servers
- `screenshots/nav-drag-stats.png` — lens dragged to Stats
- `screenshots/nav-stretch.png` — capped velocity stretch while dragging
- `screenshots/nav-settle-mid.png` — release/settle transition
- `screenshots/nav-settle.png` — settled on Stats
- `screenshots/nav-morph-frames.png` — 60 fps filmstrip around quick tap, hold/lift and release

Interactive press feedback (still present on other controls; captured on 0.14.0-test2, before the latest nav rebuild):

- `screenshots/press-comparison.png` — Server card, Connect button and the old nav press state over Matrix
- `screenshots/press-rest-home.png` — resting Home over Matrix
- `screenshots/press-connect.png` — Connect button held (clear + centre glow)
- `screenshots/press-card.png` — server card held
- `screenshots/press-accent-rest.png` / `screenshots/press-accent.png` — accent card
- `screenshots/press-segment-rest.png` / `screenshots/press-segment.png` — segmented control
- `screenshots/press-pill-rest.png` / `screenshots/press-pill.png` — Pill in the import sheet
- `screenshots/press-row-rest.png` / `screenshots/press-row.png` — server row short hold
- `screenshots/press-iconbtn-rest.png` / `screenshots/press-iconbtn.png` — header IconBtn
- The navigation part of `press-comparison.png` and `press-nav.png` predates the liquid lens; the 0.14.0-test4 nav behaviour is shown in the nav section above.

Resting screen captures from 0.14.0-test:

- `screenshots/home.png` — disconnected aurora, real backdrop glass
- `screenshots/settings.png` — settings groups
- `screenshots/servers.png` — search field and selected/glass server row
- `screenshots/stats.png` — stats cards and groups
- `screenshots/import-sheet.png` — bottom sheet with glass field and buttons
- `screenshots/dialog.png` — dialog tint/rim treatment
