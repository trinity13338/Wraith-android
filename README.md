# Wraith for Android

Android VPN client for VLESS / VMess / Trojan / Shadowsocks / Hysteria2 / WireGuard on the **Xray** core. Written in Kotlin with Jetpack Compose. It imports Happ- and v2rayNG-style subscriptions and full Xray JSON, including multi-server configs with balancers (`leastPing` + `observatory`).

> Русский: Wraith — Android-клиент для VLESS/VMess/Trojan/SS/Hysteria2/WireGuard на ядре Xray, на Kotlin и Jetpack Compose. Понимает подписки, полный Xray JSON и авто-конфиги с балансировщиками. Статистика считается только на телефоне и никуда не отправляется.

<p>
<img src="docs/screens/home-connected.png" width="200">
<img src="docs/screens/home-photo.png" width="200">
<img src="docs/screens/servers.png" width="200">
<img src="docs/screens/stats.png" width="200">
</p>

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
  - **Liquid Glass.** Cards, chips, buttons, the connect control, the floating bar, settings groups and the Servers and Stats screens sample the live backdrop through a Compose graphics layer. Android 13+ bends it with an AGSL lens (Snell squircle, Fresnel rim and light chromatic dispersion); Android 12L falls back to blur only; older versions keep a translucent tint and rim. Pressable controls clear most of their tint and dark glass face while held, add a soft glow at the touch point, brighten the rim and swell with a spring; release springs back. The bottom navigation follows the GlassLens interaction model from bilalgursen/liquid-glass: every tab shows an icon and label, the selected tab rests on a dark pill, and a quick tap or selection change sends a clear glass lens across the bar, swelling by 12% in width and 35% in height while travelling before it frosts into the new pill. Pressing the selected tab opens the lens in place immediately; holding another tab for 100 ms (or dragging more than 4 dp) grows clear glass under the press, which follows a drag and selects the tab under it on release. The lens uses the reference 16/0.6 press, 14/0.75 slide and 40/0.999 drag springs and a 6% travel threshold. Labels, the tab-under-lens highlight, boundary haptics, the separate settings button and press feedback on other glass controls remain. The glass and spring loops run on the display's frame clock, up to the display's maximum refresh rate (see the 120 Hz note above). Dialogs, bottom sheets and text fields get the glass tint and rim without cross-window refraction. Video backgrounds keep the legacy surface because a TextureView is not part of the Compose layer.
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
