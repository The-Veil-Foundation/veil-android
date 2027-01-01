package dev.local.veil.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class IpInfoResult(
    val ip: String,
    val country: String = "",
    val countryCode: String = "",
    val region: String = "",
    val city: String = "",
    val isp: String = "",
    val asn: String = "",
    val timezone: String = "",
    val viaVpn: Boolean = false,
    val latencyMs: Int? = null,
) {
    val locationLine: String
        get() = listOf(city, region, country)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")

    val providerLine: String
        get() = listOf(asn, isp)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" ")
}

data class ServiceProbeItem(
    val id: String,
    val name: String,
    val access: ServiceAccess,
    val latencyMs: Int? = null,
)

object IpInfoParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String, viaVpn: Boolean, latencyMs: Int? = null): IpInfoResult? {
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        // ipwho.is returns {"success": false, ...} on errors
        if (obj["success"]?.jsonPrimitive?.booleanOrNull == false) return null
        if (obj["error"]?.jsonPrimitive?.booleanOrNull == true) return null

        val ip = obj.str("ip") ?: obj.str("query") ?: return null
        val connection = obj["connection"] as? JsonObject
        val tzObj = obj["timezone"] as? JsonObject

        val countryCode = (obj.str("country_code") ?: obj.str("countryCode") ?: run {
            val c = obj.str("country").orEmpty()
            if (c.length == 2 && c.all { it.isLetter() }) c else null
        }).orEmpty().uppercase()

        val country = obj.str("country_name")
            ?: obj.str("country")?.takeUnless { it.length == 2 && it.equals(countryCode, ignoreCase = true) }
            ?: countryCode

        val region = obj.str("region") ?: obj.str("regionName") ?: ""
        val city = obj.str("city") ?: ""

        val rawOrg = obj.str("org").orEmpty()
        val rawAsn = connection?.get("asn")?.jsonPrimitive?.intOrNull?.let { "AS$it" }
            ?: obj.str("asn")
            ?: extractAsnPrefix(rawOrg)
            ?: ""

        val rawIsp = connection?.str("isp")
            ?: connection?.str("org")
            ?: obj.str("isp")
            ?: stripAsnPrefix(rawOrg)

        val timezone = tzObj?.str("id") ?: obj.str("timezone") ?: ""

        return IpInfoResult(
            ip = ip,
            country = country,
            countryCode = countryCode,
            region = region,
            city = city,
            isp = rawIsp,
            asn = rawAsn,
            timezone = timezone,
            viaVpn = viaVpn,
            latencyMs = latencyMs,
        )
    }

    private fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun extractAsnPrefix(org: String): String? {
        val token = org.trim().substringBefore(' ')
        return if (token.startsWith("AS", ignoreCase = true) && token.length > 2 && token.drop(2).all { it.isDigit() }) {
            token.uppercase()
        } else {
            null
        }
    }

    private fun stripAsnPrefix(org: String): String {
        val trimmed = org.trim()
        val asn = extractAsnPrefix(trimmed) ?: return trimmed
        return trimmed.removePrefix(asn).trim()
    }
}
