# Wraith Android 0.14.0-test2 — Liquid Glass

Branch: `liquid-glass`
Base: `bf5c541` (0.13.14, Matrix refresh-rate fix)
Version: `0.14.0-test2`, versionCode 96
Application id: `app.wraith.client`
Signing certificate: `50AB8F0E526C8910663F9545AA09AE67312A7518EEC75563254E1334289664BB` (same as 0.13.14)

Test APK: `Wraith-0.14.0-test2.apk`
SHA-256: `20fe9ee81accef48058a37c2c5d98846ce088f913fd724d21b9501c1958d85f3`

This branch is test-only. It has not been pushed or published.

## What changed

- `ui/LiquidGlass.kt`
  - Real backdrop capture with Compose `GraphicsLayer` (`rememberGraphicsLayer`, `DrawScope.record`, `drawLayer`).
  - `renderEffect` chain: AGSL lens over RenderEffect blur.
  - AGSL lens: rounded-rect SDF, convex squircle profile, Snell refraction (n = 1.5168), Fresnel-weighted rim, three RGB refraction taps for chromatic dispersion, dark-glass face tone curve, Blinn-Phong specular rim.
  - API 33+ full AGSL; API 31–32 blur only; API < 31 (and any surface without a backdrop) uses the tint/rim fallback.
  - **Interactive press**: `GlassPress` / `rememberGlassPress` collects `PressInteraction.Press/Release/Cancel`, remembers the touch position, and spring-animates the press amount on Compose's frame clock (no software FPS cap).
  - While held: the tint overlay drops to 40% of its resting alpha; the AGSL `press` uniform mixes the dark face 60% toward the raw refracted backdrop and boosts the specular/Fresnel rim by 75%; a soft radial white glow is drawn from the touch point; the rim gradient brightens. The shader's press uniform is updated on the cached `RuntimeShader` (the `RenderEffect` is not recreated per frame).
  - `glassOverlay` (no-backdrop fallback) also responds to press: tint clears by 60%, a radial glow appears, and the rim strengthens.
- `MainActivity.kt`
  - Wraps the live background in `Modifier.liquidGlassSource(backdrop)` on every screen.
  - Provides `LocalLiquidGlassBackdrop` to the whole main window.
  - Keeps video backgrounds on the existing fallback because a TextureView is not part of the Compose graphics layer.
- `Components.kt`
  - `Glass`, `GlassColumn`, `Chip`, `IconBtn`, `Pill`, `ConnectButton`, and `FloatingNav` use the glass material.
  - Press states added to `IconBtn` (4.5% swell), `Pill` (3.5%), `ConnectButton` (2.5%), nav bubble (2.2%), settings circle (4%), and `Glass` cards (when the caller supplies a `GlassPress`).
  - Nav items share one `MutableInteractionSource`, so pressing any item presses the whole nav bubble.
- `Home.kt`
  - The server card uses a press state with a 2% swell.
- `Servers.kt`
  - Search field, server rows, and subscription announcements use the material. Server rows press with a 2% swell and the touch glow; the existing long-press actions sheet is unchanged.
- `Settings.kt`
  - Segmented controls (shared source, 2% swell) and accent picker cards (3.5% swell) use the interactive material; groups already use `GlassColumn`.
- `Dialogs.kt`
  - Dialogs and bottom sheets use `glassOverlay` (translucent tint + specular rim) because they are separate windows.
  - `Tag` and the snackbar use the same press feedback.
  - Text fields use translucent containers and lighter glass borders.
- `QrScanner.kt` / `EditorDialog`
  - Disable the main-window backdrop inside dialog windows so their controls use the matching fallback.
- `README.md`, `THIRD_PARTY_NOTICES.md`
  - Test-build note and upstream attribution (Kyant0/AndroidLiquidGlass, sohumsuthar/liquid-glass, liquid_glass_widgets).

## API-level behavior

| API | Rendering |
| --- | --- |
| 33+ | Real backdrop + AGSL lens + blur + dispersion + dark face + rim |
| 31–32 | Real backdrop + RenderEffect blur + tint/rim (no AGSL) |
| 26–30 | Tint, sheen and rim only; no backdrop capture |

On every API the press feedback still clears the tint, adds the touch glow and strengthens the rim. The dark-face shader blend is AGSL-only (API 33+).

API 31 has a known Compose/RenderNode repaint caveat for continuously changing backdrops; it was not runtime-tested here (the available emulator image is API 34). API 31–32 and <31 paths compile but still need device/emulator runs. The `RuntimeShader` cache field is held as `Any?` and only cast inside an API 33 guard to avoid class references on older releases.

## Verification

- `./gradlew testDebugUnitTest assembleRelease` — passed.
  - `MatrixFieldTest` 3, `StarFieldTest` 1, `QrImageTest` 2: all passed.
  - `lintVitalRelease` passed.
- Signed APK verified with `apksigner`, `zipalign -c -p 4`, and `aapt2 dump badging`.
- Installed on the `eexomi34` API 34 emulator (host GPU) over 0.13.14 / 0.14.0-test (same signing key).
- Verified press-and-hold with adb:
  ```sh
  adb shell input motionevent DOWN <x> <y>
  adb exec-out screencap -p > pressed.png
  adb shell input motionevent UP <x> <y>   # or CANCEL to avoid firing the click
  ```
  For Matrix screenshots, "Show IP and ping" was turned off so no exit IP is visible.
- Controls verified visually on the emulator:
  - Server card (rest vs held over Matrix).
  - Connect button (solid pink resting -> very clear with touch glow while held).
  - Floating nav bubble (pressing the Home item makes the whole bubble press, glow and swell).
  - Accent picker card, segmented control, Pill button in the import sheet, server row (short hold, before the long-press sheet), and IconBtn.
  - Dialogs/import sheet still open and close correctly; the existing long-press action sheet on a server row still opens after its long-press timeout.
- Glass regions update when the animated backdrop changes (the render effect follows the live source layer).
- Host-GPU emulator frame stats (NVIDIA RTX 4070 Ti via emulator; not a phone):

| Build / background | frames | p50 | p90 | p95 | p99 | janky (new metric) |
| --- | --- | --- | --- | --- | --- | --- |
| official 0.13.14 / aurora | 304 / 5s | 21 ms | 22 ms | 23 ms | 30 ms | 0 |
| 0.14.0-test / aurora | 302 / 5s | 23 ms | 26 ms | 28 ms | 30 ms | 0 |
| 0.14.0-test / Matrix | 302 / 5s | 22 ms | 27 ms | 29 ms | 32 ms | 0 |
| 0.14.0-test2 / Matrix (resting) | 304 / 5s | 25 ms | 28 ms | 29 ms | 32 ms | 0 |

The emulator run is not representative of a real 120 Hz phone. The test build uses 11 glass layers on the connected Home screen; real-device profiling is required before shipping. Press feedback adds only a short spring and a radial glow on top of the existing per-frame glass rendering.

## Known limitations / still to do

- Dialogs and bottom sheets cannot sample the main window's backdrop with the current single-window capture; they get a matching tint and rim, not refraction. Their press feedback is the fallback tint/glow/rim.
- The floating nav samples the background layer, not scrollable screen content behind it. A second content source layer (or a Haze-style multi-area source graph) would be needed for full content-aware nav refraction.
- The nav bubble and segmented control use a shared interaction source, so their glow is centered instead of following the exact finger position. Controls with their own source (card, Connect, IconBtn, Pill, accent cards, server rows) use the press position.
- `server row` long-press is an existing feature: holding past the long-press timeout opens the actions sheet. The clear/glow state is visible while holding before that threshold; the row is then covered by the sheet.
- Video backgrounds fall back by design.
- Some small content tiles (flag badges, accent icon tiles) intentionally stay solid to keep the layer count down.
- No adaptive quality throttle yet. If a physical device misses frames, the next step is to drop small chips/icon buttons to blur-only or the tint fallback at runtime.
- API 31 RenderNode repaint and API < 31 behavior are compiled but not runtime-tested.

## Screenshots

Resting/held pairs:

- `screenshots/press-comparison.png` — side-by-side Server card, Connect button and Floating nav over Matrix
- `screenshots/press-rest-home.png` — resting Home over Matrix
- `screenshots/press-connect.png` — Connect button held (clear + center glow)
- `screenshots/press-nav.png` — nav bubble held (shared nav item source)
- `screenshots/press-card.png` — server card held
- `screenshots/press-accent-rest.png` / `screenshots/press-accent.png` — accent card
- `screenshots/press-segment-rest.png` / `screenshots/press-segment.png` — segmented control
- `screenshots/press-pill-rest.png` / `screenshots/press-pill.png` — Pill in the import sheet
- `screenshots/press-row-rest.png` / `screenshots/press-row.png` — server row short hold
- `screenshots/press-iconbtn-rest.png` / `screenshots/press-iconbtn.png` — header IconBtn

Resting screen captures from 0.14.0-test:

- `screenshots/home.png` — disconnected aurora, real backdrop glass
- `screenshots/settings.png` — settings groups
- `screenshots/servers.png` — search field and selected/glass server row
- `screenshots/stats.png` — stats cards and groups
- `screenshots/import-sheet.png` — bottom sheet with glass field and buttons
- `screenshots/dialog.png` — dialog tint/rim treatment
