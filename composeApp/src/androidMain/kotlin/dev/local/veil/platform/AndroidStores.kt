package dev.local.veil.platform

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dev.local.veil.core.AppSettings
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.Subscription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.net.InetSocketAddress
import java.net.Socket

class AndroidSettingsStore(context: Context) : SettingsStore {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("veil", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    @Volatile
    private var cached: AppSettings? = null

    override fun load(): AppSettings {
        cached?.let { return it }
        val loaded = runCatching {
            prefs.getString(KEY, null)?.let { json.decodeFromString(AppSettings.serializer(), it) }
        }.getOrNull() ?: AppSettings()
        cached = loaded
        return loaded
    }

    override fun save(settings: AppSettings) {
        val previous = cached ?: load()
        cached = settings
        val notificationChanged = previous.liveNotification != settings.liveNotification
        prefs.edit().putString(KEY, json.encodeToString(AppSettings.serializer(), settings)).apply()
        if (previous.annotations != settings.annotations || previous.groups != settings.groups ||
            previous.backgroundMode != settings.backgroundMode || previous.backgroundPhotoVersion != settings.backgroundPhotoVersion ||
            previous.appearance != settings.appearance || previous.pitchBlack != settings.pitchBlack
        ) dev.local.veil.controls.VeilVpnWidget.refresh(appContext)
        if (notificationChanged) VeilVpnService.updateNotification(appContext, settings.liveNotification)
    }

    private companion object {
        const val KEY = "settings_v2"
    }
}

class AndroidPackageLister(context: Context) : PackageLister {
    private val packageManager = context.packageManager
    private val selfPackage = context.packageName

    override suspend fun installedApps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val launchable = HashSet<String>()
        collectPackages(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), launchable)
        collectPackages(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_INFO), launchable)
        collectPackages(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), launchable)

        val apps: List<ApplicationInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledApplications(0)
        }

        apps.asSequence()
            .filter { it.packageName != selfPackage && it.packageName in launchable }
            .map {
                AppEntry(
                    packageName = it.packageName,
                    label = packageManager.getApplicationLabel(it).toString(),
                    isSystem = (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    private fun collectPackages(intent: Intent, out: MutableSet<String>) {
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
        for (info in resolved) {
            info.activityInfo?.packageName?.let { out.add(it) }
        }
    }

    override suspend fun icon(packageName: String): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            packageManager.getApplicationIcon(packageName).toBitmap(112, 112).asImageBitmap()
        }.getOrNull()
    }
}

class AndroidPinger : Pinger {
    override suspend fun ping(server: ProxyConfig, timeoutMs: Int): Int? = withContext(Dispatchers.IO) {
        val started = System.nanoTime()
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(server.address, server.port), timeoutMs)
            }
            ((System.nanoTime() - started) / 1_000_000L).toInt()
        }.getOrNull()
    }

    override suspend fun icmp(server: ProxyConfig, timeoutMs: Int): Int? = withContext(Dispatchers.IO) {
        var process: Process? = null
        runCatching {
            val seconds = ((timeoutMs + 999) / 1000).coerceAtLeast(1).toString()
            val family = if (':' in server.address) "-6" else "-4"
            process = ProcessBuilder(
                "ping", family, "-n", "-c", "2", "-W", seconds, "-w", (seconds.toInt() + 1).toString(), server.address,
            ).redirectErrorStream(true).start()
            val output = process!!.inputStream.bufferedReader().readText()
            process!!.waitFor()
            Regex("""time[=<]\s*([0-9.]+)\s*ms""")
                .findAll(output)
                .mapNotNull { it.groupValues[1].toDoubleOrNull() }
                .minOrNull()
                ?.let { Math.round(it).toInt().coerceAtLeast(1) }
        }.also { process?.destroy() }.getOrNull()
    }
}

class AndroidSubscriptionStore(context: Context) {
    private val prefs = context.getSharedPreferences("veil", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(Subscription.serializer())

    fun load(): List<Subscription> = runCatching {
        prefs.getString("subscriptions", null)?.let { json.decodeFromString(serializer, it) }
    }.getOrNull().orEmpty()

    fun save(items: List<Subscription>) {
        prefs.edit().putString("subscriptions", json.encodeToString(serializer, items)).apply()
    }
}
