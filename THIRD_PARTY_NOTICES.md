# Third-party notices

## Xray-core

The Android Xray engine includes Xray-core v26.9.30, distributed under the Mozilla Public License 2.0. The upstream source is available at https://github.com/XTLS/Xray-core/tree/v26.9.30 and the license text at https://github.com/XTLS/Xray-core/blob/v26.9.30/LICENSE.

## libXray

The Android binding is based on libXray v26.9.30, distributed under the MIT License. Upstream source: https://github.com/XTLS/libXray/tree/v26.9.30. The Java binding classes are extracted from its official Android release AAR and loaded in the isolated `:xray` process.

## flag-icons

Server flags come from flag-icons v7.6.0 by Panayiotis Lipiridis, MIT License (`app/src/main/assets/licenses/flag-icons.txt`), packed into `app/src/main/assets/flags.png`. Upstream: https://github.com/lipis/flag-icons.

## Liquid Glass

The shader in `ui/LiquidGlass.kt` uses:

- the backdrop-capture plumbing, the rounded-rectangle SDF structure and the seven-colour dispersion weights of [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass), Apache License 2.0, Copyright 2025 Kyant (`app/src/main/assets/licenses/android-liquid-glass.txt`). The code was changed;
- the squircle, Snell and Fresnel lens equations of [sohumsuthar/liquid-glass](https://github.com/sohumsuthar/liquid-glass), MIT License (`app/src/main/assets/licenses/sohumsuthar-liquid-glass.txt`).

## bilalgursen/liquid-glass

The bottom navigation's `GlassLens` selection behaviour in `ui/Components.kt` follows [bilalgursen/liquid-glass](https://github.com/bilalgursen/liquid-glass): the 100 ms hold, 80 ms grace, 12% width / 35% height travel swell, 6% travel threshold and the press (16/0.6), slide (14/0.75) and drag (40/0.999) spring values, together with the geometry and interaction rules for pressing, dragging and releasing the lens. The project is distributed under the MIT License; the full notice is included in `app/src/main/assets/licenses/liquid-glass.txt` (Copyright (c) 2026 Bilal Abdullah Gürşen).
