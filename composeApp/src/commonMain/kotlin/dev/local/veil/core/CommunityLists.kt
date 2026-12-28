package dev.local.veil.core

data class CommunityList(
    val id: String,
    val title: String,
    val titleRu: String,
    val category: CommunityCategory,
    val domainPath: String,
    val ipv4Path: String? = null,
    val ipv6Path: String? = null,
) {
    fun title(language: AppLanguage): String =
        if (language == AppLanguage.RU) titleRu else title
}

enum class CommunityCategory {
    REGION,
    SERVICE,
    CONTENT,
}

object CommunityCatalog {
    const val REPOSITORY = "itdoginfo/allow-domains"
    const val BRANCH = "main"
    const val HOMEPAGE = "https://github.com/itdoginfo/allow-domains"

    fun rawUrl(path: String): String =
        "https://raw.githubusercontent.com/$REPOSITORY/$BRANCH/$path"

    /** Full catalog matching veil-macos CommunityListCatalog.all, with Russia inside first. */
    val all: List<CommunityList> = listOf(
        // Regions
        CommunityList("ru-inside", "Russia inside", "Россия внутри", CommunityCategory.REGION, "Russia/inside-raw.lst"),
        CommunityList("ru-outside", "Russia outside", "Россия снаружи", CommunityCategory.REGION, "Russia/outside-raw.lst"),
        CommunityList("ua-inside", "Ukraine", "Украина", CommunityCategory.REGION, "Ukraine/inside-raw.lst"),

        // Services
        CommunityList("youtube", "YouTube", "YouTube", CommunityCategory.SERVICE, "Services/youtube.lst"),
        CommunityList(
            "telegram", "Telegram", "Telegram", CommunityCategory.SERVICE,
            "Services/telegram.lst", "Subnets/IPv4/telegram.lst", "Subnets/IPv6/telegram.lst",
        ),
        CommunityList(
            "discord", "Discord", "Discord", CommunityCategory.SERVICE,
            "Services/discord.lst", "Subnets/IPv4/discord.lst", "Subnets/IPv6/discord.lst",
        ),
        CommunityList(
            "meta", "Meta", "Meta", CommunityCategory.SERVICE,
            "Services/meta.lst", "Subnets/IPv4/meta.lst", "Subnets/IPv6/meta.lst",
        ),
        CommunityList(
            "twitter", "Twitter (X)", "Twitter (X)", CommunityCategory.SERVICE,
            "Services/twitter.lst", "Subnets/IPv4/twitter.lst", "Subnets/IPv6/twitter.lst",
        ),
        CommunityList("tiktok", "TikTok", "TikTok", CommunityCategory.SERVICE, "Services/tiktok.lst"),
        CommunityList("google-ai", "Google AI", "Google AI", CommunityCategory.SERVICE, "Services/google_ai.lst"),
        CommunityList(
            "cloudflare", "Cloudflare", "Cloudflare", CommunityCategory.SERVICE,
            "Services/cloudflare.lst", "Subnets/IPv4/cloudflare.lst", "Subnets/IPv6/cloudflare.lst",
        ),

        // Categories
        CommunityList("geoblock", "Geo Block", "Геоблок", CommunityCategory.CONTENT, "Categories/geoblock.lst"),
        CommunityList("block", "Block", "Блок", CommunityCategory.CONTENT, "Categories/block.lst"),
    )

    fun list(id: String): CommunityList? = all.firstOrNull { it.id == id }

    fun inCategory(category: CommunityCategory): List<CommunityList> =
        all.filter { it.category == category }
}
