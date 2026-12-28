package dev.local.veil.core

/** Pre-filled rule templates matching veil-macos RuleTemplate.all. */
data class CoreRuleTemplate(
    val id: String,
    val titleEn: String,
    val titleRu: String,
    val makeRule: () -> RoutingRule,
)

object RuleTemplatesCatalog {
    val all: List<CoreRuleTemplate> = listOf(
        CoreRuleTemplate(
            id = "app",
            titleEn = "An app through a server",
            titleRu = "Приложение через узел",
        ) {
            RoutingRule(name = "App")
        },
        CoreRuleTemplate(
            id = "torrents",
            titleEn = "Torrents direct",
            titleRu = "Торренты напрямую",
        ) {
            RoutingRule(
                name = "Torrents",
                target = RuleTarget.Direct,
                processNames = listOf(
                    "com.utorrent.client",
                    "com.bittorrent.client",
                    "org.proninyaroslav.libretorrent",
                    "com.delphicoder.flud",
                ),
            )
        },
        CoreRuleTemplate(
            id = "streaming",
            titleEn = "Streaming through the proxy",
            titleRu = "Стриминг через прокси",
        ) {
            RoutingRule(
                name = "Streaming",
                target = RuleTarget.Proxy,
                domains = listOf("geosite:netflix", "geosite:youtube", "geosite:disney", "geosite:spotify"),
            )
        },
        CoreRuleTemplate(
            id = "block-quic",
            titleEn = "Block QUIC (force TLS)",
            titleRu = "Блокировать QUIC (только TLS)",
        ) {
            RoutingRule(name = "Block QUIC", target = RuleTarget.Block, port = "443", network = "udp")
        },
        CoreRuleTemplate(
            id = "lan-direct",
            titleEn = "LAN direct",
            titleRu = "LAN напрямую",
        ) {
            RoutingRule(name = "LAN direct", target = RuleTarget.Direct, ips = RoutingPreset.PRIVATE_CIDRS)
        },
    )
}

/**
 * One-click service presets shown directly above the custom rules list, matching
 * veil-macos QuickRulePreset.all.
 *
 * Where a service needs both domain and IP matching (Telegram, Russian sites),
 * separate rules are emitted so veil-core's AND-within-rule semantics still match
 * raw IP connections and domain-only connections independently.
 */
data class QuickRulePreset(
    val id: String,
    val labelEn: String,
    val labelRu: String,
    val ruleNames: List<String>,
    val makeRules: () -> List<RoutingRule>,
) {
    fun isActive(rules: List<RoutingRule>): Boolean =
        rules.any { it.name in ruleNames }

    fun toggle(rules: List<RoutingRule>): List<RoutingRule> =
        if (isActive(rules)) {
            rules.filterNot { it.name in ruleNames }
        } else {
            rules + makeRules()
        }

    companion object {
        val all: List<QuickRulePreset> = listOf(
            QuickRulePreset(
                id = "ai",
                labelEn = "OpenAI + Claude + Gemini",
                labelRu = "OpenAI + Claude + Gemini",
                ruleNames = listOf("AI (OpenAI, Claude, Gemini)"),
            ) {
                listOf(
                    RoutingRule(
                        name = "AI (OpenAI, Claude, Gemini)",
                        target = RuleTarget.Proxy,
                        domains = listOf(
                            "openai.com", "chatgpt.com", "oaistatic.com", "oaiusercontent.com",
                            "anthropic.com", "claude.ai", "claudeusercontent.com",
                            "gemini.google.com", "aistudio.google.com", "generativelanguage.googleapis.com",
                        ),
                    ),
                )
            },
            QuickRulePreset(
                id = "youtube",
                labelEn = "YouTube",
                labelRu = "YouTube",
                ruleNames = listOf("YouTube"),
            ) {
                listOf(
                    RoutingRule(
                        name = "YouTube",
                        target = RuleTarget.Proxy,
                        domains = listOf("youtube.com", "youtu.be", "googlevideo.com", "ytimg.com", "ggpht.com"),
                    ),
                )
            },
            QuickRulePreset(
                id = "discord",
                labelEn = "Discord",
                labelRu = "Discord",
                ruleNames = listOf("Discord"),
            ) {
                listOf(
                    RoutingRule(
                        name = "Discord",
                        target = RuleTarget.Proxy,
                        domains = listOf("discord.com", "discord.gg", "discordapp.com", "discordapp.net", "discord.media"),
                    ),
                )
            },
            QuickRulePreset(
                id = "instagram",
                labelEn = "Instagram",
                labelRu = "Instagram",
                ruleNames = listOf("Instagram"),
            ) {
                listOf(
                    RoutingRule(
                        name = "Instagram",
                        target = RuleTarget.Proxy,
                        domains = listOf("instagram.com", "cdninstagram.com"),
                    ),
                )
            },
            QuickRulePreset(
                id = "twitch",
                labelEn = "Twitch",
                labelRu = "Twitch",
                ruleNames = listOf("Twitch"),
            ) {
                listOf(
                    RoutingRule(
                        name = "Twitch",
                        target = RuleTarget.Proxy,
                        domains = listOf("twitch.tv", "ttvnw.net", "jtvnw.net"),
                    ),
                )
            },
            QuickRulePreset(
                id = "telegram",
                labelEn = "Telegram",
                labelRu = "Telegram",
                ruleNames = listOf("Telegram", "Telegram (IP)"),
            ) {
                listOf(
                    RoutingRule(
                        name = "Telegram",
                        target = RuleTarget.Proxy,
                        domains = listOf("telegram.org", "t.me", "tdesktop.com"),
                    ),
                    RoutingRule(
                        name = "Telegram (IP)",
                        target = RuleTarget.Proxy,
                        ips = listOf(
                            "91.108.4.0/22", "91.108.8.0/22", "91.108.12.0/22",
                            "91.108.16.0/22", "91.108.20.0/22", "91.108.56.0/22",
                            "149.154.160.0/20",
                        ),
                    ),
                )
            },
            QuickRulePreset(
                id = "twitter",
                labelEn = "X / Twitter",
                labelRu = "X / Twitter",
                ruleNames = listOf("X / Twitter"),
            ) {
                listOf(
                    RoutingRule(
                        name = "X / Twitter",
                        target = RuleTarget.Proxy,
                        domains = listOf("x.com", "twitter.com", "twimg.com", "t.co"),
                    ),
                )
            },
            QuickRulePreset(
                id = "ru-direct",
                labelEn = "Russian sites (Direct)",
                labelRu = "Российские сайты (напрямую)",
                ruleNames = listOf("Russian sites (Direct)", "Russian IPs (Direct)"),
            ) {
                listOf(
                    RoutingRule(
                        name = "Russian sites (Direct)",
                        target = RuleTarget.Direct,
                        domains = listOf("geosite:category-ru", "ru", "xn--p1ai"),
                    ),
                    RoutingRule(
                        name = "Russian IPs (Direct)",
                        target = RuleTarget.Direct,
                        ips = listOf("geoip:ru"),
                    ),
                )
            },
            QuickRulePreset(
                id = "torrents",
                labelEn = "Torrents (Direct)",
                labelRu = "Торренты (напрямую)",
                ruleNames = listOf("Torrents (Direct)"),
            ) {
                listOf(
                    RoutingRule(
                        name = "Torrents (Direct)",
                        target = RuleTarget.Direct,
                        protocols = listOf("bittorrent"),
                    ),
                )
            },
        )
    }
}
