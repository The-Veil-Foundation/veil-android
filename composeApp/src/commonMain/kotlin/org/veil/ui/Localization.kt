package org.veil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import org.veil.core.AppLanguage

val LocalLanguage = staticCompositionLocalOf { AppLanguage.RU }

object AppLocale {
    @kotlin.concurrent.Volatile
    var language: AppLanguage = AppLanguage.RU
}

fun tr(ru: String, en: String): String =
    if (AppLocale.language == AppLanguage.RU) ru
    else org.veil.ui.translations.Translations.translate(en, AppLocale.language)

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

fun routingPresetTitle(preset: org.veil.core.RoutingPreset): String = when (preset) {
    org.veil.core.RoutingPreset.GLOBAL -> tr("Всё через прокси", "Global")
    org.veil.core.RoutingPreset.BYPASS_LAN -> tr("Кроме локальной сети", "Bypass LAN")
    org.veil.core.RoutingPreset.BYPASS_CHINA -> tr("Китай напрямую", "Bypass China")
    org.veil.core.RoutingPreset.BYPASS_RU -> tr("Россия напрямую", "Bypass Russia")
    org.veil.core.RoutingPreset.CUSTOM -> tr("Свои правила", "Custom")
}

fun routingPresetSubtitle(preset: org.veil.core.RoutingPreset): String = when (preset) {
    org.veil.core.RoutingPreset.GLOBAL -> tr("Весь трафик, включая локальные адреса", "All traffic including local addresses")
    org.veil.core.RoutingPreset.BYPASS_LAN ->
        tr("Всё через прокси, кроме локальных адресов", "Proxy everything except local/LAN addresses")
    org.veil.core.RoutingPreset.BYPASS_CHINA ->
        tr("Сайты Китая и LAN напрямую, остальное через прокси", "Mainland China sites & LAN go direct, rest via proxy")
    org.veil.core.RoutingPreset.BYPASS_RU ->
        tr("Российские и госсайты .ru напрямую, остальное через прокси", "Russian & .ru and .gov.ru sites go direct, rest via proxy")
    org.veil.core.RoutingPreset.CUSTOM -> tr("Свой упорядоченный список правил", "Your own ordered rule list")
}

fun groupKindTitle(kind: org.veil.core.GroupKind): String =
    if (kind == org.veil.core.GroupKind.SELECTOR) {
        tr("Ручной выбор", "Manual selection")
    } else {
        tr("Самый быстрый", "Fastest")
    }

fun groupKindSubtitle(kind: org.veil.core.GroupKind): String =
    if (kind == org.veil.core.GroupKind.SELECTOR) {
        tr("Всегда выбранный участник", "Always the selected member")
    } else {
        tr("Замер и выбор быстрейшего", "Measures and picks the fastest")
    }

fun ruleTargetTitle(target: org.veil.core.RuleTarget): String = when (target.kind) {
    org.veil.core.TargetKind.PROXY -> tr("Прокси", "Proxy")
    org.veil.core.TargetKind.DIRECT -> tr("Напрямую", "Direct")
    org.veil.core.TargetKind.BLOCK -> tr("Блокировать", "Block")
    org.veil.core.TargetKind.SERVER -> tr("Сервер", "Server")
    org.veil.core.TargetKind.GROUP -> tr("Группа", "Group")
}

fun dnsKindTitle(kind: org.veil.core.DnsServerKind): String =
    if (kind == org.veil.core.DnsServerKind.LOCAL) tr("Системный", "System") else kind.title

fun appearanceTitle(appearance: org.veil.core.Appearance): String = when (appearance) {
    org.veil.core.Appearance.SYSTEM -> tr("Системная", "System")
    org.veil.core.Appearance.LIGHT -> tr("Светлая", "Light")
    org.veil.core.Appearance.DARK -> tr("Тёмная", "Dark")
}
