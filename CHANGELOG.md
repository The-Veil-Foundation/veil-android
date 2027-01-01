# Changelog / История изменений

All notable changes to Veil for Android are recorded here. Versions follow
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.5.9] — 2027-01-01

### Added

- **Quick ping & configurable ping engine**: added a compact `QuickPingChip` across all 4 connection styles (`Card`, `Compact`, `Bottom`, `Floating`) for one-tap active server latency checks without wiping other results, configurable per-server ping timeout (`Auto / 2s / 3s / 5s`) and concurrency (`6 / 12 / 24`) in **Settings → Tunnel network → Ping**, and live real-time sorting on Home as results arrive.
- **IP & service availability checker**: added `IpAndServicesCard` on **Stats** and `IpAndServicesSheet` from Home's `⋮` menu displaying exit IP (tap to copy), location, ISP/ASN, timezone, latency, route status (`Via VPN` / `Direct`), and availability checks for AI (`ChatGPT`, `Claude`, `Gemini`) and popular services (`Google`, `YouTube`, `Telegram`, `Instagram`, `Netflix`).
- **Floating MD3E dock & tab customization**: added `DockStyle.FLOATING` alongside classic `DockStyle.BAR` and toggles in **Settings → Appearance → Customization** for **Stats**, **Sources**, **Routing**, and **Sharing** (hidden tabs move cleanly into Home's `⋮` menu).
- **Universal multi-select**: enabled selecting servers across all subscriptions and manual sources with bulk **Share**, **Copy links**, **Favorite/Unfavorite**, and manual-only **Delete**.
- **23 redesigned vector country sceneries**: upgraded all 14 existing landscapes and added 9 new scenes (`Singapore`, `Sydney`, `Taj`, `Canada`, `Ukraine`, `Tropics`, `Rio`, `Pyramids`, `Savanna`), covering all 68 `NodeFacets` countries.

### Changed

- **Package & namespace migration to `org.veil`**: renamed the internal package and Android namespace from `dev.local.veil` to `org.veil` while preserving `applicationId = "org.veil.app"`, launcher icon aliases, home-screen widget, and Quick Settings tile component names for seamless in-place upgrades.

### Fixed

- **Scoped Home subscription refresh**: pull-to-refresh and Home's `⋮` menu now refresh only the currently selected subscription tab (**All** refreshes all subscriptions; **Manual** hides refresh and disables pull-to-refresh).
- **Block `0.0.0.0` / placeholder connections**: guarded selection, auto-selection, `connect()`, `checkConnection()`, groups/balancers, chains, Quick Settings tile, and widget against `0.0.0.0` and placeholder info entries (tapping them opens the info sheet instead).

## [0.5.8] — 2026-12-31

### Added

- **Persistent server sorting & ping cache**: added permanent **Server sorting** (`Source` / `By ping`) in View & filters and Ping settings, and persisted ping results (including timeouts) across app restarts in `pings.json`.
- **Warm keep-alive proxy ping**: added **Measure on warm connection** (`ProxyWarm` / keep-alive double-request probe) in Ping settings and View & filters.
- **Home source tabs & connection styles**: added a top horizontal subscription tabs bar with a quick-jump dropdown menu when 3+ sources exist, plus 4 connection control styles (**Card**, **Compact**, **Bottom**, **Floating**) in Appearance and View & filters.
- **Drag-to-reorder subscriptions**: added long-press drag reordering and compact up/down controls directly in the Sources list (preserving pinned vs unpinned buckets), enabled the **Sources** dock tab by default, and added per-source ping and **Source settings** shortcuts from the Home `⋮` menu.

### Changed

- **Full-app UI cleanup (`deslop-ui`)**: removed nested modals across Routing, DNS, Groups, Add, Rename, and Server details; standardized bottom sheets with `imePadding`; streamlined Logs (2-row header with source chips and level menu), Split tunneling, Stats, Settings, QR scanner, and Sharing screens; replaced perpetual idle spins, middot joins, and layout-shifting selection styles; pruned 365 unused legacy keys across all 10 translation tables and updated active strings.

### Fixed

- **Auto-reconnect after another VPN**: `VeilVpnService.onRevoke()` now honors `autoReconnect`, watches for the other VPN to disconnect (with debounce and manual-disconnect detection), calls `VpnService.prepare()` before reopening TUN, and refreshes core network pools on offline recovery.
- **Collapsed groups & Home filters**: persisted `collapsedGroups` in settings and lifted Home filters to `VeilState` so collapsed subscriptions no longer expand when switching tabs or restarting.

## [0.5.7] — 2026-12-30

### Changed

- Updated bundled `veil-core` to **v0.2.9** (Yggdrasil outbound and `yggdrasil-proto`/`petrified` dependencies removed, refreshed `THIRD_PARTY_LICENSES.txt`).

## [0.5.6] — 2026-12-29

### Added

- **Privacy-preserving update check pings**: ported `UpdatePingTracker` from macOS so non-F-Droid builds send anonymous UTC calendar period flags (`X-Veil-Ping: d,w,m`) only to the `veil-updates.faustyu.xyz` update proxy — enabling aggregate DAU/WAU/MAU counters with zero device IDs or IP tracking. Completely disabled on `-Pfdroid` builds (`SELF_UPDATE_ENABLED = false`).

## [0.5.5] — 2026-12-28

### Added

- **Smart subscription auto-refresh & tunnel routing**: background subscription refreshes now run silently without blocking the UI or showing error banners, apply a 30-minute per-URL cooldown on failures (reset on Wi-Fi/VPN reconnect), skip double timeouts on Happ→Veil transport fallback, add an optional **Wi-Fi only** toggle (`off` by default), and route subscription fetches through the active VPN tunnel's local loopback proxy (including TUN mode via updated `veil-core`).
- **Sources screen macOS parity**: removed the legacy switcher filter sheet, routed `⋯ → Sources` directly to the full Sources screen, restored the **Sources in the dock** toggle in Customization, and added **Request as** (`Auto / Xray / sing-box / Custom`), 3-state HWID (`Default / On / Off`), per-subscription auto-update, panel-declared groups, fastest-node autogroup creation, and direct node inspection/editing.
- **Redesigned Multi-hop & Routing UX**: moved **Server chain (Multi-hop)** and **Split tunnel** shortcut to the Routing tab with a live visual `Device → Entry → Exit` diagram, replaced the old `AlertDialog` with a searchable `ChainEntrySheet` grouped by subscription, and added `RouteChainCard` on the main Servers screen when chaining is active.
- **Unified Material 3 bottom sheets**: converted Rule editor, Community list picker, Rule templates, Group editor, DNS resolver editor, Server/App pickers, and Happ/JSON import to `ModalBottomSheet`, and polished the "Russia inside" community list card.

### Changed

- **Smooth Material 3 navigation motion**: switched bottom-bar tab transitions to Material 3 **Fade Through** by default (`swipeTabs = false`), synced bottom bar and top bar immediately with `currentPage` during swipes, added directional **Shared Axis X** transitions for Routing sub-tabs (`Rules / Groups / DNS`), and removed double-easing in `PredictiveNavigation`.

## [0.5.4] — 2026-12-27

### Added

- **Per-subscription HWID control**: added a **Send HWID** toggle (plus an optional **Use a separate ID for this subscription** toggle when enabled) directly in the Add sheet and welcome URL import box whenever a subscription URL is detected, initialized from the global HWID setting (`off` by default) and persisted per subscription.
- **Source HWID toggle**: added a per-subscription **Send device ID (HWID)** switch inside the source details screen.
- **License UI**: bundled third-party license notices in the APK and added an in-app license viewer in **About**.

### Changed

- Unified project licensing under **GPL-3.0-or-later**.

## [0.5.3] — 2026-12-27

### Fixed

- **DNS leak prevention**: removed the plain UDP `dns-bootstrap` resolver from DNS server lists and marked non-primary local/direct resolvers with `skipFallback: true` (emitted only when matched by explicit domain rules) so failed or nonexistent lookups never leak outside the tunnel in clear text.
- **Accurate connection status**: detected offline state (`No network`) and degraded tunnel state (`Server unreachable`) in `VeilVpnService`, StatusCard, top bar, stats card, and VPN notifications instead of displaying "Protected" when there is no network or the proxy is failing.
- **Subscription title decoding**: `profile-title` and `announce` headers are now Base64-decoded only when explicitly prefixed with `base64:` using strict UTF-8 validation, preventing plain titles such as `Test-Sub` or `Premium` from turning into garbled text.
- **Subscription privacy**: disabled sending `X-Hwid` by default and gated `X-Device-OS`, `X-Device-Model`, and `X-Ver-OS` behind the HWID toggle so no device-identifying headers are sent unless opted in.
- **Weekly traffic statistics**: persisted session checkpoints (`generation`, `startedMs`, counters) in `AndroidStatsStore` and synced traffic from `VeilVpnService` on lifecycle transitions and periodically so background VPN traffic, server switches, and tile/widget sessions are accurately counted using the device's local timezone.
- **Localization**: localized hardcoded Russian error messages across subscription, geo database, transfer, parser, routing, and VPN service layers.

## [0.5.2] — 2026-12-26

### Changed

- Updated bundled `veil-core` to **v0.2.8** (upstream ryNet v1.25.0 sync, Yggdrasil outbound support, shared routing outbounds/balancers, exit-country probe and streaming speedtest improvements).

### Fixed

- Fixed a bug where the Filters sheet, Sources sheet, or manual selection mode could reopen on their own when swiping back to the Home tab after previously opening them.

## [0.5.1] — 2026-12-26

### Changed

- Streamlined the Home screen top bar and server controls: moved **Add (`+`)** to the leading slot, replaced the separate subscription switcher and controls row with an inline search pill (plus quick **Favorites** toggle), and grouped **View & filters** and an expressive overflow menu (**Sources**, **Refresh**, **Test ping**, **Select manual**, **Logs**) in the top bar. Added source filtering chips inside **View & filters** and active source chips under search.
- Redesigned the QR code card and sheet with rounded modules, sculpted finder eyes, a centered Veil shield badge (Level-H error correction), async cached path rendering, protocol label, and side-by-side **Copy** / **Share** actions with link preview.
- Turned **Live notification** off by default for new installs.
- Refined bottom sheets (larger top corners, disabled upward overscroll stretch, smoother page transitions, and updated delete confirmation buttons) and updated the source removal button styling.

### Fixed

- Reduced unnecessary recompositions and frame allocations by memoizing `OrbitTheme`, `dynamicColorScheme`, and resting `rememberMorphShape` states, and smoothed `PredictiveNavigation` transitions.

## [0.5.0] — 2026-12-24

### Added

- New **Stats** tab with a 7-day interactive traffic chart, daily breakdown, live download/upload cards, real-time packet-loss and `veil-stats` core counters, an active 5-packet loss probe, and one-tap access to core logs.
- 7 color themes (`Material You`, `Default`, `Ocean`, `Forest`, `Sunset`, `Lavender`, `Monochrome`) and 4 switchable launcher icons (`Classic`, `Dark`, `Light`, `Monochrome`).
- Automatic reconnect with exponential backoff and cancel support, plus a random local proxy port option.
- Unified **Spoofer** screen (`Happ` / `Veil` / custom User-Agent, `Send HWID`, copy and regenerate identity) and a compact MD3E subscription switcher with bottom sheet.

### Changed

- Full **Material 3 Expressive (MD3E)** redesign across all screens using `MaterialExpressiveTheme`, `MotionScheme.expressive()` spring physics, official `MaterialShapes`, morphing buttons, wavy progress indicators, and `ContainedLoadingIndicator` pull-to-refresh.
- Streamlined bottom navigation to 4 core tabs (`Home · Stats · Routing · Settings`) and hid the dock on first launch so new users land directly on the welcome import screen (URL, clipboard, file import, QR scan, Spoofer/Settings).
- Upgraded the Home screen with an expressive `SearchPill` with live match counter, animated full and compact power controls, country flags inside MD3E shapes when no scenery artwork is available, and a refreshed **About** screen with Telegram and GitHub links.

## [0.4.6] — 2026-12-21

### Русский

- **Быстрое подключение**: убран блокирующий вызов `VeilCore.bootstrapHosts(...)` до старта VPN-сервиса (`AndroidContainer`, `SavedVpnProfile`), а запуск туннеля и ядра (`openTun` / `startCore`) вынесен с главного потока на `Dispatchers.IO`.
- **Автозапрос подписок**: если пользователь не задал свой `User-Agent`, подписка сначала запрашивается с `Happ/3.0.0`; если ответ содержит полный конфиг с нодами — используется он, иначе выполняется откат на `Veil/<version>`.
- **UI**: исправлено подрезание левой ножки буквы «П» в подписи «Подключить» на карточке статуса (добавлены внутренние отступы и уменьшен радиус клипа).

### English

- **Faster connection**: removed the blocking `VeilCore.bootstrapHosts(...)` call before starting the VPN service (`AndroidContainer`, `SavedVpnProfile`), and moved `openTun` / `startCore` off the main thread onto `Dispatchers.IO`.
- **Automatic subscription fetch**: when no custom `User-Agent` is set, subscriptions now probe with `Happ/3.0.0` first and use the response when it contains a full config with nodes, falling back to `Veil/<version>` otherwise.
- **UI**: fixed clipping on the left stroke of the "П" in "Подключить" on the status card by adding inner padding and reducing the click clip corner radius.

## [0.4.5] — 2026-12-21

### Русский

- **F-Droid**: добавлен `rust-toolchain.toml` (Rust `1.95.0` и Android-таргеты), чтобы CI и F-Droid автоматически ставили нужный тулчейн через `rustup show active-toolchain`.

### English

- **F-Droid**: added `rust-toolchain.toml` (Rust `1.95.0` and Android targets) so CI and F-Droid install the exact toolchain automatically via `rustup show active-toolchain`.

## [0.4.4] — 2026-12-21

### Русский

- **F-Droid**: из universal APK убрана лишняя архитектура `x86` (от `androidx.graphics.path`, без `librynet.so`), чтобы все ABI внутри APK содержали одинаковый набор библиотек.

### English

- **F-Droid**: excluded the stray `x86` ABI (pulled in by `androidx.graphics.path` without `librynet.so`) from universal APKs so every ABI ships the same set of native libraries.

## [0.4.3] — 2026-12-20

### Русский

- **F-Droid**: `veil-core` (`v0.2.4`) добавлен как git submodule, а `versionCode`/`versionName` вынесены литералами в `composeApp/build.gradle.kts` для автоматического обновления (`AutoUpdateMode` / `UpdateCheckMode`).

### English

- **F-Droid**: added `veil-core` (`v0.2.4`) as a git submodule and set literal `versionCode`/`versionName` in `composeApp/build.gradle.kts` so F-Droid autoupdate works automatically.

## [0.4.2] — 2026-12-20

### Русский

- **Reproducible Builds для F-Droid**: добавлен скрипт `Scripts/build-veil-core-repro.sh` (фиксированный Rust `1.95.0`, NDK `30.0.16248370`, `--remap-path-prefix`, `--build-id=none`, `CARGO_INCREMENTAL=0`, `SOURCE_DATE_EPOCH=0`). Релизный workflow теперь собирает `veil-core` из исходников тем же скриптом, что и F-Droid, чтобы `librynet.so` совпадал байт-в-байт.

### English

- **F-Droid Reproducible Builds**: added `Scripts/build-veil-core-repro.sh` (pinned Rust `1.95.0`, NDK `30.0.16248370`, `--remap-path-prefix`, `--build-id=none`, `CARGO_INCREMENTAL=0`, `SOURCE_DATE_EPOCH=0`). The release workflow now builds `veil-core` from source using the exact same script as F-Droid so `librynet.so` matches byte-for-byte.

## [0.4.1] — 2026-12-20

### Русский

- **F-Droid и Reproducible Builds**: отключён блок `dependenciesInfo` в APK/AAB и добавлена публикация подписанного `veil-0.4.1-fdroid-universal.apk` (`-Pfdroid`) в релизном workflow.
- Добавлены чистые скриншоты в `fastlane/metadata/android/` (`en-US` и `ru-RU`).
- Исправлено отображение заголовков `####` в диалоге обновления приложения.

### English

- **F-Droid & Reproducible Builds**: disabled `dependenciesInfo` in APKs/AABs and added signed `veil-0.4.1-fdroid-universal.apk` (`-Pfdroid`) publishing to the release workflow.
- Added clean phone screenshots to `fastlane/metadata/android/` (`en-US` and `ru-RU`).
- Fixed `####` heading rendering in the in-app update dialog.

## [0.4.0] — 2026-12-20

### Русский

#### Ядро и протоколы
- Полный переход на upstream **`veil-core` v0.2.4** (`librynet.so`), старые движки (`xray` / `sing-box`) полностью удалены.
- Поддержка всех протоколов ядра: `VLESS`, `VMess`, `Trojan`, `Shadowsocks`, `Hysteria2`, `TUIC`, `AnyTLS`, `WireGuard`, `SOCKS`, `HTTP/HTTPS`.
- Добавлены горячее переключение конфигурации, FakeDNS, цепочки серверов (relay chain), тест скорости, проверка доступности сервисов, определение реальной страны выхода и импорт правил.

#### Производительность
- Хранение серверов переведено на атомарный JSON-файл, тяжёлый ввод-вывод подписок вынесен в фон, пакетные замеры пинга разбиты на чанки — крупные подписки (тысячи серверов) работают стабильно.

#### Интерфейс и UX
- Обновлённый дизайн **Material 3 Expressive** и плавный свайп между вкладками на `HorizontalPager`.
- Паритет фильтров и группировки с macOS: группировка по подписке, тегу, стране, протоколу или без групп; нижняя шторка «Вид и фильтры» вынесена из списка и открывается/закрывается без дёрганий.
- Упрощённая строка сервера (протокол + пинг справа, без лишних кнопок; меню по долгому тапу), переработанное меню действий с «В избранное», скрытие кнопки удаления у серверов из подписок и корректная обработка заглушек (`0.0.0.0`).
- Мультивыбор и массовое удаление серверов во «Вручную» с компактной верхней панелью и кнопкой выбора прямо в строке контролов.
- Переключатель `Все | ★` появляется автоматически после добавления первого избранного сервера.
- Переработаны экраны «Логи» (единая терминальная панель с очисткой ANSI, `shown/total`, фильтром включая `Debug` и кнопкой «В конец»), «Шеринг», «Роутинг / DNS», «О приложении» (с корректной версией ядра) и уведомления `BulletinHost`.
- Мгновенное и синхронное переключение темы (включая `TopAppBar`), диалог обновления с Markdown changelog.
- Долгое нажатие на плитку VPN в шторке открывает главный экран Veil (`QS_TILE_PREFERENCES`).

#### Обновления и F-Droid
- Проверка обновлений переключена на `veil-updates.faustyu.xyz/android/latest` (с fallback на GitHub API) и анонимным User-Agent `Veil/<version> (Android <sdk>; <abi>)`.
- Добавлен флаг сборки **`-Pfdroid`** (отключает самообновление и вырезает `REQUEST_INSTALL_PACKAGES`) и метаданные `fastlane/metadata/android/` для `en-US` и `ru-RU`.

### English

#### Core & Protocols
- Fully migrated to upstream **`veil-core` v0.2.4** (`librynet.so`); legacy `xray` / `sing-box` engines have been removed.
- Full protocol support: `VLESS`, `VMess`, `Trojan`, `Shadowsocks`, `Hysteria2`, `TUIC`, `AnyTLS`, `WireGuard`, `SOCKS`, `HTTP/HTTPS`.
- Added hot reconfigure, FakeDNS, relay chains, speedtest, service availability checks, exit-country detection, and rule import.

#### Performance
- Switched server storage to an atomic JSON file, offloaded subscription I/O, and chunked batch probes so large subscriptions (thousands of nodes) stay responsive.

#### UI & UX
- Refreshed **Material 3 Expressive** interface with smooth `HorizontalPager` tab swiping.
- macOS-parity grouping and filtering (subscription, tag, country, protocol, none) with a hoisted `View & filters` bottom sheet for glitch-free open/dismiss.
- Cleaner server rows (protocol + latency on the right; long-press for actions), regrouped server action sheet with Favorites inside, hidden Delete on subscription-owned servers, and proper handling for placeholder (`0.0.0.0`) entries.
- Multi-select and clear-all deletion for Manual servers with a compact top selection bar and a direct select button in the controls row.
- The `All | ★` toggle now appears automatically once at least one server is favorited.
- Redesigned **Logs** (unified terminal-style pane with ANSI stripping, `shown/total` counter, `Debug` filter, and jump-to-bottom button), **Sharing**, **Routing / DNS**, **About** (fixed duplicate `veil-core` prefix), and themed `BulletinHost` snackbars.
- Instant, synchronized theme switching across the whole screen (including `TopAppBar`) and Markdown changelog rendering in the update dialog.
- Long-pressing the Quick Settings VPN tile opens Veil's main screen (`QS_TILE_PREFERENCES`).

#### Updates & F-Droid
- Switched update checks to `veil-updates.faustyu.xyz/android/latest` (with GitHub API fallback) and anonymous `Veil/<version> (Android <sdk>; <abi>)` User-Agent.
- Added **`-Pfdroid`** build flag (disables self-update and strips `REQUEST_INSTALL_PACKAGES`) and `fastlane/metadata/android/` metadata (`en-US` and `ru-RU`).

## [0.3.2] — 2026-12-02

### Русский

- Veil проверяет обновления приложения при запуске и предлагает установить новую версию. После выдачи разрешения Android открывает установщик с уже скачанным APK.
- Интервал автообновления подписок по умолчанию составляет 6 часов. При запуске Veil загружает список подписок и обновляет те, для которых истёк интервал. Ранее выбранные интервалы сохраняются.
- При удалении подписки, которую использует активный VPN, Veil отключает туннель. Удалённая подписка больше не восстанавливается из уже начатого обновления.
- Кнопка поиска серверов снова в верхней панели. Совпадения видны и внутри свёрнутых групп. На экране серверов также обновлены фильтры, сортировка по пингу и уведомления об обновлении подписок.

### English

- Veil checks for app updates on launch and offers to install a newer version. After Android grants install permission, the installer opens the APK already on the device.
- The default subscription refresh interval is six hours. At launch, Veil loads the subscriptions and refreshes the ones that are due. Existing interval choices are preserved.
- Deleting a subscription used by the active VPN disconnects the tunnel. A refresh already in flight no longer restores a deleted subscription.
- Server search is back in the top bar and shows matches inside collapsed groups. The server screen also updates its filters, latency sorting and subscription refresh notices.

## [0.3.1] — 2026-11-29

Полное описание релиза на русском и английском: [v0.3.1](docs/releases/v0.3.1.md).

### Добавлено

- Плитка Veil в быстрых настройках Android и виджет на главный экран: включение
  и выключение VPN одним нажатием, статус и выбранный в приложении профиль.
- Режимы пинга TCP, ICMP, Proxy HEAD и Proxy GET. Для прокси-режимов можно задать
  свой HTTPS-адрес проверки; режим и адрес сохраняются между запусками.

### Исправлено

- Proxy-пинг приведён к методике macOS: один холодный запрос с чтением ответа,
  таймаут 5 секунд, ответ 5xx считается ошибкой. Повторные «тёплые» замеры,
  занижавшие результат, убраны.
- Блок «Пинг» оформлен как остальные настройки: иконки слева, чипы режимов
  и обычное поле URL без лишних разделителей.

## [0.3.0] — 2026-11-27

Полное описание релиза на русском и английском: [v0.3.0](docs/releases/v0.3.0.md).

### Добавлено

- Импорт QR из изображения через системный выбор файла Android, без разрешения камеры
  и доступа ко всей галерее. Результат показывается до подтверждения импорта.
  Поддерживаются инверсия и прозрачный фон; размер файла и число пикселей ограничены.
- Импорт простых групп Mihomo `select` / `url-test` в настройки маршрутизации,
  с обновлением участников и сохранением выбранного узла/пользовательского имени.
  Неподдерживаемые составные группы явно отмечаются, а не меняют семантику молча.
- Маскирование известных секретов и адресов в просмотрщике логов и при копировании;
  оригинальные файлы не изменяются, абсолютная полнота маскирования не гарантируется.
- Перенесены 5 460 записей таблиц macOS для 10 дополнительных языков, добавлены
  выбор языка, определение системной локали и RTL для арабского. Строки без перевода
  остаются по-английски; полный перевод Android-интерфейса ещё не завершён.
- Переименование сервера и подписки в меню действий. Имена сохраняются отдельно
  от данных панели; для серверов используются существующие аннотации.
- Вкладка «Приложение» в просмотрщике логов: события запуска процесса, сохранения
  настроек, запроса подключения и состояния VPN. До 500 событий в памяти, с очисткой.
- Отправка безопасной сводки диагностики: версия, число подписок/серверов и протоколы.
  URL, названия, адреса, ключи, идентификаторы и сырые логи не включаются.
- Предиктивная навигация назад с предпросмотром предыдущего экрана для вкладок,
  вложенных страниц маршрутизации, подписок и дополнительных экранов настроек.
  Навигация подтверждается по завершении жеста; отмена возвращает текущий экран.
- Анимация раскрытия и закрытия поиска серверов.
- Документация ограничений Live Updates и рабочая карта паритета с macOS.

### Изменено

- Верхняя панель без логотипа Veil и надписи «Veil»; названия разделов сохранены.
- Увеличен логотип в кнопках подключения: 32 dp в большой карточке, 36 dp в компактной.
- Убран дублирующий значок слева в компактной карточке; при подключении остаётся индикатор.
- Стрелки скорости заменены иконками загрузки/отдачи; в компактном виде показаны оба значения.
- Настройки оставлены единым прокручиваемым списком. Экспериментальные чипы разделов удалены.
- Сокращено пояснение живого уведомления, чтобы не растягивать строку настройки.
- Запрос Live Updates распространяется на подключение, активный VPN и паузу;
  добавлены короткие состояния `VPN…`, `VPN` и «Пауза».
- Удалены поясняющие комментарии в исходниках и конфигурации; лицензии и рабочие
  директивы сохранены.

### Исправлено

- При смене сервера или ядра VPN активная раздача сохраняет точку доступа,
  мост и пароль прокси. Во время переключения возможен перерыв передачи данных.
  Полное отключение, пауза или ошибка VPN по-прежнему останавливают раздачу.
- Таблицы переводов создаются только для используемых языков; RU/EN не загружают
  дополнительные словари. Неизменившиеся логи не маскируются повторно каждую секунду,
  а обработка новых выполняется вне UI-потока.
- Android TV: отдельная кнопка действий сервера для пульта; прокрутка длинных
  текстов учитывает плотность экрана и не перезапускает анимацию при удержании стрелок.
  Рамка фокуса учитывает отключение анимаций. Кнопка QR из изображения скрывается,
  если на устройстве нет приложения выбора изображений.
- Обновление подписок изолирует одинаковые узлы разных источников, сохраняет ID
  при обновлении ключей и удаляет дубликаты внутри входящего списка. Группы привязываются
  к своему источнику; локальный импорт сохраняет остальные локальные группы.
- При исчезновении выбранного узла после обновления выбирается доступный узел.
  При смене формата подписки удаляются её устаревшие импортированные группы.
- В AIDL-интерфейсе раздачи заданы номера всех методов: устранена ошибка компиляции
  из-за смешивания явных и автоматических номеров; специальный код Shizuku сохранён.
- Создание `LinkAddress` в Shizuku shell-сервисе переведено на reflection:
  публичный Android SDK не предоставляет конструкторов этого класса. Это исправление
  компиляции, а не подтверждение работы экспериментальной раздачи на всех прошивках.
- В VLESS/VMess-конфигах sing-box UUID доступа больше не подменяется внутренним ID записи.
- При обновлении подписки сохраняются ID неизменившихся узлов, а значит, их аннотации
  и ссылки из импортированных групп.
- Расчёт скорости использует монотонное время Android, а не системные часы.
- Убрана интерполяция числовых значений скорости в интерфейсе: показано последнее измерение.
- Выбор APK для обновления учитывает порядок поддерживаемых ABI и универсальный APK.
- Настроена воспроизводимая сборка общего Xray + sing-box AAR для ARMv7, ARM64 и x86_64.
- Добавлен QPACK-адаптер совместимости старого API sing-box с зависимостями Xray.
- Для Go 1.27 включён `http2legacy`: устраняет отсутствующий приватный метод HTTP/2
  и связанные ошибки Android-линковки.
- Добавлена явная Compose-зависимость `androidx.collection` для desktop-компиляции.

### Проверки и ограничения

- Компиляция Android, Kotlin desktop-тесты и тесты QPACK прошли.
- Релизные APK собраны для трёх ABI; ARM64-версия установлена на Samsung SM-S916B
  поверх существующего приложения, без удаления данных.
- Настройки и большая/компактная карточки проверены визуально на телефоне до
  последних изменений поиска и predictive back. Последние изменения собраны и
  установлены, но интерактивная проверка жестов ещё не завершена.
- Now Bar / ColorOS Live Alerts не гарантируются: решение о показе принимает
  прошивка. Отдельная закрытая OEM-интеграция не реализована.
- Полный функциональный паритет с macOS не заявляется.

### English summary

- Server/subscription renaming, bounded session app logs and privacy-safe diagnostics.
- Animated server search and gesture-driven predictive back with previous-screen previews.
- Cleaner header, larger button logos, compact card without a duplicate logo, and
  download/upload icons. Settings retain their original single-list layout.
- Monotonic traffic-speed sampling, ABI-aware APK selection, reproducible combined
  core builds, QPACK compatibility and Go 1.27 `http2legacy` support.
- Android compilation, Kotlin tests, QPACK tests and signed three-ABI release builds passed.
  ARM64 installed on Samsung SM-S916B. Latest predictive gestures still need device testing;
  OEM Live Updates support and full macOS parity are not guaranteed.
