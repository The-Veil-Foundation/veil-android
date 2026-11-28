package dev.local.veil.platform

import android.content.Context
import dev.local.veil.core.CoreEngine
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.SingboxConfig
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.XrayConfig
import dev.local.veil.core.xrayCompatible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal class AndroidTunnelConfig(private val geoDirectory: String, private val logFile: String) {
    val hasGeoAssets: Boolean
        get() = listOf("geoip.dat", "geosite.dat").all { File(geoDirectory, it).length() > 0 }

    suspend fun build(server: ProxyConfig, options: TunnelOptions, engine: CoreEngine): String {
        check(XrayBridge.available || SingboxBridge.available) { "ядро не подключено к сборке" }
        check(engine != CoreEngine.SING_BOX || SingboxBridge.available) {
            "Для ${server.proto.wire} нужно ядро sing-box — оно ещё не подключено к сборке"
        }
        check(engine != CoreEngine.XRAY || server.xrayCompatible) {
            "Протокол ${server.proto.wire} не поддерживается Xray"
        }
        val effective = options.copy(
            logFile = logFile.takeIf { it.isNotEmpty() } ?: options.logFile,
            geoAvailable = hasGeoAssets,
            clashSecret = clashSecret,
        )
        return configFor(server, effective, engine)
    }

    private suspend fun configFor(
        server: ProxyConfig,
        options: TunnelOptions,
        engine: CoreEngine,
    ): String {
        if (engine == CoreEngine.XRAY) {
            val activeRules = options.rules.filter { it.enabled && it.hasMatcher }
            require(activeRules.none { it.xrayRule() == null }) {
                "В правилах есть условия, которые Xray не поддерживает. Уберите условия приложений, rule-set или инверсию."
            }
            require(options.geoAvailable || activeRules.none { rule ->
                rule.domains.any { it.startsWith("geosite:", ignoreCase = true) && it != "geosite:private" } ||
                    rule.ips.any { it.startsWith("geoip:", ignoreCase = true) && it != "geoip:private" }
            }) { "Геобазы ещё не загружены. Откройте «Маршрут» → «Геобазы» и завершите загрузку." }
        }
        return when (engine) {
            CoreEngine.SING_BOX -> SingboxConfig.build(server, options).toString()
            else -> resolveEndpoints(XrayConfig.json(server, options))
        }
    }

    fun prepareLog(engine: CoreEngine) {
        if (logFile.isEmpty()) return
        if (engine == CoreEngine.SING_BOX) SingboxBridge.prepareLog(logFile) else XrayBridge.prepareLog(logFile)
    }

    suspend fun resolveEndpoints(configJson: String, dump: Boolean = true): String =
        withContext(Dispatchers.IO) {
            val resolved = EndpointResolver.apply(configJson)

            if (dump && logFile.isNotEmpty()) runCatching {
                val file = File(logFile)
                file.parentFile?.mkdirs()
                File(file.parentFile, "xray.config.json").writeText(resolved)
            }
            val broken = EndpointResolver.unresolvedHosts(resolved)
            if (broken.isNotEmpty()) {
                android.util.Log.e("VeilXray", "не разрешились адреса узлов: $broken")
            }
            resolved
        }

    companion object {
        private val clashSecret = java.math.BigInteger(128, java.security.SecureRandom()).toString(16)

        fun geoDirectory(context: Context): File = File(context.filesDir, "geo").apply { mkdirs() }

        fun logFile(context: Context): File =
            File(context.getExternalFilesDir(null) ?: context.filesDir, "xray.log")
    }
}
