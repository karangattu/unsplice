package com.unsplice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Observable state of the in-app APK update flow. */
internal class UpdateState(
    val update: AppRelease?,
    val download: UpdateDownload,
    val checking: Boolean,
    val status: String?,
    val startDownload: (AppRelease) -> Unit,
    val checkNow: () -> Unit,
    val checkOnLaunch: suspend () -> Unit
)

/**
 * Owns the GitHub release check, the APK download and its progress. The UI only sees the
 * resulting state, so MainActivity stays free of the update plumbing.
 */
@Composable
internal fun rememberUpdateState(): UpdateState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<AppRelease?>(null) }
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val downloadFlow = remember { MutableStateFlow(UpdateDownload()) }
    val download by downloadFlow.collectAsState()

    fun startDownload(release: AppRelease) {
        if (download.active) return
        downloadFlow.value = UpdateDownload(active = true)
        scope.launch {
            try {
                val file = updateApkFile(context, release)
                withContext(Dispatchers.IO) {
                    downloadUpdateApk(release.apkUrl, file) { done, total ->
                        downloadFlow.value = UpdateDownload(
                            active = true,
                            fraction = total.takeIf { it > 0 }?.let { (done.toFloat() / it).coerceIn(0f, 1f) }
                        )
                    }
                }
                withContext(Dispatchers.Main) { installUpdateApk(context, file) }
                downloadFlow.value = UpdateDownload()
            } catch (e: Exception) {
                downloadFlow.value = UpdateDownload()
                Notices.show("Update failed: ${e.message ?: "could not download the APK"}", NoticeKind.Error)
            }
        }
    }

    fun checkNow() {
        if (checking) return
        checking = true
        status = null
        scope.launch {
            when (val result = checkForUpdateNow(context)) {
                is UpdateCheckResult.Available -> {
                    update = result.release
                    status = "Unsplice v${result.release.version} is available"
                }
                UpdateCheckResult.UpToDate -> {
                    update = null
                    status = "You're up to date"
                }
                is UpdateCheckResult.Failed -> {
                    // A failed check must not hide an update we already know about.
                    status = "Could not check for updates: ${result.reason}"
                }
                UpdateCheckResult.Unavailable -> {
                    status = "Updates are only available in release builds"
                }
            }
            checking = false
        }
    }

    return UpdateState(
        update = update,
        download = download,
        checking = checking,
        status = status,
        startDownload = ::startDownload,
        checkNow = ::checkNow,
        checkOnLaunch = { update = checkForUpdate(context) }
    )
}
