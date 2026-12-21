# Wraith Android 0.14.0-test3 — Liquid Glass

Branch: `liquid-glass`
Base: `bf5c541` (0.13.14, Matrix refresh-rate fix)
Version: `0.14.0-test3`, versionCode 97
Application id: `app.wraith.client`
Signing certificate: `50AB8F0E526C8910663F9545AA09AE67312A7518EEC75563254E1334289664BB` (same as 0.13.14)

Test APK: `Wraith-0.14.0-test3.apk`
SHA-256: `ec0bd60e3e349cf0eac42d939116256526edaa4b5ef467a94235469bddcfee61`

This branch is test-only. It has not been pushed or published.

## What changed

- `ui/LiquidGlass.kt`
  - Real backdrop capture with Compose `GraphicsLayer` (`rememberGraphicsLayer`, `DrawScope.record`, `drawLayer`).
  - `renderEffect` chain: AGSL lens over RenderEffect blur.
  - AGSL lens: rounded-rect SDF, convex squircle profile, Snell refraction (n = 1.5168), Fresnel-weighted rim, three RGB refraction taps for chromatic dispersion, dark-glass face tone curve, Blinn-Phong specular rim.
  - API 33+ full AGSL; API 31–32 blur only; API < 31 (and any surface without a backdrop) uses the tint/rim fallback.
  - **Interactive press**: `GlassPress` / `rememberGlassPress` collects `PressInteraction.Press/Release/Cancel`, remembers the touch position, and spring-animates the press amount on Compose's frame clock (no software FPS cap). While held, the tint overlay drops to 40% of resting alpha, the AGSL face mixes toward the raw refracted backdrop, the rim brightens and a soft pulse follows the finger. Other pressable glass controls keep this feedback in 0.14.0-test3.
  - Added `pressGlow` (the nav lens uses 0.35 so its interior stays optically clear) and `chromaticRim` (offset warm/cool outlines for the subtle blue/yellow fringe). The nav lens uses dispersion 1.1, tint alpha 0.20 and highlight 1.1.
  - `glassOverlay` (no-backdrop fallback) also responds to press and chromatic rim.
- `ui/Components.kt`
  - **Bottom navigation rebuilt as a liquid lens**:
    - Every tab now shows an icon and a label all the time, in equal-width slots. The old active-only expanding label and weight change were removed.
    - The selected tab rests in a dark pill (`W.bg` at 62%) with a subtle vertical white gradient rim.
    - Press-and-hold (about 0.5 s) lifts the pill into a clear `liquidGlass` capsule: 1.44 tab-slot widths, 72 dp bar height raised to an 80 dp lens (4 dp above and below the bar). The lens scales out of the pill footprint and the pill fades, so a stationary hold already shows the wide clear capsule.
    - The lens follows the finger with a spring, stretches horizontally by up to 10% from drag velocity, and relaxes after 160 ms of no movement. The tab under the lens highlights immediately.
    - A `CLOCK_TICK` haptic fires when the finger crosses a tab boundary.
    - Release selects the tab under the lens and animates the lens into that tab's resting dark pill. Quick taps still use the individual tab clickables and keep the springy pill slide/width stretch.
    - Lens x is clamped so it never leaves the bar/screen at the first and last tabs.
    - Lens and bar both use the existing backdrop/AGSL glass system; icons and labels are drawn above the lens.
    - Tabs keep `Role.Tab`, labels, selected semantics and click actions. The old shared nav interaction source (which scaled the whole bar on touch) was removed because the new lens interaction replaces it.
  - `FloatingNav` still has a separate round settings button; it is now aligned to the 72 dp bar height, keeps its 4% press swell/clear/glow feedback and still opens Settings.
  - Existing press feedback remains on `IconBtn`, `Pill`, `ConnectButton`, home/server cards, server rows, accent cards, segmented controls, `Tag` and the snackbar.
- `ui/Home.kt`
  - Comment/layout note updated for the 72 dp floating navigation; the 90 dp bottom content inset still clears it.
- `MainActivity.kt`
  - Background source capture and video fallback continue unchanged.
- `README.md`
  - Test-build note updated to 0.14.0-test3 with the new navigation behaviour.

## API-level behavior

| API | Rendering |
| --- | --- |
| 33+ | Real backdrop + AGSL lens + blur + dispersion + dark face + rim |
| 31–32 | Real backdrop + RenderEffect blur + tint/rim (no AGSL) |
| 26–30 | Tint, sheen and rim only; no backdrop capture |

On every API the press feedback still clears the tint, adds the touch glow and strengthens the rim. The dark-face shader blend is AGSL-only (API 33+). The navigation lens uses the same glass path; its chromatic rim and brighter edge are drawn in Compose and remain on fallback paths.

API 31 has a known Compose/RenderNode repaint caveat for continuously changing backdrops; it was not runtime-tested here (the available emulator image is API 34). API 31–32 and <31 paths compile but still need device/emulator runs. The `RuntimeShader` cache field is held as `Any?` and only cast inside an API 33 guard.

## Verification

- `./gradlew testDebugUnitTest assembleRelease` — passed.
  - `MatrixFieldTest` 3, `StarFieldTest` 1, `QrImageTest` 2: all passed.
  - `lintVitalRelease` passed.
- Signed APK verified with `apksigner`, `zipalign -c -p 4`, and `aapt2 dump badging`:
  - versionCode 97, versionName 0.14.0-test3, package `app.wraith.client`, same certificate.
- Installed on the `eexomi34` API 34 emulator (host GPU) over the previous test build.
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
  Captured states: resting Home, stationary lift, drag to Servers, drag to Stats, rapid velocity stretch, mid-settle and final settled Stats.
- Verified on the emulator:
  - Rest: icon + label for every tab, dark selected pill on Home, glass capsule, separate settings circle.
  - Hold: clear wide lens (1.44 slots wide, 80 dp tall), bright white rim with blue/yellow fringe, refracted Matrix content, centred on the held tab. The old dark pill is gone while held.
  - Drag: lens follows across Home → Servers → Stats, highlights each tab under it, stretches with velocity and relaxes after the finger stops. Home and Stats edge lifts are clamped inside the bar.
  - Settle: releasing over Stats selects Stats and the lens contracts/fades into the dark Stats pill; the Stats screen opens.
  - Quick taps to Home, Servers and from Settings work normally with the springy pill transition.
  - The separate settings button still opens Settings.
  - Accessibility dump shows the selected tab node with `selected="true"`; labels and click actions are present.
  - `adb shell dumpsys vibrator_manager` recorded `TEXTURE_TICK` events from `app.wraith.client` during drags, confirming the boundary ticks.
  - For Matrix screenshots "Show IP and ping" was disabled so no exit IP is visible.
- Glass regions update when the animated backdrop changes (the render effect follows the live source layer).
- Host-GPU emulator frame stats (NVIDIA RTX 4070 Ti via emulator; not a phone):

| Build / background | frames | p50 | p90 | p95 | p99 | janky (new metric) |
| --- | --- | --- | --- | --- | --- | --- |
| official 0.13.14 / aurora | 304 / 5s | 21 ms | 22 ms | 23 ms | 30 ms | 0 |
| 0.14.0-test / aurora | 302 / 5s | 23 ms | 26 ms | 28 ms | 30 ms | 0 |
| 0.14.0-test / Matrix | 302 / 5s | 22 ms | 27 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test2 / Matrix (resting) | 304 / 5s | 25 ms | 28 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test3 / Matrix (resting, new nav) | 303 / 5s | 26 ms | 29 ms | 29 ms | 32 ms | 0 |

The emulator run is not representative of a real 120 Hz phone. The test build uses 11 glass layers on the connected Home screen; real-device profiling is required before shipping. The new nav adds a second glass surface only while the lens is lifted; at rest the nav keeps the same bar glass and a plain dark pill.

## Known limitations / still to do

- The lens is clamped horizontally at the first/last tab so it stays inside the bar and away from the settings button. A stationary lift on Home/Stats is therefore offset by up to about 0.22 slot from the finger; the tab under the lens still highlights correctly.
- Long-pressing **any** tab lifts a lens from that tab as an extension beyond the reference's selected-pill-only gesture. The resting dark pill fades while the lens is active.
- The nav lens samples the background layer, not scrollable screen content behind it. A second content source layer (or a Haze-style multi-area source graph) would be needed for full content-aware nav refraction.
- The nav lens starts by crossfading/scaling out of the dark pill rather than true shape interpolation; the handoff is masked by the scale spring but is not a vector morph.
- The segmented control still uses a shared interaction source, so its press glow is centred; the nav lens glow is centred on the moving lens (which follows the finger).
- `server row` long-press is an existing feature: holding past the long-press timeout opens the actions sheet. The short press feedback is visible before that threshold.
- Dialogs and bottom sheets cannot sample the main window's backdrop with the current single-window capture; they get a matching tint/rim and the same press feedback, not refraction.
- Video backgrounds fall back by design.
- Some small content tiles (flag badges, accent icon tiles) intentionally stay solid to keep the layer count down.
- No adaptive quality throttle yet. If a physical device misses frames, the next step is to drop small chips/icon buttons to blur-only or the tint fallback at runtime.
- API 31 RenderNode repaint and API < 31 behavior are compiled but not runtime-tested.

## Screenshots

Bottom navigation (0.14.0-test3):

- `screenshots/nav-comparison.png` — six-panel rest / hold / drag / velocity stretch / settle comparison
- `screenshots/nav-rest.png` — resting Home with dark selected pill
- `screenshots/nav-hold.png` — stationary hold, clear wide lens
- `screenshots/nav-drag-servers.png` — lens dragged to Servers
- `screenshots/nav-drag-stats.png` — lens dragged to Stats
- `screenshots/nav-stretch.png` — velocity stretch while dragging
- `screenshots/nav-settle-mid.png` — release/settle transition
- `screenshots/nav-settle.png` — settled on Stats

Interactive press feedback (still present on other controls; captured on 0.14.0-test2, before the new nav lens):

- `screenshots/press-comparison.png` — Server card, Connect button and the old nav press state over Matrix
- `screenshots/press-rest-home.png` — resting Home over Matrix
- `screenshots/press-connect.png` — Connect button held (clear + centre glow)
- `screenshots/press-card.png` — server card held
- `screenshots/press-accent-rest.png` / `screenshots/press-accent.png` — accent card
- `screenshots/press-segment-rest.png` / `screenshots/press-segment.png` — segmented control
- `screenshots/press-pill-rest.png` / `screenshots/press-pill.png` — Pill in the import sheet
- `screenshots/press-row-rest.png` / `screenshots/press-row.png` — server row short hold
- `screenshots/press-iconbtn-rest.png` / `screenshots/press-iconbtn.png` — header IconBtn
- The navigation part of `press-comparison.png` and `press-nav.png` predates the new lens; the test3 nav behaviour is shown in the nav section above.

Resting screen captures from 0.14.0-test:

- `screenshots/home.png` — disconnected aurora, real backdrop glass
- `screenshots/settings.png` — settings groups
- `screenshots/servers.png` — search field and selected/glass server row
- `screenshots/stats.png` — stats cards and groups
- `screenshots/import-sheet.png` — bottom sheet with glass field and buttons
- `screenshots/dialog.png` — dialog tint/rim treatment
