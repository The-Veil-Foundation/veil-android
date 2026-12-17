<p align="center">
  <img src=".github/assets/logo.png" width="128" height="128" alt="Veil">
</p>

<h1 align="center">Veil для Android</h1>

<p align="center">
  Быстрый нативный VPN-клиент для Android и Android TV.<br>
  Бесплатный и с открытым исходным кодом.
</p>

<p align="center">
  <a href="https://faustyu1.github.io/veil/">Сайт</a> ·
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

---

Veil для Android — порт [veil-ios](https://github.com/The-Veil-Foundation/veil-ios) на
Kotlin Multiplatform и Jetpack Compose. VPN, проверка узлов и раздача интернета используют [veil-core](https://github.com/The-Veil-Foundation/veil-core).

> **Версия: `0.3.1` (активная разработка).** Локальные релизные сборки установлены на физический
> Samsung SM-S916B. Ранее использовался Galaxy S20 FE с реальными подписками VLESS/REALITY.
> Изменения — в [описании релиза 0.3.1](docs/releases/v0.3.1.md) на русском и английском.

## Обновления ветки разработки

- Экспериментальная [раздача интернета](docs/internet-sharing.md) через Shizuku
  или прокси с авторизацией. При смене узла/ядра VPN активная раздача сохраняет
  точку доступа и пароль; передача данных кратковременно прерывается.
  Отключение, пауза и ошибка VPN останавливают раздачу. Переключение ещё нужно
  проверить на устройстве.
- Android TV: кнопки действий сервера для пульта, прокрутка текста, вход фокуса
  в настройки и фон внешних отступов. ARMv7-сборки установлены на приставку
  с Android 11; итоговая визуальная проверка пока не завершена.
- Обновление подписок сохраняет ID узлов, разделяет источники и обновляет группы.
  Переводы загружаются по мере использования; неизменившиеся логи не маскируются
  повторно, обработка вынесена из UI-потока.
- Релизные APK используют сокращение кода/ресурсов и сборки по ABI.
  `Scripts/recompress-apk.py` дополнительно сжимает APK, но результат нужно заново
  выровнять и подписать. Выигрыш небольшой: основной размер занимают ядра.

> **Дисклеймер.** Veil — клиент прокси-протоколов для приватности, разработки и законного
> обхода цензуры. Вы сами отвечаете за соблюдение законов и условий сервисов, которые к вам
> применимы. Встроенное ядро — стороннее ПО под собственной лицензией.

## Установка

Скачайте APK из [последнего релиза](https://github.com/The-Veil-Foundation/veil-android/releases/latest):

| Файл | Для чего |
| --- | --- |
| `veil-<версия>-armeabi-v7a.apk` | 32-битные ARMv7 телефоны и приставки Android TV |
| `veil-<версия>-arm64-v8a.apk` | телефоны и большинство приставок Android TV — нужен почти всем |
| `veil-<версия>-x86_64.apk` | эмуляторы и x86-устройства |

Разрешите установку из неизвестных источников, когда Android спросит. Нужен Android 7.0
(API 24) или новее; 32-битные устройства ARMv7 поддерживаются. Обновления приложение проверяет
само в GitHub Releases (*Настройки → Проверить обновления*).

## Возможности

### Протоколы

Ядро на Rust обрабатывает VLESS, VMess, Trojan, Shadowsocks, WireGuard, Hysteria2, TUIC и AnyTLS.

### Подписки

- Обычные share-ссылки, base64-списки, массивы готовых Xray-конфигов и **Mihomo / Clash YAML**
  (`proxies:` и простые группы `select` / `url-test`). Вложенные группы, участники
  `DIRECT`/`REJECT`, группы на провайдерах/фильтрах явно отмечаются как неподдерживаемые;
  правила Mihomo не импортируются. Группы доступны в «Маршрутизация → Группы»;
  импорт сам по себе не меняет основной маршрут.
- Ссылки **Happ** (`happ://`) и **INCY** (`incy://`).
- У Xray-конфигов с балансировщиком видно, сколько выходов панель свела в один узел.
- Обновление вручную, по группе и по расписанию.
- Разбирается `subscription-userinfo` — карточка подписки показывает трафик и дату окончания.
- **Переименование серверов и подписок** через меню действий. Пользовательские имена
  хранятся отдельно от данных панели и сохраняются при обновлении подписки.

### Проверка узлов и автоподбор

- Перед подключением второй, независимый экземпляр ядра делает **настоящий HTTPS-запрос**
  через узел — ловится и мёртвый порт, и неверные данные авторизации.
- Если выбранный узел не прошёл проверку, автоматически перебираются самые быстрые
  альтернативы из той же подписки.
- При смене сервера туннель работает, пока проверяется кандидат; таймер сессии не сбрасывается.

### Серверы

- **Лист действий** для сервера и подписки — подключиться, пинг, скопировать или отправить
  ссылку, показать QR, обновить или удалить подписку.
- **Параметры узла** — протокол, адрес, транспорт и защита; ключи скрыты, пока не нажать
  «Показать ключи».
- **Три способа пинга** — TCP-рукопожатие (быстро), ICMP (как `ping`) или **реальный** запрос
  через сервер (то, что чувствуют приложения). Пинг узла или целой группы.

### Поделиться и перенести

- **Share-ссылки и QR-коды** для любого узла, собранные из его конфига (`ShareLink` — обратная
  операция к парсеру).
- **QR из изображения** — «Добавить → QR из изображения» открывает системный выбор файла.
  Результат подставляется в поле для проверки; импорт и загрузка подписки выполняются
  только после подтверждения. Поддерживаются обычные, инвертированные QR и прозрачный фон.
  Файлы до 16 МБ, декодирование до 2048 пикселей по стороне; мелкие коды лучше обрезать.
  Разрешения камеры и доступа ко всей галерее не нужны.
- **Перенос с телефона на ТВ.** Приставка показывает QR со своим адресом в локальной сети,
  телефон сканирует его и отправляет подписки и ручные серверы по локальной сети. Принимаются
  только частные адреса (`10/8`, `172.16/12`, `192.168/16`), так что поддельный QR не заставит
  телефон отправить их на сервер в интернете.
- **Системное «Поделиться»** — отправить что угодно в другое приложение.

### Сеть

- **Раздельный туннель** — всё в VPN, всё *кроме* выбранных приложений или *только* выбранные,
  с поиском.
- **Пауза** — закрывает туннель, трафик идёт напрямую, а приложение, уведомление и сессия
  остаются жить; возобновление заново создаёт TUN и переподключается.
- **IPv6** в туннеле или мимо него, настраиваемый **MTU**.
- **Обход РФ** — `.ru` / `.su` / `.рф` идут напрямую.
- **Фрагментация для DPI** — дробление TLS ClientHello через настройки `finalmask` в профиле.
- **Редакторы маршрутизации и DNS** — пресеты, упорядоченные правила, группы серверов,
  community-списки и управление geo-базами. Работа veil-core требует проверки
  на устройствах.

### Остальное

- **Material 3 Expressive** — пружинная анимация, акцентная типографика, чипы-пилюли и
  плавающая навигация в портрете, которая в ландшафте и на ТВ становится боковым rail.
  Контент не заезжает под вырез камеры.
- **Живой интерфейс** — скорость приёма/отдачи, время сессии, пульсирующее состояние, тосты.
- **Обновлённый экран серверов** — анимированный поиск, верхняя панель без логотипа и надписи
  Veil, увеличенный логотип в кнопках и компактная карточка без дублирующего значка слева.
- **Предиктивный «Назад»** — переход вслед за жестом с предпросмотром предыдущего экрана
  во вкладках, разделах маршрутизации, подписках, логах, раздельном туннеле и переносе.
  Используются события Android predictive back; поведение жестов ещё нужно проверить
  на устройстве.
- **Настройки** — единый прокручиваемый список, логи приложения/ядра и безопасная сводка
  диагностики.
- **Уведомление / Live Updates** — таймер, пауза/возобновление и отключение. На Android 16+
  запрашивается системная «пилюля». Samsung Now Bar / ColorOS Live Alerts зависят от
  прошивки, разрешений и правил допуска производителя; иначе остаётся обычное уведомление.
- **QR-сканер** — camera2 + ZXing, без Google Play Services; автофокус, фонарик и анализ
  кадра в высоком разрешении для мелких кодов.
- **Android TV** — пункт в лончере, баннер, полная навигация с D-pad и экран «Принять с
  другого устройства».
- **Pitch Black** — чёрная тема для OLED-экранов.
- **Логи приложения и ядра** — отдельные вкладки «Приложение», «Туннель» и «Проверки»,
  фильтры, копирование и очистка. Журнал приложения хранит до 500 событий текущего процесса
  в памяти и не является архивом сбоев.
- **12 вариантов языка** — RU/EN и таблицы macOS для китайского, испанского, хинди,
  арабского, французского, португальского, немецкого, японского, индонезийского и турецкого.
  Для арабского включено RTL. Специфичные для Android и динамические строки без перевода
  пока показываются по-английски: [покрытие переводов](docs/translations.md).
- **Обновления по воздуху** — прямо из GitHub Releases.

## Как это работает

```
приложения ──► маршрутизация Android ──► TUN (VpnService.establish())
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

VPN-сервис передаёт дескриптор TUN в veil-core через JNI. Ядро вызывает VpnService.protect для исходящих сокетов.

<details>
<summary>Подробности</summary>

- Ядро работает в процессе приложения, поэтому пакет исключён из туннеля
  (`Builder.addDisallowedApplication`) — иначе сокеты до сервера уходили бы в тот же TUN.
- При смене сервера сервис пересоздаёт TUN. Ядро владеет копией его дескриптора.
- Пауза закрывает TUN и останавливает ядро: трафик идёт напрямую, а foreground-сервис
  продолжает работать. Возобновление создаёт новый интерфейс и снова запускает ядро.

</details>

## Сборка из исходников

Для сборки нужны Linux x86-64, JDK 21, Android SDK 36, NDK 29.0.14206865 и Rust с целевыми платформами Android ARMv7, ARM64 и x86-64.

```bash
git clone https://github.com/The-Veil-Foundation/veil-android.git && cd veil-android

./gradlew :composeApp:assembleDebug    # APK
```

Gradle собирает ядро из закреплённого архива исходников для трёх ABI. [Подробности сборки](CoreBridge/README.md).

```bash
./gradlew :composeApp:desktopTest
./gradlew :composeApp:compileDebugKotlinAndroid
./gradlew :composeApp:assembleRelease -PabiSplits
```

Релизные APK появляются в `composeApp/build/outputs/apk/release/` под именами
`composeApp-<abi>-release.apk`. В опубликованных релизах — `veil-<версия>-<abi>.apk`.
Для установки поверх существующей версии нужен тот же ключ подписи; не удаляйте
приложение, если требуется сохранить данные.

<details>
<summary>Релизы и подпись</summary>

Релизы собираются **вручную**: *Actions → Release → Run workflow*, с тегом вроде `v0.1.1`,
который должен совпадать с файлом `VERSION` (единственный источник версии). На push и теги ничего не запускается. Проверка
сборки без релиза — так же через *Actions → CI*.

Сплиты по ABI включаются флагом `-PabiSplits`, поэтому обычный `assembleDebug` собирает один
APK. Ядро есть под `armeabi-v7a`, `arm64-v8a` и `x86_64`.

Для релизного ключа задайте `VEIL_KEYSTORE`, `VEIL_KEYSTORE_PASSWORD`, `VEIL_KEY_ALIAS` и
`VEIL_KEY_PASSWORD` (или одноимённые секреты репозитория), иначе используется debug-ключ.

Пошаговая инструкция: [`docs/release.md`](docs/release.md).

</details>

<details>
<summary>Логи</summary>

В приложении: *Настройки → Логи приложения и ядра*. События приложения хранятся только
до завершения процесса. Ядро пишет журнал в `Android/data/org.veil.app/files/core.log`.
Просмотрщик логов и копирование маскируют известные поля доступа, URL, хосты и IP.
Исходные файлы ядра и экспорт конфигурации не перезаписываются и могут содержать секреты.
Маскирование не гарантирует удаления любых секретов: проверяйте материалы перед отправкой.
«Поделиться диагностикой» передаёт только сводные счётчики серверов/протоколов
и версию приложения, без сырых логов, профилей, URL и идентификаторов устройства.

</details>

## Что портировано

| Слой | Источник (Swift) | Статус |
| --- | --- | --- |
| Модель сервера | `Models/ProxyConfig.swift` | ✅ портирована |
| Разбор ссылок | `Core/LinkParser.swift` | ✅ портирован, покрыт тестами |
| Подписки | `Core/SubscriptionPayload.swift` | ✅ ссылки, base64, массивы Xray, `X-Hwid` |
| Сборка Xray-конфига | `Core/XrayConfigBuilder.swift` | ✅ портирована, покрыта тестами |
| Ядро VPN | veil-core | JNI-библиотека на Rust |
| TUN + ядро | `Tunnel/PacketTunnelProvider.swift` | ✅ на `VpnService` |
| UI | `App/Views/*` | ✅ серверы, подписки, настройки, раздельный туннель, логи, перенос |
| Share-ссылки | — | ✅ `ShareLink`, обратная операция к парсеру |
| Группы `urltest`, селекторы | — | Реализованы в обоих генераторах; простые группы Mihomo импортируются |
| Редактор правил маршрутизации, редактор DNS | — | Реализованы; паритет между ядрами проверяется |
| Инспектор конфига, скрытие ключей | — | Реализованы; просмотр/копирование логов маскируются, исходные файлы остаются сырыми |
| Таблицы локализации | — | 12 вариантов; перенесено 5 460 переводов macOS, пробелы Android пока на английском |

Подробнее — в [`docs/porting.md`](docs/porting.md).

## Структура проекта

```
composeApp/
└── src/
    ├── commonMain/kotlin/dev/local/veil/
    │   ├── core/      ProxyConfig, LinkParser, XrayConfig, SingboxConfig, AppSettings
    │   ├── platform/  AppContainer, VpnController, LogProvider, UpdateService, Device
    │   └── ui/        App, экраны, компоненты, тема, анимации
    ├── androidMain/kotlin/
    │   ├── dev/local/veil/MainActivity.kt
    │   ├── dev/local/veil/platform/  VeilVpnService, VeilCore, AndroidUpdateService
    │   └── singbox/   Singbox (мост к libbox)
    ├── desktopMain/   заглушки для десктопа (ядра нет)
    └── commonTest/    тесты парсера и сборки конфига
CoreBridge/        исходники veil-core и интеграция с Android
Scripts/           скрипт сборки ядра
docs/              заметки о порте, инструкция по релизам
```

## Другие платформы

- **macOS** — [veil-macos](https://github.com/The-Veil-Foundation/veil-macos)
- **iOS / iPadOS** — [veil-ios](https://github.com/The-Veil-Foundation/veil-ios)

## Благодарности

- [The Veil Foundation/veil-core](https://github.com/The-Veil-Foundation/veil-core) и [yzewe/ryNet](https://github.com/yzewe/ryNet) — ядро VPN
- [ZXing](https://github.com/zxing/zxing) — распознавание QR
- [JetBrains Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) — UI

## История звёзд

<a href="https://star-history.com/#The-Veil-Foundation/veil-android&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date&theme=dark">
    <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date">
    <img alt="Star History Chart" src="https://api.star-history.com/svg?repos=The-Veil-Foundation/veil-android&type=Date">
  </picture>
</a>

## Лицензия

Veil для Android — свободное ПО под **GNU Affero General Public License v3.0**, см.
[LICENSE](LICENSE); лицензия унаследована от исходного проекта.
Архив исходников veil-core содержит лицензию GPL-3.0-or-later и сведения об авторах.
