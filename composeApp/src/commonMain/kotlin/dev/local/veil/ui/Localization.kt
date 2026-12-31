package dev.local.veil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import dev.local.veil.core.AppLanguage

val LocalLanguage = staticCompositionLocalOf { AppLanguage.RU }

object AppLocale {
    @kotlin.concurrent.Volatile
    var language: AppLanguage = AppLanguage.RU
}

fun tr(ru: String, en: String): String =
    if (AppLocale.language == AppLanguage.RU) ru
    else dev.local.veil.ui.translations.Translations.translate(en, AppLocale.language)

@Composable
fun ProvideLanguage(language: AppLanguage, content: @Composable () -> Unit) {
    AppLocale.language = language
    CompositionLocalProvider(
        LocalLanguage provides language,
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (language == AppLanguage.AR) androidx.compose.ui.unit.LayoutDirection.Rtl
            else androidx.compose.ui.unit.LayoutDirection.Ltr,
        content = content,
    )
}

expect fun systemLanguage(): AppLanguage

fun routingPresetTitle(preset: dev.local.veil.core.RoutingPreset): String = when (preset) {
    dev.local.veil.core.RoutingPreset.GLOBAL -> tr("Всё через прокси", "Global")
    dev.local.veil.core.RoutingPreset.BYPASS_LAN -> tr("Кроме локальной сети", "Bypass LAN")
    dev.local.veil.core.RoutingPreset.BYPASS_CHINA -> tr("Китай напрямую", "Bypass China")
    dev.local.veil.core.RoutingPreset.BYPASS_RU -> tr("Россия напрямую", "Bypass Russia")
    dev.local.veil.core.RoutingPreset.CUSTOM -> tr("Свои правила", "Custom")
}

fun routingPresetSubtitle(preset: dev.local.veil.core.RoutingPreset): String = when (preset) {
    dev.local.veil.core.RoutingPreset.GLOBAL -> tr("Весь трафик, включая локальные адреса", "All traffic including local addresses")
    dev.local.veil.core.RoutingPreset.BYPASS_LAN ->
        tr("Всё через прокси, кроме локальных адресов", "Proxy everything except local/LAN addresses")
    dev.local.veil.core.RoutingPreset.BYPASS_CHINA ->
        tr("Сайты Китая и LAN напрямую, остальное через прокси", "Mainland China sites & LAN go direct, rest via proxy")
    dev.local.veil.core.RoutingPreset.BYPASS_RU ->
        tr("Российские и госсайты .ru напрямую, остальное через прокси", "Russian & .ru and .gov.ru sites go direct, rest via proxy")
    dev.local.veil.core.RoutingPreset.CUSTOM -> tr("Свой упорядоченный список правил", "Your own ordered rule list")
}

fun groupKindTitle(kind: dev.local.veil.core.GroupKind): String =
    if (kind == dev.local.veil.core.GroupKind.SELECTOR) {
        tr("Ручной выбор", "Manual selection")
    } else {
        tr("Самый быстрый", "Fastest")
    }

fun groupKindSubtitle(kind: dev.local.veil.core.GroupKind): String =
    if (kind == dev.local.veil.core.GroupKind.SELECTOR) {
        tr("Всегда выбранный участник", "Always the selected member")
    } else {
        tr("Замер и выбор быстрейшего", "Measures and picks the fastest")
    }

fun ruleTargetTitle(target: dev.local.veil.core.RuleTarget): String = when (target.kind) {
    dev.local.veil.core.TargetKind.PROXY -> tr("Прокси", "Proxy")
    dev.local.veil.core.TargetKind.DIRECT -> tr("Напрямую", "Direct")
    dev.local.veil.core.TargetKind.BLOCK -> tr("Блокировать", "Block")
    dev.local.veil.core.TargetKind.SERVER -> tr("Сервер", "Server")
    dev.local.veil.core.TargetKind.GROUP -> tr("Группа", "Group")
}

fun dnsKindTitle(kind: dev.local.veil.core.DnsServerKind): String =
    if (kind == dev.local.veil.core.DnsServerKind.LOCAL) tr("Системный", "System") else kind.title

fun appearanceTitle(appearance: dev.local.veil.core.Appearance): String = when (appearance) {
    dev.local.veil.core.Appearance.SYSTEM -> tr("Системная", "System")
    dev.local.veil.core.Appearance.LIGHT -> tr("Светлая", "Light")
    dev.local.veil.core.Appearance.DARK -> tr("Тёмная", "Dark")
}
