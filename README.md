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
  <img src=".github/assets/screenshot-dark.png" width="280" alt="Veil for Android (Dark)">
  &nbsp;&nbsp;
  <img src=".github/assets/screenshot-light.png" width="280" alt="Veil for Android (Light)">
</p>

---

Veil for Android is a native Kotlin Multiplatform + Jetpack Compose client powered by **[veil-core](https://github.com/The-Veil-Foundation/veil-core)** (a single Rust proxy & TUN engine based on [yzewe/ryNet](https://github.com/yzewe/ryNet)). It brings a Material 3 Expressive experience to phones, tablets, and Android TV — with subscription profiles, split routing, real-time traffic stats, and zero proprietary dependencies.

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

Requires Android 7.0 (API 24) or later. In-app updates are available under **Settings → Check for updates**.

## Features

### Protocols
A single Rust engine (**[veil-core](https://github.com/The-Veil-Foundation/veil-core)**) handles **VLESS** (REALITY, TLS, Vision, XHTTP, gRPC, WebSocket, HTTPUpgrade), **VMess**, **Trojan**, **Shadowsocks**, **Hysteria2**, **TUIC**, **AnyTLS**, **WireGuard**, **SOCKS**, and **HTTP/HTTPS**.

### Subscriptions & import
- **Formats** — plain share links, base64 subscription lists, Xray JSON configs, Mihomo / Clash YAML, plus `happ://` and `incy://` links.
- **Panel headers** — parses `Subscription-Userinfo` (traffic & expiry), `Profile-Title`, `Announce`, `Support-Url`, and `Profile-Web-Page-Url`.
- **Spoofer & HWID** — switchable User-Agent (`Happ` / `Veil` / custom) and device ID management.
- **QR & transfer** — built-in camera QR scanner (no Google Play Services), QR import from image files, and local-network Phone → Android TV transfer.

### Routing, DNS & network
- **Split tunneling** — route all apps, exclude selected apps, or tunnel only selected apps.
- **Routing rules & presets** — Global, Bypass LAN, Bypass Russia, and custom ordered rules with `geosite` / `geoip` databases and community lists.
- **Tunnel controls** — pause/resume without dropping the session, auto-reconnect, IPv6, custom MTU, FakeDNS, and TLS fragmentation (`finalmask`).
- **Internet sharing** — share your VPN connection over local proxy or Shizuku hotspot.

### Interface & diagnostics
- **Material 3 Expressive** — spring motion, 7 color themes (including Material You and Pitch Black), 4 switchable app icons, and full Android TV D-pad support.
- **Stats & probes** — 7-day traffic history, live upload/download counters, packet-loss checks, TCP / ICMP / HTTP latency testing, and speedtest.
- **Logs & privacy** — separate App, Tunnel, and Core log views with automatic secret masking.
- **12 languages** — English, Русский, 中文, Español, हिन्दी, العربية (RTL), Français, Português, Deutsch, 日本語, Bahasa Indonesia, Türkçe.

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

The VPN service passes the TUN file descriptor to `veil-core` via JNI and protects outgoing sockets through `VpnService.protect`, while excluding the Veil package itself to prevent routing loops.

## Build from source

Requires JDK 21 and Android SDK 36.

```bash
git clone https://github.com/The-Veil-Foundation/veil-android.git && cd veil-android

./gradlew :composeApp:assembleDebug
```

Gradle automatically downloads pinned `veil-core` libraries for all ABIs and verifies their SHA-256 checksums.

```bash
./gradlew :composeApp:desktopTest
./gradlew :composeApp:assembleRelease -PabiSplits
```

For signed release builds, provide `VEIL_KEYSTORE`, `VEIL_KEYSTORE_PASSWORD`, `VEIL_KEY_ALIAS`, and `VEIL_KEY_PASSWORD` environment variables.

## Project layout

```
composeApp/src/
  commonMain/kotlin/dev/local/veil/
    core/        ProxyConfig, LinkParser, TunnelProfile, AppSettings
    platform/    AppContainer, VpnController, LogProvider, UpdateService
    ui/          App, screens, components, theme, motion
  androidMain/   MainActivity, VeilVpnService, VeilCore, AndroidUpdateService
  commonTest/    parser and config builder tests
Scripts/         core download and packaging scripts
```

## Other platforms

- **macOS** — [veil-macos](https://github.com/The-Veil-Foundation/veil-macos)
- **iOS / iPadOS** — [veil-ios](https://github.com/The-Veil-Foundation/veil-ios)

## Acknowledgements

- [The-Veil-Foundation/veil-core](https://github.com/The-Veil-Foundation/veil-core) (based on [yzewe/ryNet](https://github.com/yzewe/ryNet)) — native Rust proxy & TUN engine
- [ZXing](https://github.com/zxing/zxing) — QR decoding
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

Veil for Android is free software, licensed under the **GNU Affero General Public License v3.0** — see [LICENSE](LICENSE). The bundled [veil-core](https://github.com/The-Veil-Foundation/veil-core) library (based on [yzewe/ryNet](https://github.com/yzewe/ryNet)) is licensed under **GPL-3.0-or-later**.
