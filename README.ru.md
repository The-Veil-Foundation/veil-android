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
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/assets/screenshot-dark.ru.png">
    <source media="(prefers-color-scheme: light)" srcset=".github/assets/screenshot-light.ru.png">
    <img src=".github/assets/screenshot-dark.ru.png" width="320" alt="Veil для Android">
  </picture>
</p>

---

Veil для Android — клиент на Kotlin Multiplatform и Jetpack Compose на базе единого Rust-ядра
**[veil-core](https://github.com/The-Veil-Foundation/veil-core)** (на основе [yzewe/ryNet](https://github.com/yzewe/ryNet)).
Он приносит на смартфоны, планшеты и Android TV чистый интерфейс Material 3 Expressive:
профили подписок, подключение в одно нажатие, раздельный туннель по приложениям и маршрутизация
по доменам и IP — без трекеров и зависимости от Google Play Services.

> **Дисклеймер.** Veil — клиент прокси-протоколов, предназначенный для приватности, разработки
> и законного обхода цензуры. Соблюдение применимых к вам законов и пользовательских соглашений
> остаётся вашей ответственностью. Встроенное ядро — стороннее ПО под собственной лицензией.

## Установка

Скачайте APK из [последнего релиза](https://github.com/The-Veil-Foundation/veil-android/releases/latest):

| Файл | Архитектура |
| --- | --- |
| `veil-<версия>-arm64-v8a.apk` | Современные смартфоны, планшеты и большинство приставок Android TV (рекомендуется) |
| `veil-<версия>-armeabi-v7a.apk` | 32-битные ARMv7 смартфоны и старые приставки Android TV |
| `veil-<версия>-x86_64.apk` | Эмуляторы и x86-устройства |

Разрешите установку из неизвестных источников при запросе системы. Требуется Android 7.0 (API 24)
или новее. Встроенная проверка обновлений — в **Настройки → Проверить обновления**.

## Возможности

### Протоколы

Один Rust-движок (**[veil-core](https://github.com/The-Veil-Foundation/veil-core)**) нативно
поддерживает все протоколы: **VLESS** (REALITY, TLS, Vision, постквантовое шифрование, XHTTP,
gRPC, WebSocket, HTTPUpgrade), **VMess AEAD**, **Trojan**, **Shadowsocks** (AEAD и 2022),
**Hysteria2**, **TUIC v5**, **AnyTLS**, **WireGuard**, **SOCKS** и **HTTP/HTTPS**.

### Маршрутизация и раздельный туннель

Пресеты **Global**, **Bypass LAN**, **Bypass Russia** и **Custom**, плюс упорядоченный редактор
правил (`domain:`, `geosite:`, `keyword:`, `regexp:`, `geoip:`) с загрузкой баз `geosite.dat` /
`geoip.dat` по требованию и community-списками. **Раздельный туннель по приложениям** позволяет
пропускать через VPN все приложения, всё кроме выбранных или только выбранные.

### Безопасность и приватность

- **Без телеметрии и Google Play Services.** Сканер QR работает локально через Camera2 + ZXing,
  обновления скачиваются напрямую из GitHub Releases.
- **Спуфер и контроль HWID.** Переключение User-Agent (`Happ` / `Veil` / свой) и управление или
  перегенерация идентификатора устройства для подписок.
- **Безопасные логи и диагностика.** Вкладки логов приложения, туннеля и ядра автоматически
  маскируют ключи, URL, хосты и IP-адреса при просмотре и копировании.
- **Зафиксированное ядро.** Gradle скачивает зафиксированные библиотеки `veil-core` для всех ABI
  и проверяет контрольные суммы SHA-256.

### Остальное

- **Подписки** — обычные ссылки, base64-списки, Xray JSON-конфиги, Mihomo / Clash YAML,
  `happ://` и `incy://`. Читаются заголовки `Subscription-Userinfo`, `Profile-Title`, `Announce`,
  `Support-Url` и `Profile-Web-Page-Url`.
- **QR и перенос на ТВ** — сканирование камерой, импорт QR из файла изображения и перенос
  подписок с телефона на Android TV по локальной сети.
- **Статистика и проверки** — график трафика за 7 дней, живые счётчики скорости, проверка потерь
  пакетов, TCP / ICMP / HTTP пинг и спидтест.
- **Material 3 Expressive** — пружинные анимации, 7 цветовых тем (включая Material You и Pitch
  Black), 4 сменные иконки приложения и полная навигация с пульта Android TV.
- **Управление туннелем** — пауза/возобновление без сброса сессии, автопереподключение, IPv6,
  настройка MTU, FakeDNS, TLS-фрагментация (`finalmask`) и раздача интернета (прокси или Shizuku).
- **12 языков** — Русский, English, 中文, Español, हिन्दी, العربية (RTL), Français, Português,
  Deutsch, 日本語, Bahasa Indonesia, Türkçe.

## Как пользоваться

1. **Добавьте серверы** — вставьте URL подписки или ссылки `vless://` / `vmess://` / `trojan://` /
   `ss://` / `hysteria2://` / `tuic://` / `anytls://` / `wireguard://`, импортируйте файл конфига
   или отсканируйте QR-код.
2. **Подключитесь** — выберите сервер и нажмите кнопку питания (или плитку в шторке быстрых
   настроек).
3. **Настройте маршруты** — откройте вкладку **Маршрут** для выбора пресета, раздельного туннеля
   по приложениям или своих правил по доменам и IP.
4. **Статистика и диагностика** — смотрите трафик за 7 дней и потери пакетов в **Статистике**, а
   логи и спуфер — в **Настройках**.

## Как это устроено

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

`VeilVpnService` передаёт файловый дескриптор TUN в `veil-core` через JNI и защищает исходящие
сокеты через `VpnService.protect`, исключая сам пакет Veil из туннеля во избежание петель
маршрутизации.

## Сборка из исходников

Требуются JDK 21 и Android SDK 36.

```bash
git clone https://github.com/The-Veil-Foundation/veil-android.git && cd veil-android

./gradlew :composeApp:assembleDebug
```

Gradle автоматически скачивает зафиксированные библиотеки `veil-core` для `arm64-v8a`,
`armeabi-v7a` и `x86_64` и проверяет их SHA-256.

```bash
./gradlew :composeApp:desktopTest
./gradlew :composeApp:assembleRelease -PabiSplits
```

Для подписанных релизных APK задайте переменные окружения `VEIL_KEYSTORE`,
`VEIL_KEYSTORE_PASSWORD`, `VEIL_KEY_ALIAS` и `VEIL_KEY_PASSWORD`.

## Другие платформы

- **macOS** — [veil-macos](https://github.com/The-Veil-Foundation/veil-macos), нативный клиент на
  SwiftUI с режимами системного прокси и TUN.
- **iOS / iPadOS** — [veil-ios](https://github.com/The-Veil-Foundation/veil-ios), нативный клиент
  на SwiftUI для iPhone и iPad.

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

## Благодарности

- [The-Veil-Foundation/veil-core](https://github.com/The-Veil-Foundation/veil-core) (на базе [yzewe/ryNet](https://github.com/yzewe/ryNet)) — единое Rust-ядро прокси и TUN
- Базы правил: [Loyalsoldier/v2ray-rules-dat](https://github.com/Loyalsoldier/v2ray-rules-dat),
  [runetfreedom/russia-v2ray-rules-dat](https://github.com/runetfreedom/russia-v2ray-rules-dat),
  [v2fly](https://github.com/v2fly)
- [ZXing](https://github.com/zxing/zxing) — офлайн-распознавание QR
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

Copyright (C) 2026 Daniil Shashimov.

Veil для Android — свободное ПО под лицензией **GNU Affero General Public License v3.0**, см.
[LICENSE](LICENSE). Встроенная библиотека [veil-core](https://github.com/The-Veil-Foundation/veil-core)
(на базе [yzewe/ryNet](https://github.com/yzewe/ryNet)) распространяется под **GPL-3.0-or-later**.
