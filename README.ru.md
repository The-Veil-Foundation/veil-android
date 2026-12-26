<p align="center">
  <img src=".github/assets/logo.png" width="128" height="128" alt="Veil">
</p>

<h1 align="center">Veil для Android</h1>

<p align="center">
  Быстрый нативный VPN-клиент для Android и Android TV.<br>
  Бесплатный и с открытым исходным кодом.
</p>

<p align="center">
  <a href="https://veil.faustyu.xyz">Сайт</a> ·
  <a href="https://github.com/The-Veil-Foundation/veil-macos">macOS</a> ·
  <a href="https://github.com/The-Veil-Foundation/veil-ios">iOS</a> ·
  <a href="https://github.com/The-Veil-Foundation/veil-android/releases">Скачать</a> ·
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
  <a href="CHANGELOG.md">Что нового</a>
</p>

<p align="center">
  <img src=".github/assets/screenshot-dark.ru.png" width="280" alt="Veil для Android (тёмная тема)">
  &nbsp;&nbsp;
  <img src=".github/assets/screenshot-light.ru.png" width="280" alt="Veil для Android (светлая тема)">
</p>

---

Veil для Android — нативный клиент на Kotlin Multiplatform и Jetpack Compose с ядром **[veil-core](https://github.com/The-Veil-Foundation/veil-core)** (единый Rust-движок прокси и TUN на базе [yzewe/ryNet](https://github.com/yzewe/ryNet)). Интерфейс Material 3 Expressive для смартфонов, планшетов и Android TV: подписки, раздельная маршрутизация, живая статистика трафика и никаких проприетарных зависимостей.

> **Дисклеймер.** Veil — клиент прокси-протоколов для приватности, разработки и законного
> обхода цензуры. Вы сами отвечаете за соблюдение законов и условий сервисов, которые к вам
> применимы. Встроенное ядро — стороннее ПО под собственной лицензией.

## Установка

Скачайте APK из [последнего релиза](https://github.com/The-Veil-Foundation/veil-android/releases/latest):

| Файл | Архитектура |
| --- | --- |
| `veil-<версия>-arm64-v8a.apk` | Современные смартфоны, планшеты и большинство приставок Android TV (рекомендуется) |
| `veil-<версия>-armeabi-v7a.apk` | 32-битные ARMv7 смартфоны и старые приставки Android TV |
| `veil-<версия>-x86_64.apk` | Эмуляторы и x86-устройства |

Требуется Android 7.0 (API 24) или новее. Встроенная проверка обновлений — в **Настройки → Проверить обновления**.

## Возможности

### Протоколы
Единое Rust-ядро (**[veil-core](https://github.com/The-Veil-Foundation/veil-core)**) поддерживает **VLESS** (REALITY, TLS, Vision, XHTTP, gRPC, WebSocket, HTTPUpgrade), **VMess**, **Trojan**, **Shadowsocks**, **Hysteria2**, **TUIC**, **AnyTLS**, **WireGuard**, **SOCKS** и **HTTP/HTTPS**.

### Подписки и импорт
- **Форматы** — обычные share-ссылки, base64-списки, Xray JSON-конфиги, Mihomo / Clash YAML, а также ссылки `happ://` и `incy://`.
- **Заголовки панелей** — разбор `Subscription-Userinfo` (трафик и срок действия), `Profile-Title`, `Announce`, `Support-Url` и `Profile-Web-Page-Url`.
- **Спуфер и HWID** — выбор User-Agent (`Happ` / `Veil` / свой) и управление идентификатором устройства.
- **QR и перенос** — встроенный сканер QR (без Google Play Services), импорт QR из файла и перенос подписок с телефона на Android TV по локальной сети.

### Маршрутизация, DNS и сеть
- **Раздельный туннель** — все приложения, всё кроме выбранных или только выбранные.
- **Правила и пресеты** — «Глобальный», «Обход LAN», «Обход РФ» и свой список правил с базами `geosite` / `geoip` и community-списками.
- **Управление туннелем** — пауза/возобновление без сброса сессии, автопереподключение, IPv6, настройка MTU, FakeDNS и TLS-фрагментация (`finalmask`).
- **Раздача интернета** — раздача VPN через локальный прокси или точку доступа с Shizuku.

### Интерфейс и диагностика
- **Material 3 Expressive** — пружинные анимации, 7 цветовых тем (включая Material You и Pitch Black), 4 сменные иконки приложения и полная поддержка пульта Android TV.
- **Статистика и проверки** — график трафика за 7 дней, живые счётчики скорости, проверка потерь пакетов, TCP / ICMP / HTTP пинг и спидтест.
- **Логи и приватность** — отдельные вкладки логов приложения, туннеля и ядра с автоматическим маскированием секретов.
- **12 языков** — Русский, English, 中文, Español, हिन्दी, العربية (RTL), Français, Português, Deutsch, 日本語, Bahasa Indonesia, Türkçe.

## Как это работает

```
Приложения ──► Маршрутизация Android ──► TUN (VpnService.establish())
                                            │ fd
                                            ▼
                                 TUN ядра veil-core
                                            │ правила, sniffing, DNS
                                            ▼
   VLESS / VMess / Trojan / SS / WireGuard / Hysteria2 / TUIC / AnyTLS
                                            │
                                            ▼
                                         сервер
```

VPN-сервис передаёт файловый дескриптор TUN в `veil-core` через JNI и защищает исходящие сокеты через `VpnService.protect`, исключая сам пакет Veil из туннеля во избежание петель маршрутизации.

## Сборка из исходников

Требуются JDK 21 и Android SDK 36.

```bash
git clone https://github.com/The-Veil-Foundation/veil-android.git && cd veil-android

./gradlew :composeApp:assembleDebug
```

Gradle автоматически скачивает зафиксированные библиотеки `veil-core` для всех ABI и проверяет их SHA-256.

```bash
./gradlew :composeApp:desktopTest
./gradlew :composeApp:assembleRelease -PabiSplits
```

Для подписанной релизной сборки задайте переменные окружения `VEIL_KEYSTORE`, `VEIL_KEYSTORE_PASSWORD`, `VEIL_KEY_ALIAS` и `VEIL_KEY_PASSWORD`.

## Структура проекта

```
composeApp/src/
  commonMain/kotlin/dev/local/veil/
    core/        ProxyConfig, LinkParser, TunnelProfile, AppSettings
    platform/    AppContainer, VpnController, LogProvider, UpdateService
    ui/          App, экраны, компоненты, тема, анимации
  androidMain/   MainActivity, VeilVpnService, VeilCore, AndroidUpdateService
  commonTest/    тесты парсера и сборки конфигов
Scripts/         скрипты загрузки ядра и упаковки APK
```

## Другие платформы

- **macOS** — [veil-macos](https://github.com/The-Veil-Foundation/veil-macos)
- **iOS / iPadOS** — [veil-ios](https://github.com/The-Veil-Foundation/veil-ios)

## Благодарности

- [The-Veil-Foundation/veil-core](https://github.com/The-Veil-Foundation/veil-core) (на базе [yzewe/ryNet](https://github.com/yzewe/ryNet)) — нативное Rust-ядро прокси и TUN
- [ZXing](https://github.com/zxing/zxing) — распознавание QR
- [JetBrains Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) — UI-фреймворк

## История звёзд

<a href="https://star-history.com/#The-Veil-Foundation/veil-android&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date&theme=dark">
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date">
    <img alt="Star History Chart" src="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date">
  </picture>
</a>

## Лицензия

Veil для Android — свободное ПО под **GNU Affero General Public License v3.0**, см. [LICENSE](LICENSE). Встроенная библиотека [veil-core](https://github.com/The-Veil-Foundation/veil-core) (на базе [yzewe/ryNet](https://github.com/yzewe/ryNet)) распространяется под лицензией **GPL-3.0-or-later**.
