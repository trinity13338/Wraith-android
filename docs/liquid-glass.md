# Liquid Glass

Reworked in Wraith 0.15.0. The code is in `ui/LiquidGlass.kt`; the navigation is in `ui/Components.kt`.

## Two layers

| Layer | What | Surface |
| --- | --- | --- |
| Content | cards, setting groups, server rows, search, pills, dialogs, sheets | `solidSurface`, opaque |
| Functional | navigation, toolbar buttons, connect control, home chips and server control, messages | `liquidGlass` |

Dialogs and bottom sheets are separate windows and cannot sample the app, so they are opaque too.

## What the glass sees

Three pictures are recorded with `liquidGlassSource`:

- `wallpaper`: the background only. Controls inside a screen sample it.
- `page`: the background and the current screen. The navigation and messages sample it, so scrolled content is refracted.
- `barPicture`: the navigation bar with its icons and labels. The moving lens samples `page` and then this one.

A surface must never be inside the picture it samples.

## The lens

Inside a rim band (the bezel) the shader takes the picture from further inward, along the normal of the outline. The offset follows a quarter circle: nothing at the inner edge of the band, steep at the outline. The middle stays undistorted. Then it:

1. raises saturation and holds bright backdrops down, so that light labels stay readable;
2. mixes in the tint;
3. adds a thin rim, brightest at the upper left with a fainter answer at the lower right, and a glow under the finger.

`GlassStyle` holds the numbers: `Regular` for bars, `Control` for small shapes, `Clear` for the moving lens. They are tuned by eye.

A `RenderEffect` copies the shader's uniforms when it is created. Changing them afterwards has no effect, so `GlassEffects` creates a new effect for each change and reuses the compiled shader.

## Navigation

The gestures follow GlassLens from [bilalgursen/liquid-glass](https://github.com/bilalgursen/liquid-glass): a tap sends the lens to the new tab; holding a tab for 100 ms or dragging more than 4 dp opens it under the finger; release selects the tab below it. Springs (omega / zeta): press 16/0.6, slide 14/0.75, drag 40/0.999. The lens swells by 12% in width and 35% in height.

While it moves, it also stretches with its speed: up to 45% longer and 26% flatter, through a loose 24/0.5 spring. `navStretch` keeps that below its limit at any speed. Pulled past the first or last tab, the lens gives way by at most 12 dp (`navRubber`).

The springs run in one loop that sleeps at rest and is woken through a conflated channel, so a movement that arrives in the frame where the loop settles is not lost. With system animations off, the highlight jumps.

## Fallbacks

| Condition | Rendering |
| --- | --- |
| Android 13+ | bend, blur, tint, rim |
| Android 12 | blur, tint, rim |
| Android 8–11, video background, battery saver, high-contrast text | almost opaque surface with the same rim |

## Attribution

GlassLens behaviour, timing and spring values: Copyright (c) 2026 Bilal Abdullah Gürşen, MIT License (`app/src/main/assets/licenses/liquid-glass.txt`). Other credits are in `THIRD_PARTY_NOTICES.md`.
