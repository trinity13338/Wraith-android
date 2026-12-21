# Wraith Android 0.14.0-test — Liquid Glass

Branch: `liquid-glass`  
Base: `bf5c541` (0.13.14, Matrix refresh-rate fix)  
Version: `0.14.0-test`, versionCode 95  
Application id: `app.wraith.client`  
Signing certificate: `50AB8F0E526C8910663F9545AA09AE67312A7518EEC75563254E1334289664BB` (same as 0.13.14)

Test APK: `Wraith-0.14.0-test.apk`  
SHA-256: `876306ed4dbd91335ade04a9e55c44fc822b4e3c76977afdaf98f5bce495ac91`

This branch is test-only. It has not been pushed or published.

## What changed

- `ui/LiquidGlass.kt`
  - Real backdrop capture with Compose `GraphicsLayer` (`rememberGraphicsLayer`, `DrawScope.record`, `drawLayer`).
  - `renderEffect` chain: AGSL lens over RenderEffect blur.
  - AGSL lens: rounded-rect SDF, convex squircle profile, Snell refraction (n = 1.5168), Fresnel-weighted rim, three RGB refraction taps for chromatic dispersion, dark-glass face tone curve, Blinn-Phong specular rim.
  - API 33+ full AGSL; API 31–32 blur only; API < 31 (and any surface without a backdrop) uses the tint/rim fallback.
- `MainActivity.kt`
  - Wraps the live background in `Modifier.liquidGlassSource(backdrop)` on every screen.
  - Provides `LocalLiquidGlassBackdrop` to the whole main window.
  - Keeps video backgrounds on the existing fallback because a TextureView is not part of the Compose graphics layer.
- `Components.kt`
  - `Glass`, `GlassColumn`, `Chip`, `IconBtn`, `Pill`, `ConnectButton`, and `FloatingNav` use the glass material.
- `Servers.kt`
  - Search field, server rows, and subscription announcements use the material.
- `Settings.kt`
  - Segmented controls and accent picker cards use the material; groups already use `GlassColumn`.
- `Dialogs.kt`
  - Dialogs and bottom sheets use `glassOverlay` (translucent tint + specular rim) because they are separate windows.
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

API 31 has a known Compose/RenderNode repaint caveat for continuously changing backdrops; it was not runtime-tested here (the available emulator image is API 34). API 31–32 and <31 paths compile but still need device/emulator runs.

## Verification

- `./gradlew testDebugUnitTest assembleRelease` — passed.
  - `MatrixFieldTest` 3, `StarFieldTest` 1, `QrImageTest` 2: all passed.
  - `lintVitalRelease` passed.
- Signed APK verified with `apksigner`, `zipalign -c -p 4`, and `aapt2 dump badging`.
- Installed on the `eexomi34` API 34 emulator over 0.13.14 (same signing key).
- Connected to the local test VLESS server and verified:
  - Home glass over animated aurora.
  - Home glass over connected Matrix.
  - Settings root and Appearance.
  - Servers search/rows.
  - Stats cards/groups.
  - Import bottom sheet and About dialog.
  - Input dialog with text field.
  - Glass regions update when the animated backdrop changes.
- Host-GPU emulator frame stats (NVIDIA RTX 4070 Ti via emulator; not a phone):

| Build / background | frames | p50 | p90 | p95 | p99 | janky (new metric) |
| --- | --- | --- | --- | --- | --- | --- |
| official 0.13.14 / aurora | 304 / 5s | 21 ms | 22 ms | 23 ms | 30 ms | 0 |
| 0.14.0-test / aurora | 302 / 5s | 23 ms | 26 ms | 28 ms | 30 ms | 0 |
| 0.14.0-test / Matrix | 302 / 5s | 22 ms | 27 ms | 29 ms | 32 ms | 0 |

The emulator run is not representative of a real 120 Hz phone. The test build uses 11 glass layers on the connected Home screen; real-device profiling is required before shipping.

## Known limitations / still to do

- Dialogs and bottom sheets cannot sample the main window's backdrop with the current single-window capture; they get a matching tint and rim, not refraction.
- The floating nav samples the background layer, not scrollable screen content behind it. A second content source layer (or a Haze-style multi-area source graph) would be needed for full content-aware nav refraction.
- Video backgrounds fall back by design.
- Some small content tiles (flag badges, accent icon tiles) intentionally stay solid to keep the layer count down.
- No adaptive quality throttle yet. If a physical device misses frames, the next step is to drop small chips/icon buttons to blur-only or the tint fallback at runtime.
- API 31 RenderNode repaint and API < 31 behavior are compiled but not runtime-tested.

## Screenshots

- `screenshots/home.png` — disconnected aurora, real backdrop glass
- `screenshots/settings.png` — settings groups
- `screenshots/servers.png` — search field and selected/glass server row
- `screenshots/stats.png` — stats cards and groups
- `screenshots/import-sheet.png` — bottom sheet with glass field and buttons
- `screenshots/dialog.png` — dialog tint/rim treatment

Connected Matrix screenshots were also captured locally; they contain the test network's exit IP and are not included.
