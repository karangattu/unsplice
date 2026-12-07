package com.unsplice

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Launchers for OPML subscription transfer and the JSON library backup. */
internal class LibraryTransferActions(
    val exportSubscriptions: () -> Unit,
    val importSubscriptions: () -> Unit,
    val exportBackup: () -> Unit,
    val restoreBackup: () -> Unit
)

/**
 * Wires the four document pickers used by Settings. Keeping the file handling here leaves
 * MainActivity with the app state it owns instead of the whole import/export flow.
 */
@Composable
internal fun rememberLibraryTransferActions(
    dao: LibraryDao,
    podcasts: List<Podcast>,
    allEpisodes: List<Episode>
): LibraryTransferActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun writeToUri(uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    suspend fun readFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
    }

    val exportOpmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-opml")) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = buildOpml(podcasts)
                withContext(Dispatchers.IO) { writeToUri(uri, text) }
                Notices.show("Subscriptions exported", NoticeKind.Success)
            } catch (e: Exception) {
                Notices.show("Export failed: ${e.message ?: "could not write the file"}", NoticeKind.Error)
            }
        }
    }
    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = buildLibraryBackup(podcasts, allEpisodes)
                withContext(Dispatchers.IO) { writeToUri(uri, text) }
                Notices.show("Library backup exported", NoticeKind.Success)
            } catch (e: Exception) {
                Notices.show("Export failed: ${e.message ?: "could not write the file"}", NoticeKind.Error)
            }
        }
    }
    val importOpmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val subscriptions = parseOpml(readFromUri(uri))
                if (subscriptions.isEmpty()) {
                    Notices.show("No subscriptions found in that file", NoticeKind.Info)
                } else {
                    var imported = 0
                    var failed = 0
                    for (subscription in subscriptions) {
                        try {
                            DefaultSubscription.subscribeFeed(subscription.feedUrl, dao)
                            imported++
                        } catch (e: Exception) {
                            failed++
                            AppLog.w("LibraryTransfer", "Could not import ${subscription.feedUrl}", e)
                        }
                    }
                    Notices.show(
                        "Imported $imported subscription${if (imported == 1) "" else "s"}${if (failed > 0) ", $failed failed" else ""}",
                        if (failed > 0) NoticeKind.Error else NoticeKind.Success
                    )
                }
            } catch (e: Exception) {
                Notices.show("Import failed: ${e.message ?: "could not read the file"}", NoticeKind.Error)
            }
        }
    }
    val restoreBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val backup = parseLibraryBackup(readFromUri(uri))
                if (backup == null) {
                    Notices.show("That file is not an Unsplice backup", NoticeKind.Error)
                } else {
                    var feeds = 0
                    for (saved in backup.podcasts) {
                        try {
                            DefaultSubscription.subscribeFeed(saved.feedUrl, dao)
                            feeds++
                        } catch (e: Exception) {
                            AppLog.w("LibraryTransfer", "Could not restore ${saved.feedUrl}", e)
                        }
                    }
                    val restoredPodcasts = dao.observePodcasts().first()
                    val restoredEpisodes = dao.observeAllEpisodes().first()
                    val updates = matchBackupEpisodes(backup, restoredPodcasts, restoredEpisodes)
                    for (episode in updates) dao.saveEpisode(episode)
                    Notices.show(
                        "Restored ${updates.size} episode${if (updates.size == 1) "" else "s"} from $feeds show${if (feeds == 1) "" else "s"}",
                        if (feeds == 0) NoticeKind.Error else NoticeKind.Success
                    )
                }
            } catch (e: Exception) {
                Notices.show("Restore failed: ${e.message ?: "could not read the file"}", NoticeKind.Error)
            }
        }
    }

    return LibraryTransferActions(
        exportSubscriptions = { exportOpmlLauncher.launch("unsplice-subscriptions.opml") },
        importSubscriptions = { importOpmlLauncher.launch(arrayOf("*/*")) },
        exportBackup = { exportBackupLauncher.launch("unsplice-backup.json") },
        restoreBackup = { restoreBackupLauncher.launch(arrayOf("*/*")) }
    )
}
