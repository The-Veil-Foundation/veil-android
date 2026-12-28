package dev.local.veil.platform

import dev.local.veil.ui.tr

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import dev.local.veil.core.compatibleApkIndex
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class AndroidUpdateService(private val activity: ComponentActivity) : UpdateService {

    private val context = activity.applicationContext
    private val pingTracker by lazy {
        UpdatePingTracker(context.getSharedPreferences("veil", Context.MODE_PRIVATE))
    }
    private var installPermission: CompletableDeferred<Unit>? = null
    private val installPermissionLauncher =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            installPermission?.complete(Unit)
        }
    private val json = Json { ignoreUnknownKeys = true }

    override val currentVersion: String by lazy {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "0.0.0"
    }

    private val userAgent: String by lazy {
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" }
        "Veil/$currentVersion (Android ${Build.VERSION.SDK_INT}; $abi)"
    }

    override suspend fun latest(): Result<AppRelease?> = withContext(Dispatchers.IO) {
        if (!dev.local.veil.AppVersion.SELF_UPDATE_ENABLED) return@withContext Result.success(null)
        runCatching {
            val pingPeriods = UpdatePingTracker.periods(System.currentTimeMillis())
            val pingHeader = pingTracker.pendingHeader(pingPeriods)
            val body = runCatching {
                httpGet(PROXY_API, pingHeader).also { response ->
                    if (response != null && pingHeader != null) {
                        pingTracker.markCounted(pingPeriods)
                    }
                }
            }.getOrElse { httpGet(GITHUB_API) }
                ?: return@runCatching null
            val release = json.decodeFromString(ReleaseDto.serializer(), body)
            val version = release.tag.removePrefix("v").removePrefix("V")
            if (!isNewer(version, currentVersion)) return@runCatching null

            val apkIndex = compatibleApkIndex(
                release.assets.map { it.name },
                Build.SUPPORTED_ABIS.toList(),
            ) ?: return@runCatching null
            val apk = release.assets[apkIndex]

            AppRelease(
                version = version,
                notes = release.body.orEmpty().trim(),
                downloadUrl = apk.url,
                pageUrl = release.pageUrl,
                downloadSize = apk.size.takeIf { it > 0 },
            )
        }
    }

    override suspend fun download(
        release: AppRelease,
        onProgress: (Float) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!dev.local.veil.AppVersion.SELF_UPDATE_ENABLED) {
            return@withContext Result.failure(UnsupportedOperationException("Self-update disabled in this build"))
        }
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val cacheKey = MessageDigest.getInstance("SHA-256")
                .digest(release.downloadUrl.toByteArray()).joinToString("") { "%02x".format(it) }
            val target = File(dir, "$cacheKey.apk")
            val expectedSize = release.downloadSize
            if (target.isFile && target.length() > 0 && (expectedSize == null || target.length() == expectedSize)) {
                return@runCatching target.absolutePath
            }

            val staging = File.createTempFile("update-", ".part", dir)
            val connection = (URL(release.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
            }
            try {
                if (connection.responseCode !in 200..299) {
                    error(tr("GitHub ответил HTTP ${connection.responseCode}", "GitHub returned HTTP ${connection.responseCode}"))
                }
                val total = expectedSize ?: connection.contentLengthLong.takeIf { it > 0 }
                var copied = 0L
                connection.inputStream.use { input ->
                    staging.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (total != null) onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                check(copied > 0 && (total == null || copied == total)) { tr("APK скачан не полностью", "APK download is incomplete") }
                ensureActive()
                check(staging.renameTo(target)) { tr("Не удалось сохранить APK", "Could not save APK") }
                onProgress(1f)
                target.absolutePath
            } finally {
                connection.disconnect()
                staging.delete()
            }
        }
    }

    override suspend fun install(path: String): Result<UpdateInstallResult> = runCatching {
        check(dev.local.veil.AppVersion.SELF_UPDATE_ENABLED) { "Self-update disabled in this build" }
        val file = File(path)
        require(file.isFile) { tr("Файл обновления не найден", "Update file not found") }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
            val permission = CompletableDeferred<Unit>()
            installPermission = permission
            try {
                installPermissionLauncher.launch(settings)
                permission.await()
            } finally {
                installPermission = null
            }
            if (!context.packageManager.canRequestPackageInstalls()) {
                return@runCatching UpdateInstallResult.PERMISSION_DENIED
            }
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(intent)
        UpdateInstallResult.STARTED
    }

    override fun openSource() = openUrl(SOURCE_URL)

    override fun openUrl(url: String) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun httpGet(url: String, pingHeader: String? = null): String? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/vnd.github+json")
            if (!pingHeader.isNullOrEmpty()) {
                setRequestProperty(UpdatePingTracker.HEADER_NAME, pingHeader)
            }
        }
        return try {
            when (connection.responseCode) {
                200 -> connection.inputStream.bufferedReader().use { it.readText() }

                404 -> error(tr("Релизов на GitHub пока нет", "No GitHub releases found yet"))
                else -> error(tr("Сервер обновлений ответил HTTP ${connection.responseCode}", "Update server returned HTTP ${connection.responseCode}"))
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun isNewer(candidate: String, current: String): Boolean {
        fun parts(value: String) = value.split('-', '+').first()
            .split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (index in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrElse(index) { 0 }
            val right = b.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    @Serializable
    private data class ReleaseDto(
        @SerialName("tag_name") val tag: String,
        val body: String? = null,
        @SerialName("html_url") val pageUrl: String,
        val assets: List<AssetDto> = emptyList(),
    )

    @Serializable
    private data class AssetDto(
        val name: String,
        @SerialName("browser_download_url") val url: String,
        val size: Long = 0,
    )

    private companion object {
        const val PROXY_API = "https://veil-updates.faustyu.xyz/android/latest"
        const val GITHUB_API = "https://api.github.com/repos/The-Veil-Foundation/veil-android/releases/latest"
        const val SOURCE_URL = "https://github.com/The-Veil-Foundation/veil-android"
    }
}
