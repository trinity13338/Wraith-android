# Wraith for Android

Android VPN client for VLESS / VMess / Trojan / Shadowsocks / Hysteria2 / WireGuard on the **Xray** core. Written in Kotlin with Jetpack Compose. It imports Happ- and v2rayNG-style subscriptions and full Xray JSON, including multi-server configs with balancers (`leastPing` + `observatory`).

> Русский: Wraith — Android-клиент для VLESS/VMess/Trojan/SS/Hysteria2/WireGuard на ядре Xray, на Kotlin и Jetpack Compose. Понимает подписки, полный Xray JSON и авто-конфиги с балансировщиками. Статистика считается только на телефоне и никуда не отправляется.

<p>
<img src="docs/screens/home-connected.png" width="200">
<img src="docs/screens/settings.png" width="200">
<img src="docs/screens/servers.png" width="200">
<img src="docs/screens/stats.png" width="200">
</p>

## Wraith 0.15.3 — чистое стекло, призма и быстрое подключение / clear glass, a prism and a faster start

- **Clear glass.** Server rows, cards, buttons and the bottom bar are no longer frosted. The picture behind them is sharp and bends at the rim by Snell's law. Only dialogs, sheets and messages keep a light frost.
- **A prism at the rim.** Matrix glyphs, rain, snow and stars split into colours when they cross the edge of a glass surface. A gradient or a photo is bent without a rainbow.
- **The connect button answers at once.** Wraith used to show nothing until the Xray process had started. That process is now kept ready while the app is open, so connecting itself is faster too.

## Wraith 0.15.2 — стекло везде / glass everywhere

- **Every surface is Liquid Glass again.** Server rows, cards, settings, search, buttons, dialogs and sheets are transparent and refract what is behind them.
- **Clean refraction at edges and corners.** The picture stretches towards the outline and never folds into mirrored pieces, also in tight corners and in the moving lens.

## Wraith 0.15.1 — линза навигации / navigation lens

- **The lens no longer freezes.** Dragging past the end of the bar could stop its animation until the app was restarted.
- **It stretches with speed.** The faster you drag, the longer and flatter the lens gets, up to a limit. Past the last tab it gives way a little and springs back.
- The lens is centred on the bar again, and the coloured spot at its top edge is gone.

## Wraith 0.15.0 — новое стекло / Liquid Glass, redone

- **Glass where it belongs.** The floating navigation, toolbar buttons, the connect control, home chips and messages are Liquid Glass. Cards, server rows, fields, dialogs and sheets are now opaque, so text no longer sits on a moving background.
- **The navigation refracts the page.** Lists that scroll under the bar show through it and bend at its rim; before, the glass saw only the wallpaper. The moving lens also bends the icons and labels below it.
- **A new lens shader.** The picture bends along the real outline of the control, with an uneven rim lit from the upper left. Corners with different radii are now handled, and press feedback reaches the shader.
- **Calmer colour and better contrast.** One accent per bar, lighter secondary text, 44 dp touch targets.
- **Fallbacks.** With battery saver or high-contrast text on, over a video and before Android 12, the glass becomes an almost opaque surface.
- **Fix for Android 8–12.** The navigation called a method that is public only since Android 13.

## Wraith 0.14.1 — исправление навигации / navigation fix

- The bottom navigation no longer swallows the tap that returns from Settings to the already-selected tab. Clean taps and holds stay native clickable targets, tabs remain clickable while the lens travels, and a cancelled gesture closes the lens instead of leaving it stuck.

## Wraith 0.14.0 — большое обновление / big update

This is a major release:

- **Liquid Glass throughout.** Cards, chips, buttons, the connect control, the floating navigation, settings groups and the Servers and Stats screens sample the live backdrop through a Compose graphics layer. Android 13+ bends it with an AGSL lens (Snell squircle, Fresnel rim and light chromatic dispersion); Android 12L falls back to blur only; older versions keep a translucent tint and rim.
- **Interactive press glass.** Pressable glass controls clear their tint and dark glass face while held, add a soft glow under the finger, brighten the rim and swell with a spring; release springs back.
- **GlassLens bottom navigation.** Every tab has an icon and label, the selected tab rests on a dark pill, and quick taps send a clear glass lens across the bar. Holding the selected tab opens the lens in place; holding another for 100 ms or dragging it grows clear glass under the press, which follows the finger and selects the tab under it on release.
- **Native refresh-rate animations up to 120 Hz.** The Liquid Glass and spring loops run on the display's frame clock with no FPS cap. On Android 15+ Wraith disables adaptive-refresh power balancing for its window, requests the display's maximum supported frame rate on the window and decor view, and re-applies that on resume and display changes. Earlier Android keeps the preferred-refresh-rate request.
- **Matrix refresh-rate fix.** The Matrix background stays in sync with the display refresh rate (the 0.13.14 fix is included in this release).

Details: [Liquid Glass](docs/liquid-glass.md).

## Features

- **Xray only.** The tunnel runs in an isolated `:xray` process (libXray); latency probes run in a separate `:xray_probe` process.
- **Any Xray transport.** Share links are handed to Xray as they are, so XHTTP, VLESS encryption, gRPC, WS, HTTPUpgrade and Reality all import. Only protocols Xray cannot dial (TUIC, AnyTLS, SSH, Hysteria v1) are refused.
- **Interface.**
  - In **Settings → Background, colours and greeting**, choose a live gradient, Space, Matrix, rain, snow, a photo or a video. Space shows tiny stars on black. They drift slowly when idle and accelerate in a new direction on each connection. Matrix draws falling glyphs in the chosen accent colour on black; the screen stays empty until a connection starts the stream. Every column's trail leaves the bottom before it wraps, and all animated backgrounds run on the display's frame clock at its refresh rate. Rain and snow also appear only while connected.
  - Pick a local video supported by Android (try H.264 in MP4). Wraith keeps a private copy, loops it silently, crops it to fill the screen and stops playback when the app leaves the foreground. Adjust dimming or switch back to your saved photo at any time.
  - Accent colours: presets, the colour of your photo, or Material You.
  - A greeting, live stats in a fixed grid (time, exit IP, delay through the tunnel, speed), a connect button with packets running through it at the speed of the traffic, and a floating tab bar.
  - **Liquid Glass** on every surface: the navigation, server rows, cards, buttons, search, dialogs and sheets. Android 13+ bends the live picture behind them with an AGSL lens, Android 12 blurs it, older versions get an almost opaque surface. Hold a tab, or drag across the bar, to move a clear lens over the tabs. See [Liquid Glass](docs/liquid-glass.md).
- **Statistics that stay on the phone.** Live speed chart, this session, and daily totals for the last 14 days in `files/traffic.json`. Nothing is uploaded.
- **Wraith uses its own tunnel.** With the VPN on, subscription updates, update checks and the exit-IP lookup go through the tunnel. Latency probes deliberately go straight to the server over the real network.
- **Latency checks.** TCP, ICMP (unprivileged ping socket), or a real HTTP GET/HEAD through each server in a short-lived Xray instance. No VPN needed.
- **Subscriptions.** Usage and expiry, announcements, update interval, QR / clipboard / file import, share links and QR export.
- **Routing.** Domain / IP / geosite / geoip rules, provider profiles (`happ://routing/`), per-app split tunnelling, LAN bypass, QUIC blocking, IPv4/IPv6 choice, MTU, fragmentation, noise, mux.
- **Privacy and hardening.**
  - No analytics or telemetry. Updates come from GitHub Releases; the check sends only `User-Agent: Wraith/<version>/Android`.
  - Settings are stored encrypted with the Android Keystore. Cloud backup and device transfer are off.
  - The core opens no metrics or API listener. Traffic is read from the kernel's per-app counters.
  - The local SOCKS5/HTTP proxy is off by default. When it is on, it **always** requires a generated login and password, including on 127.0.0.1. Probe inlets also use a per-batch password.
  - A `wraith://` link from a web page cannot silently turn the VPN off.
  - Provider configs cannot open their own API listeners or write log files.
- Quick Settings tile, boot start, `wraith://connect` / `disconnect` / `toggle` automation links (Happ-compatible `happ://` too).

## Windows and Linux

- **[Wraith-windows](https://github.com/trinity13338/Wraith-windows)**
- **[Wraith-linux](https://github.com/trinity13338/Wraith-linux)**

## Building

Requirements: JDK 17+, Android SDK 35 (build-tools 35.0.0). Gradle 8.10.2 comes with the wrapper.

1. Put `libXray.aar` (libXray v26.9.30, MIT) in `app/libs/`. It is inside `libxray-android.zip` from the [official releases](https://github.com/XTLS/libXray/releases). It is not committed because of its size.
2. Write `sdk.dir=<path to Android SDK>` into `local.properties`.
3. Build:

   ```sh
   ./gradlew assembleRelease
   ```

   Then sign the APK with your own key.

### Updates

The app checks the latest GitHub release of `trinity13338/Wraith-android` (`UpdateChecker.REPO`). It installs the release APK only if the SHA-256 digest GitHub reports for the asset matches. Downloads may only reach GitHub hosts. Forks should change `REPO`.

### Upgrading from 0.12

0.13 is a rewrite in Kotlin. Data from 0.12 is migrated on first start:

- Servers, subscriptions, rules and settings are kept.
- sing-box-only leftovers (full sing-box JSON profiles, `rule_set` / `package_name` rules, sing-box mux and fragment options) are removed and listed in the log.
- A local proxy that was running without a password gets generated credentials.

## License

Wraith is licensed under **GPL-3.0-or-later** (see [LICENSE](LICENSE)). Third-party components:

- Xray-core (MPL-2.0)
- libXray (MIT)
- ZXing / zxing-android-embedded (Apache-2.0)
- Kotlin, Jetpack Compose and AndroidX (Apache-2.0)
- flag-icons (MIT)
- geoip/geosite data from the v2fly projects

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Wraith is a client only. No servers are bundled, and no conversion service is used.
