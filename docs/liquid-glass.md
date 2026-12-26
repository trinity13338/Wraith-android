# Liquid Glass

Reworked in Wraith 0.15.0. The code is in `ui/LiquidGlass.kt`; the navigation is in `ui/Components.kt`.

## What the glass sees

Every surface uses `liquidGlass`. Three pictures are recorded with `liquidGlassSource`:

- `wallpaper`: the background only. Everything inside a screen samples it: cards, server rows, buttons, search.
- `page`: the background and the current screen. The navigation and messages sample it, so scrolled content is refracted.
- `barPicture`: the navigation bar with its icons and labels. The moving lens samples `page` and then this one.

Dialogs and bottom sheets are separate windows and cannot sample the live page. They get a still picture of it, taken when they open (`rememberFrozenBackdrop`).

A surface must never be inside the picture it samples.

## The lens

The glass is a clear slab with a convex squircle rim (the bezel). A ray that comes straight down is bent by the rim according to Snell's law (n = 1.5168) and meets the picture further inward. Fresnel's equations take light away where the surface turns steep, so the shift fades out at the very outline and there is no seam. The derivation is [PHYSICS.md](https://github.com/sohumsuthar/liquid-glass/blob/main/PHYSICS.md) of sohumsuthar/liquid-glass. `GlassStyle.bend` sets the largest shift as a share of the bezel.

In corners all normals point at one centre. The normal uses a radius of at least the bezel, and the shift stays below half of that radius, so the picture never collapses there.

### Prism

Each colour has its own refractive index. Over a moving background (`LocalGlassPrism`: Matrix, rain, snow, stars) the picture is read for seven colours of the spectrum, with the weights of Kyant0/AndroidLiquidGlass, and the spread is exaggerated so that it can be seen. A gradient or a photo is bent without colours. The effect applies to the whole picture: with rain over a photo, the photo is split as well. The navigation lens always has a prism, because it passes over icons and labels.

After that the shader lets a share of the light through (`GlassStyle.light`), mixes in a faint tint, and adds a thin rim, brightest at the upper left with a fainter answer at the lower right, and a glow under the finger.

`Regular`, `Bar`, `Card` and `Control` are clear. `Sheet` (dialogs, sheets, messages) has a light frost, because it lies on top of other text. `Clear` is the moving lens.

A `RenderEffect` copies the shader's uniforms when it is created. Changing them afterwards has no effect, so `GlassEffects` creates a new effect for each change and reuses the compiled shader.

## Navigation

The gestures follow GlassLens from [bilalgursen/liquid-glass](https://github.com/bilalgursen/liquid-glass): a tap sends the lens to the new tab; holding a tab for 100 ms or dragging more than 4 dp opens it under the finger; release selects the tab below it. Springs (omega / zeta): press 16/0.6, slide 14/0.75, drag 40/0.999. The lens swells by 12% in width and 35% in height.

While it moves, it also stretches with its speed: up to 45% longer and 26% flatter, through a loose 24/0.5 spring. `navStretch` keeps that below its limit at any speed. Pulled past the first or last tab, the lens gives way by at most 12 dp (`navRubber`).

The springs run in one loop that sleeps at rest and is woken through a conflated channel, so a movement that arrives in the frame where the loop settles is not lost. With system animations off, the highlight jumps.

## Fallbacks

| Condition | Rendering |
| --- | --- |
| Android 13+ | bend, prism, tint, rim |
| Android 12 | blur, tint, rim |
| Android 8–11, video background, battery saver, high-contrast text | almost opaque surface with the same rim |

## Attribution

GlassLens behaviour, timing and spring values: Copyright (c) 2026 Bilal Abdullah Gürşen, MIT License (`app/src/main/assets/licenses/liquid-glass.txt`). Other credits are in `THIRD_PARTY_NOTICES.md`.
