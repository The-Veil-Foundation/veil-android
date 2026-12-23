package dev.local.veil.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.local.veil.platform.AppContainer
import dev.local.veil.platform.UpdateInstallResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal class UpdateState(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val showBulletin: (String, BulletinKind) -> Unit,
) {
    var update by mutableStateOf<dev.local.veil.platform.AppRelease?>(null)
        private set
    var updateProgress by mutableStateOf<Float?>(null)
        private set
    var installingUpdate by mutableStateOf(false)
        private set
    var updateDownloaded by mutableStateOf(false)
        private set
    var updateError by mutableStateOf<String?>(null)
        private set
    private var updateCheckJob: Job? = null
    val appVersion: String get() = container.update.currentVersion

    fun checkUpdates(silent: Boolean = false) {
        if (updateCheckJob?.isActive == true || update != null || installingUpdate) return
        updateCheckJob = scope.launch {
            container.update.latest()
                .onSuccess { release ->
                    if (release != null) {
                        update = release
                    } else if (!silent) {
                        showBulletin(tr("Обновлений нет · версия $appVersion", "No updates · version $appVersion"), BulletinKind.SUCCESS)
                    }
                }
                .onFailure {
                    ensureActive()
                    if (!silent) {
                        val message = it.message ?: tr("Не удалось проверить обновления", "Could not check for updates")
                        showBulletin(message, BulletinKind.ERROR)
                    }
                }
        }
    }

    fun downloadUpdate() {
        val release = update ?: return
        if (installingUpdate) return
        installingUpdate = true
        updateError = null
        if (!updateDownloaded) updateProgress = 0f
        scope.launch {
            try {
                val path = container.update.download(release) { percent -> updateProgress = percent }
                    .getOrElse {
                        ensureActive()
                        updateError = it.message ?: tr("Не удалось скачать обновление", "Could not download the update")
                        return@launch
                    }
                updateDownloaded = true
                updateProgress = null
                val result = container.update.install(path).getOrElse {
                    ensureActive()
                    updateError = it.message ?: tr("Не удалось запустить установку", "Could not start the installation")
                    return@launch
                }
                if (result == UpdateInstallResult.STARTED) {
                    update = null
                    updateDownloaded = false
                } else {
                    updateError = tr("Разрешите установку из этого источника в настройках Android.", "Allow installs from this source in Android Settings.")
                }
            } finally {
                updateProgress = null
                installingUpdate = false
            }
        }
    }

    fun dismissUpdate() {
        if (installingUpdate) return
        update = null
        updateDownloaded = false
        updateError = null
    }

    fun openSource() = container.update.openSource()

    fun openUrl(url: String) = container.update.openUrl(url)

}
