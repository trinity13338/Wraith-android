# Wraith Android 0.14.0-test5 — Liquid Glass

Branch: `liquid-glass`
Base: `bf5c541` (0.13.14, Matrix refresh-rate fix)
Version: `0.14.0-test5`, versionCode 99
Application id: `app.wraith.client`
Signing certificate: `50AB8F0E526C8910663F9545AA09AE67312A7518EEC75563254E1334289664BB` (same as 0.13.14)

Test APK: `Wraith-0.14.0-test5.apk`
SHA-256: `a5bde85ebee4a32fa49e92cd4617c28739dfaaa396c871dfcff0dcfc225ec2f6`

This branch is test-only. It has not been pushed or published.

## What changed

- `ui/Components.kt` — the bottom navigation now follows the GlassLens selection behaviour from [bilalgursen/liquid-glass](https://github.com/bilalgursen/liquid-glass):
  - **Reference constants**: `TRAVEL_W = 0.12`, `TRAVEL_H = 0.35`, `HOLD = 100 ms`, `GRACE = 80 ms`, travel threshold `6%` of an option width. `OPTION_UNITS = 80` and `OPTICS = (80 * 1.35) / 120` are kept as documented constants; the Wraith glass shader keeps its own optics.
  - **Geometry**: the bubble's base box is the resting pill (`slot - 12 dp` wide, `60 dp` high). On press/travel it scales by `(1 + 0.12 * press)` horizontally and `(1 + 0.35 * press)` vertically. There is no separate larger lens footprint.
  - **Springs**: the engine's omega/zeta values are used directly in a small Compose step integration:
    - press `{omega: 16, zeta: 0.6}` → stiffness 256, damping 0.6
    - slide `{omega: 14, zeta: 0.75}` → stiffness 196, damping 0.75
    - drag `{omega: 40, zeta: 0.999}` → stiffness 1600, damping 0.999
    The frame loop runs only while a spring is moving and stops completely at rest.
  - **Quick tab tap**: the selected option's highlight becomes a clear lens that travels to the new tab, swells +12% / +35% while clear, and frosts back into the resting pill once it is within 6% of the target. It no longer just slides a dark pill.
  - **Press selected**: the clear lens opens in place immediately; releasing frosts it back.
  - **Press another tab**: after 100 ms (or as soon as the pointer moves more than 4 dp) clear glass grows out of the press (`bud` 0 → 1) while the previous flat highlight fades over 140 ms. The glass follows a drag with the drag spring, highlights the tab under it, and ticks on tab boundaries.
  - **Release**: the tab under the lens is selected; the lens slides to its centre and frosts into the selected pill. Release selection is handled directly; the 80 ms grace keeps the tab clickables quiet for a trailing click from the press.
  - A quick tap still uses the normal tab click/selection path. Holding/dragging a lens disables the tab clickables for the duration and for the 80 ms grace.
  - Kept: all labels, tab-under-lens highlight, `CLOCK_TICK` haptics on drag boundaries, the separate 72 dp settings button, and the existing press feedback on all other glass controls.
  - `ui/LiquidGlass.kt` keeps the press/highlight shader work from test4 (`highlight` and `press` are cached-shader uniforms, so the lens rim/clearness can animate without rebuilding the RenderEffect).
- `app/src/main/assets/licenses/liquid-glass.txt` and `THIRD_PARTY_NOTICES.md`
  - MIT notice and attribution for bilalgursen/liquid-glass (Copyright (c) 2026 Bilal Abdullah Gürşen).
- `ui/Home.kt`
  - 72 dp floating navigation note (unchanged from test4); the 90 dp content inset still clears it.
- `README.md`
  - Test-build note updated to 0.14.0-test5.

## API-level behavior

| API | Rendering |
| --- | --- |
| 33+ | Real backdrop + AGSL lens + blur + dispersion + dark face + rim |
| 31–32 | Real backdrop + RenderEffect blur + tint/rim (no AGSL) |
| 26–30 | Tint, sheen and rim only; no backdrop capture |

The GlassLens selection timings, springs, swell factors and echo are Compose-side and run on every API. The clear lens still uses Wraith's backdrop/AGSL glass system where a backdrop is available.

API 31 has a known Compose/RenderNode repaint caveat for continuously changing backdrops; it was not runtime-tested here (the available emulator image is API 34). API 31–32 and <31 paths compile but still need device/emulator runs. The `RuntimeShader` cache field is held as `Any?` and only cast inside an API 33 guard.

## Verification

- `./gradlew testDebugUnitTest assembleRelease` — passed.
  - `MatrixFieldTest` 3, `StarFieldTest` 1, `QrImageTest` 2: all passed.
  - `lintVitalRelease` passed.
- Signed APK verified with `apksigner`, `zipalign -c -p 4`, and `aapt2 dump badging`:
  - versionCode 99, versionName 0.14.0-test5, package `app.wraith.client`, same certificate.
- Installed on the `eexomi34` API 34 emulator (host GPU) over the previous test build; Settings reports `Wraith 0.14.0-test5`.
- Verified on the emulator:
  - Quick tab tap: clear lens leaves the old tab, crosses tabs and frosts into the new selected pill. (Captured at full resolution from a 60 fps recording.)
  - Press the selected tab: lens opens in place immediately; release frosts it back.
  - Press another tab for 100 ms: clear glass appears under the finger; a drag before 100 ms also opens it.
  - Hold/drag across Home → Servers → Stats: lens follows the finger with the drag spring, highlights the tab under it, and selects Stats on release.
  - Press-and-hold release without dragging selects the pressed option.
  - Quick taps still click/select normally; the Settings button still opens Settings.
  - Haptic ticking confirmed with `adb shell dumpsys vibrator_manager` (`TEXTURE_TICK` events from `app.wraith.client` during drags).
  - Matrix screenshots had "Show IP and ping" disabled, so no exit IP is visible.
- 60 fps screen recording (host-GPU emulator) of quick tap, press-selected, press-other and drag was extracted to native frames. `screenshots/nav-morph-frames.png` shows the frame sequences; `screenshots/nav-comparison.png` collects the resting, travel, press, drag and settled states.
- Host-GPU emulator frame stats (NVIDIA RTX 4070 Ti via emulator; not a phone):

| Build / background | frames | p50 | p90 | p95 | p99 | janky (new metric) |
| --- | --- | --- | --- | --- | --- | --- |
| official 0.13.14 / aurora | 304 / 5s | 21 ms | 22 ms | 23 ms | 30 ms | 0 |
| 0.14.0-test / aurora | 302 / 5s | 23 ms | 26 ms | 28 ms | 30 ms | 0 |
| 0.14.0-test / Matrix | 302 / 5s | 22 ms | 27 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test2 / Matrix (resting) | 304 / 5s | 25 ms | 28 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test3 / Matrix (resting) | 303 / 5s | 26 ms | 29 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test4 / Matrix (resting) | 304 / 5s | 25 ms | 28 ms | 29 ms | 31 ms | 0 |
| 0.14.0-test5 / Matrix (resting) | 304 / 5s | 24 ms | 28 ms | 29 ms | 32 ms | 0 |

The emulator run is not representative of a real 120 Hz phone. The nav's spring loop stops at rest; real-device 120 Hz profiling is still required before shipping.

## Known limitations / deviations from the upstream GlassLens

- Wraith keeps its **single glass bubble** as the selected highlight and the travelling lens. Upstream draws a separate flat highlight and a canvas lens above the options; there is no separate flat highlight layer at rest here. A 140 ms flat highlight echo is faded in only when glass appears under a press on another tab.
- Tab labels/icons are drawn **above** the lens, as in the earlier Wraith nav. The glass refracts the app backdrop, not the tab content itself, so it does not bend/magnify the labels the way the upstream canvas lens does.
- Release selection is handled directly by the bar pointer handler; the upstream waits for the click that follows pointer-up and uses GRACE to leave if no click arrives. Wraith uses the 80 ms GRACE window as a trailing-click guard and selects on release.
- The resting selected pill is a dark glass pill with a rim, not the upstream flat fill. This was kept from the test4 look.
- Wraith keeps its own AGSL/blur optics and haptic ticks; upstream's OPTION_UNITS/OPTICS constants are preserved in code for reference but not used to switch the shader optical model.
- The nav lens still samples the background layer, not scrollable screen content behind it. A content source layer or a Haze-style multi-area graph would be needed for full content-aware refraction.
- The segmented control still uses a shared interaction source, so its press glow is centred. All other existing press feedback remains.
- `server row` long-press is an existing feature: holding past the long-press timeout opens the actions sheet. Dialogs and bottom sheets remain tint+rim fallback; video backgrounds fall back by design; flag badges and some accent tiles stay solid to keep layer count down.
- API 31–32 and <31 paths compile but are not runtime-tested; API 31's RenderNode repaint caveat remains.

## Screenshots

Bottom navigation (0.14.0-test5):

- `screenshots/nav-comparison.png` — six-panel rest / quick-travel / press-selected / press-other / drag / settled comparison
- `screenshots/nav-rest.png` — resting Home with the dark selected pill
- `screenshots/nav-travel.png` — quick tap clear lens mid-travel
- `screenshots/nav-press-selected.png` — press on the selected tab, lens opens in place
- `screenshots/nav-press-other.png` — glass under the press on another tab
- `screenshots/nav-drag-servers.png`, `screenshots/nav-drag-stats.png` — dragged lens
- `screenshots/nav-settle.png` — settled on Stats
- `screenshots/nav-morph-frames.png` — 60 fps frame sequences for quick travel, press-selected, press-other and drag

Interactive press feedback (still present on other controls; captured on 0.14.0-test2, before the latest nav rebuild):

- `screenshots/press-comparison.png` — Server card, Connect button and old nav press state over Matrix
- `screenshots/press-rest-home.png` — resting Home over Matrix
- `screenshots/press-connect.png`, `press-card.png` — held Connect / server card
- `screenshots/press-accent-rest.png` / `press-accent.png`
- `screenshots/press-segment-rest.png` / `press-segment.png`
- `screenshots/press-pill-rest.png` / `press-pill.png`
- `screenshots/press-row-rest.png` / `press-row.png`
- `screenshots/press-iconbtn-rest.png` / `press-iconbtn.png`
- The navigation part of `press-comparison.png` and `press-nav.png` predates the liquid lens.

Resting screen captures from 0.14.0-test:

- `screenshots/home.png`, `settings.png`, `servers.png`, `stats.png`, `import-sheet.png`, `dialog.png`
