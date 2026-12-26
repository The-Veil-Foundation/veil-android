<p align="center">
  <img src=".github/assets/logo.png" width="128" height="128" alt="Veil">
</p>

<h1 align="center">Veil for Android</h1>

<p align="center">
  A fast, native VPN client for Android and Android TV.<br>
  Free and open source.
</p>

<p align="center">
  <a href="https://veil.faustyu.xyz">Website</a> ·
  <a href="https://github.com/The-Veil-Foundation/veil-macos">macOS</a> ·
  <a href="https://github.com/The-Veil-Foundation/veil-ios">iOS</a> ·
  <a href="https://github.com/The-Veil-Foundation/veil-android/releases">Download</a> ·
  <a href="https://github.com/The-Veil-Foundation/veil-android/issues">Issues</a>
</p>

<p align="center">
  <a href="https://github.com/The-Veil-Foundation/veil-android/releases/latest"><img src="https://img.shields.io/github/v/release/The-Veil-Foundation/veil-android?include_prereleases" alt="Release"></a>
  <a href="https://www.gnu.org/licenses/agpl-3.0"><img src="https://img.shields.io/badge/License-AGPL_v3-blue.svg" alt="License: AGPL v3"></a>
  <a href="https://github.com/The-Veil-Foundation/veil-android/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/The-Veil-Foundation/veil-android/ci.yml?branch=main&label=build" alt="Build"></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 7.0+">
  <img src="https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin Multiplatform">
  <img src="https://img.shields.io/badge/core-veil--core-orange" alt="veil-core">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/assets/screenshot-dark.png">
    <source media="(prefers-color-scheme: light)" srcset=".github/assets/screenshot-light.png">
    <img src=".github/assets/screenshot-dark.png" width="320" alt="Veil for Android">
  </picture>
</p>

---

Veil for Android is a Kotlin Multiplatform + Jetpack Compose client powered by **[veil-core](https://github.com/The-Veil-Foundation/veil-core)**
(a unified Rust proxy & TUN engine based on [yzewe/ryNet](https://github.com/yzewe/ryNet)).
It brings a clean Material 3 Expressive experience to Android phones, tablets, and Android TV:
subscription profiles, one-tap connect, per-app split tunneling, and domain/IP routing — with
zero trackers and no Google Play Services dependency.

> **Disclaimer.** Veil is a client for proxy protocols intended for privacy, development,
> and lawful circumvention of censorship. You are responsible for complying with the laws
> and terms of service that apply to you. The bundled core is third-party software under
> its own licence.

## Install

Download an APK from the [latest release](https://github.com/The-Veil-Foundation/veil-android/releases/latest):

| File | Architecture |
| --- | --- |
| `veil-<version>-arm64-v8a.apk` | Modern Android phones, tablets, and most TV boxes (recommended) |
| `veil-<version>-armeabi-v7a.apk` | 32-bit ARMv7 phones and older Android TV boxes |
| `veil-<version>-x86_64.apk` | Emulators and x86 devices |

Allow installing from unknown sources when Android asks. Requires Android 7.0 (API 24) or later.
In-app updates are available under **Settings → Check for updates**.

## Features

### Protocols

A single Rust engine (**[veil-core](https://github.com/The-Veil-Foundation/veil-core)**) handles
all protocols natively: **VLESS** (REALITY, TLS, Vision, post-quantum encryption, XHTTP, gRPC,
WebSocket, HTTPUpgrade), **VMess AEAD**, **Trojan**, **Shadowsocks** (AEAD & 2022), **Hysteria2**,
**TUIC v5**, **AnyTLS**, **WireGuard**, **SOCKS**, and **HTTP/HTTPS**.

### Routing & split tunneling

Presets for **Global**, **Bypass LAN**, **Bypass Russia**, and **Custom**, plus an ordered rule
editor (`domain:`, `geosite:`, `keyword:`, `regexp:`, `geoip:`) with on-demand `geosite.dat` /
`geoip.dat` databases and community rule lists. Per-app **split tunneling** lets you route all
apps, exclude selected apps, or tunnel only selected apps.

### Security & privacy

- **No telemetry, no Google Play Services.** QR scanning uses Camera2 + ZXing locally; updates
  come directly from GitHub Releases.
- **Spoofer & HWID control.** Switch User-Agent (`Happ` / `Veil` / custom) and manage or
  regenerate your device ID per subscription.
- **Safe diagnostics & logs.** App, Tunnel, and Core log views mask credentials, URLs, hosts,
  and IP addresses automatically when viewing or copying.
- **Pinned core.** Gradle downloads pinned `veil-core` native libraries for all ABIs and verifies
  their SHA-256 checksums.

### Everything else

- **Subscriptions** — supports plain links, base64 lists, Xray JSON configs, Mihomo / Clash YAML,
  `happ://`, and `incy://`. Reads `Subscription-Userinfo`, `Profile-Title`, `Announce`,
  `Support-Url`, and `Profile-Web-Page-Url`.
- **QR & TV transfer** — scan QR codes with the camera, import QR from image files, or transfer
  subscriptions from phone to Android TV over LAN.
- **Live stats & probes** — 7-day traffic chart, real-time speed counters, packet-loss checks,
  TCP / ICMP / HTTP latency testing, and speedtest.
- **Material 3 Expressive** — spring motion, 7 color themes (including Material You and Pitch
  Black), 4 switchable app icons, and full Android TV D-pad navigation.
- **Tunnel controls** — pause/resume without dropping the session, auto-reconnect, IPv6, custom
  MTU, FakeDNS, TLS fragmentation (`finalmask`), and internet sharing (local proxy or Shizuku).
- **12 languages** — English, Русский, 中文, Español, हिन्दी, العربية (RTL), Français, Português,
  Deutsch, 日本語, Bahasa Indonesia, Türkçe.

## Usage

1. **Add servers** — paste a subscription URL or `vless://` / `vmess://` / `trojan://` / `ss://` /
   `hysteria2://` / `tuic://` / `anytls://` / `wireguard://` link, import a config file, or scan a
   QR code.
2. **Connect** — pick a server and tap the power button (or use the Quick Settings tile).
3. **Route** — open the **Routing** tab to switch presets, configure per-app split tunneling, or
   add custom domain/IP rules.
4. **Stats & tools** — check 7-day traffic and live packet loss in **Stats**, or inspect logs and
   spoofer settings in **Settings**.

## How it works

```
Android apps ──► Android routing ──► TUN (VpnService.establish())
                                        │ fd
                                        ▼
                               veil-core userspace TUN
                                        │ rules, sniffing, DNS
                                        ▼
   VLESS / VMess / Trojan / SS / WireGuard / Hysteria2 / TUIC / AnyTLS
                                        │
                                        ▼
                                      server
```

`VeilVpnService` passes the TUN file descriptor to `veil-core` via JNI and protects outgoing
sockets through `VpnService.protect`, while excluding Veil's own package from the tunnel to avoid
routing loops.

## Build from source

Requires JDK 21 and Android SDK 36.

```bash
git clone https://github.com/The-Veil-Foundation/veil-android.git && cd veil-android

./gradlew :composeApp:assembleDebug
```

Gradle downloads pinned `veil-core` libraries for `arm64-v8a`, `armeabi-v7a`, and `x86_64` and
verifies SHA-256 automatically.

```bash
./gradlew :composeApp:desktopTest
./gradlew :composeApp:assembleRelease -PabiSplits
```

For signed release APKs, provide `VEIL_KEYSTORE`, `VEIL_KEYSTORE_PASSWORD`, `VEIL_KEY_ALIAS`, and
`VEIL_KEY_PASSWORD` environment variables.

## Other platforms

- **macOS** — [veil-macos](https://github.com/The-Veil-Foundation/veil-macos), a native SwiftUI
  client with System Proxy and TUN modes.
- **iOS / iPadOS** — [veil-ios](https://github.com/The-Veil-Foundation/veil-ios), native SwiftUI
  client for iPhone and iPad.

## Project layout

```
composeApp/src/
  commonMain/kotlin/dev/local/veil/
    core/        ProxyConfig, LinkParser, TunnelProfile, AppSettings
    platform/    AppContainer, VpnController, LogProvider, UpdateService
    ui/          App, screens, components, theme, motion
  androidMain/   MainActivity, VeilVpnService, VeilCore, AndroidUpdateService
  commonTest/    parser and config builder tests
Scripts/         core download and APK packaging scripts
```

## Acknowledgements

- [The-Veil-Foundation/veil-core](https://github.com/The-Veil-Foundation/veil-core) (based on [yzewe/ryNet](https://github.com/yzewe/ryNet)) — unified Rust proxy & TUN engine
- Rule databases: [Loyalsoldier/v2ray-rules-dat](https://github.com/Loyalsoldier/v2ray-rules-dat),
  [runetfreedom/russia-v2ray-rules-dat](https://github.com/runetfreedom/russia-v2ray-rules-dat),
  [v2fly](https://github.com/v2fly)
- [ZXing](https://github.com/zxing/zxing) — offline QR decoding
- [JetBrains Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) — UI framework

## Star History

<a href="https://star-history.com/#The-Veil-Foundation/veil-android&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date&theme=dark">
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date">
    <img alt="Star History Chart" src="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date">
  </picture>
</a>

## License

Copyright (C) 2026 Daniil Shashimov.

Veil for Android is free software, licensed under the **GNU Affero General Public License v3.0** —
see [LICENSE](LICENSE). The bundled [veil-core](https://github.com/The-Veil-Foundation/veil-core)
library (based on [yzewe/ryNet](https://github.com/yzewe/ryNet)) is licensed under
**GPL-3.0-or-later**.
