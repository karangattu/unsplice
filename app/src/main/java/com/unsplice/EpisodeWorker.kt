package com.unsplice

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

fun shouldDeferAnalysis(charging: Boolean, audioPlaying: Boolean) = !charging && audioPlaying

class EpisodeWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val episodeId: String? get() = inputData.getString("episodeId")

    private fun ensureChannel() {
        applicationContext.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("downloads", "Podcast downloads", NotificationManager.IMPORTANCE_LOW))
    }

    /** The ongoing notification shown while an episode downloads and is scanned. */
    private fun foregroundInfo(title: String, progress: EpisodeProgress): ForegroundInfo {
        ensureChannel()
        val openApp = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelWork = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        return ForegroundInfo(
            episodeId?.hashCode() ?: 0,
            NotificationCompat.Builder(applicationContext, "downloads")
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(progress.summary())
                .setContentIntent(openApp)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelWork)
                .setProgress(100, progress.percent?.coerceIn(0, 100) ?: 0, progress.percent == null)
                .setOnlyAlertOnce(true)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setOngoing(true).build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    /** Expedited work asks for this before [doWork] runs, so it must not depend on the database. */
    override suspend fun getForegroundInfo(): ForegroundInfo =
        foregroundInfo("Preparing podcast", EpisodeProgress("Getting episode ready"))

    override suspend fun doWork(): Result {
        val episodeId = episodeId ?: run {
            AppLog.w("EpisodeWorker", "Download work started without an episode id")
            return Result.failure()
        }
        setForeground(foregroundInfo("Preparing podcast", EpisodeProgress("Getting episode ready")))
        return try {
            val dao = LibraryDatabase.get(applicationContext).library()
            val title = dao.episode(episodeId)?.title?.takeIf { it.isNotBlank() } ?: "Preparing podcast"
            coroutineScope {
                val observer = launch {
                    try {
                        EpisodeProgressTracker.observe(episodeId).collect { progress ->
                            if (progress != null) setForeground(foregroundInfo(title, progress))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // A notification update must not interrupt the download.
                    }
                }
                try { processEpisode(applicationContext, dao, episodeId) }
                finally { observer.cancelAndJoin() }
            }
            if (inputData.getBoolean(ANNOUNCE, false)) announceResult(dao, episodeId)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: java.io.IOException) {
            AppLog.w("EpisodeWorker", "Download failed for $episodeId (attempt $runAttemptCount)", e)
            if (runAttemptCount < 3) Result.retry() else {
                Notices.show("Could not download the episode. Check your connection and retry.", NoticeKind.Error)
                Result.failure()
            }
        } catch (e: Exception) {
            AppLog.e("EpisodeWorker", "Preparing $episodeId failed", e)
            Notices.show("Could not prepare the episode: ${e.message ?: "unknown error"}", NoticeKind.Error)
            Result.failure()
        }
    }

    /** Tells the user what the scan found, for downloads they asked about (see [ANNOUNCE]). */
    private suspend fun announceResult(dao: LibraryDao, episodeId: String) {
        val title = dao.episode(episodeId)?.title?.takeIf { it.isNotBlank() } ?: "Episode"
        val breaks = dao.segments(episodeId).size
        Notices.show(
            if (breaks == 0) "No ads found in $title" else "$title: $breaks ad break${if (breaks == 1) "" else "s"} found",
            if (breaks == 0) NoticeKind.Info else NoticeKind.Success
        )
    }

    companion object {
        /** Work input flag: report the scan result to the user once the download finishes. */
        const val ANNOUNCE = "announce"
    }
}
