# Liquid Glass

Part of the Wraith 0.14.0 big update / большое обновление. Wraith 0.14.0 ships Liquid Glass throughout the interface.

## Rendering

- Cards, chips, buttons, the connect control, the floating navigation, settings groups and the Servers and Stats screens capture the live app background through a Compose `GraphicsLayer`.
- Android 13+ bends it through an AGSL lens: Snell refraction, a squircle edge profile, a Fresnel-weighted rim, chromatic dispersion, a measured dark-glass face curve and a Blinn-Phong specular edge.
- Android 12L uses the same backdrop with a `RenderEffect` blur only; older Android versions keep the translucent tint and rim.
- Dialogs, bottom sheets and text fields use a matching tint/rim without cross-window refraction. Video backgrounds keep the legacy surface because a `TextureView` is not part of the Compose layer.

## Press feedback

Pressable glass controls clear their tint and dark glass face while held, add a soft glow at the touch point, brighten the rim and swell with a spring; release springs back. This applies to `Pill`, `IconBtn`, `ConnectButton`, the settings button, cards, server rows, accent cards, segmented controls, `Tag` and the snackbar.

## Bottom navigation — GlassLens

The bottom navigation follows the GlassLens interaction model from [bilalgursen/liquid-glass](https://github.com/bilalgursen/liquid-glass):

- Every tab is an icon plus a label; the selected tab rests on a dark glass pill.
- A quick tap makes the highlight leave as a clear lens, travel across the bar and frost into the new pill.
- Pressing the selected tab opens the clear lens in place immediately.
- Holding another tab for 100 ms, or dragging more than 4 dp, grows clear glass out of the press. The old highlight fades over 140 ms. The lens follows the finger, highlights the tab beneath it and ticks haptically at tab boundaries.
- Release selects the tab under the lens and settles it into that tab's resting pill.
- Clean taps and holds stay native clickable targets, so selecting the already-selected tab — for example, returning from Settings to it — works immediately. A cancelled gesture closes the lens instead of leaving it open.
- Geometry: the bubble starts as the resting pill; while pressed/travelling it swells by +12% width and +35% height.
- Springs: press 16/0.6, slide 14/0.75, drag 40/0.999 (omega / zeta). The bubble switches back to the resting pill once it is within 6% of the target.
- Haptic ticks are emitted on tab-boundary crossings.

## Frame clock and 120 Hz

Liquid Glass animations and the GlassLens spring loop run on the display's frame clock. There is no artificial FPS cap.

- Wraith already asks the window for the current display's highest supported refresh rate through `WindowManager.LayoutParams.preferredRefreshRate`.
- On Android 15 (API 35+) the activity also disables adaptive-refresh power balancing for its window (`Window.isFrameRatePowerSavingsBalanced = false`) and sets the decor view's `requestedFrameRate` to the display's maximum supported rate.
- The rate request is reapplied on resume and when the current display changes. Older releases keep the `preferredRefreshRate` request.
- Network and tunnel work remains independent of the UI refresh rate.
- With the system animator duration scale set to zero (Remove animations / Reduce Motion), the navigation highlight jumps instead of animating; Compose animations on the other controls follow the same system scale.

### Frame-rate validation

Verified on a copied API 34 AVD configured with `hw.lcd.vsync=120` and launched with `-vsync-rate 120`:

- `dumpsys display` reported the active display mode at 120.00001 Hz and the app's `PRIORITY_APP_REQUEST_BASE_MODE_REFRESH_RATE` vote at 120.00001 Hz.
- `dumpsys gfxinfo app.wraith.client` over five seconds reported 605 frames (about 121 fps) and zero Android-janky frames.
- Setting the emulator's global animator duration scale to 0 made a tab selection jump directly to the new dark pill without a clear-lens travel, confirming the Reduce Motion path.

The API 35 `isFrameRatePowerSavingsBalanced` / `requestedFrameRate` branches compile against API 35 but were not exercised here because the available emulator system image is API 34. A real Android 15 device or API 35 system image should be used for final validation of that path.

## Platform behavior

| API | Rendering |
| --- | --- |
| 33+ | Real backdrop + AGSL lens + blur + dispersion + dark face + rim |
| 31–32 | Real backdrop + RenderEffect blur + tint/rim (no AGSL) |
| 26–30 | Tint, sheen and rim only; no backdrop capture |

API 31's Compose/RenderNode repaint behavior needs additional device validation. API 31–32 and older paths compile but have not been exercised on physical hardware.

## Implementation notes

- The selected tab's highlight and the travelling lens are the same glass bubble. The upstream project uses a separate flat highlight and an overlay canvas lens; Wraith keeps one surface for a continuous morph and fades a flat highlight echo only when glass grows out of a press on another tab.
- Icons and labels sit above the lens. The lens refracts the app backdrop, not the labels themselves.
- The lens samples the background layer, not scrollable screen content behind the bar.
- Dialogs and bottom sheets use the tint/rim fallback; the segmented control's press glow is centred.
- The optical model remains Wraith's existing AGSL shader. Upstream's `OPTION_UNITS` / `OPTICS` values are kept as documented constants and do not replace that model.
- Real 120 Hz devices and API 31–32 should still be validated for final performance and rendering behavior.

## Attribution

The GlassLens selection behavior, timing constants and spring values are adapted from [bilalgursen/liquid-glass](https://github.com/bilalgursen/liquid-glass), MIT License, Copyright (c) 2026 Bilal Abdullah Gürşen. The license notice is included at `app/src/main/assets/licenses/liquid-glass.txt`; other Liquid Glass credits are in `THIRD_PARTY_NOTICES.md`.

## Screenshots

- `screenshots/nav-comparison.png` — resting, quick-travel, press-selected, press-other, drag and settled states
- `screenshots/nav-morph-frames.png` — 60 fps capture of the navigation transitions
- `screenshots/nav-rest.png`, `nav-travel.png`, `nav-press-selected.png`, `nav-press-other.png`, `nav-drag-servers.png`, `nav-drag-stats.png`, `nav-settle.png`
- `screenshots/home.png`, `settings.png`, `servers.png`, `stats.png`, `import-sheet.png`, `dialog.png`
- `screenshots/press-comparison.png` and the per-control `press-*.png` captures
