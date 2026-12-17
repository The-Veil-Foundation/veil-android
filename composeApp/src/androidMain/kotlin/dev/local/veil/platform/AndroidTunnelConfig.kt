package dev.local.veil.platform

import android.content.Context
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.SingboxConfig
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.XrayConfig
import dev.yzewe.rynet.core.Native
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.io.File

internal class AndroidTunnelConfig(private val geoDirectory: String, private val logFile: String) {
    private val hasGeoAssets: Boolean
        get() = listOf("geoip.dat", "geosite.dat").all { File(geoDirectory, it).length() > 0 }

    suspend fun build(server: ProxyConfig, options: TunnelOptions): String = withContext(Dispatchers.IO) {
        VeilCore.initialize()
        require(android.os.Build.VERSION.SDK_INT >= 29 || options.rules.none { it.enabled && it.processNames.isNotEmpty() }) {
            "Для правил по приложениям нужен Android 10 или новее"
        }
        val geoAvailable = hasGeoAssets
        require(geoAvailable || options.rules.none { rule ->
            rule.enabled && (rule.domains + rule.ips).any {
                (it.startsWith("geosite:") || it.startsWith("geoip:")) && !it.endsWith(":private")
            }
        }) { "Загрузите геобазы в настройках маршрутизации" }
        val effective = options.copy(logFile = logFile, geoAvailable = geoAvailable)
        val json = XrayConfig.build(server, effective) { node, tag ->
            val outbound = SingboxConfig.outbound(node, tag, options.fragment)
            Json.parseToJsonElement(Native.outbound(outbound.toString(), tag)).jsonObject
        }
        JsonObject(json + ("remarks" to JsonPrimitive(server.id))).toString()
    }

    companion object {
        fun profileId(config: JsonObject): String = config.getValue("remarks").jsonPrimitive.content
        fun profileId(config: String): String = profileId(Json.parseToJsonElement(config).jsonObject)

        fun geoDirectory(context: Context): File = File(context.filesDir, "geo").apply { mkdirs() }
        fun logFile(context: Context): File = File(context.getExternalFilesDir(null) ?: context.filesDir, "core.log")
    }
}
