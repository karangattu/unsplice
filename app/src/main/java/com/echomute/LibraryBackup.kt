package com.echomute

import org.json.JSONArray
import org.json.JSONObject

/**
 * A portable snapshot of subscriptions and listening state. Episode rows are matched back to the
 * library by feed URL plus audio URL (or title), so a backup survives reinstalls and feed edits.
 */
data class LibraryBackup(
    val exportedAt: Long,
    val podcasts: List<BackupPodcast>,
    val episodes: List<BackupEpisode>
)

data class BackupPodcast(
    val title: String,
    val feedUrl: String,
    val autoSkip: Boolean,
    val artworkUrl: String?
)

data class BackupEpisode(
    val podcastFeedUrl: String,
    val audioUrl: String,
    val title: String,
    val positionMs: Long,
    val finished: Boolean,
    val starred: Boolean,
    val archived: Boolean,
    val durationMs: Long?
)

const val LIBRARY_BACKUP_VERSION = 1

fun buildLibraryBackup(
    podcasts: List<Podcast>,
    episodes: List<Episode>,
    exportedAt: Long = System.currentTimeMillis()
): String {
    val feedById = podcasts.associate { it.id to it.feedUrl }
    val podcastArray = JSONArray()
    for (podcast in podcasts) {
        podcastArray.put(JSONObject().apply {
            put("title", podcast.title)
            put("feedUrl", podcast.feedUrl)
            put("autoSkip", podcast.autoSkip)
            if (podcast.artworkUrl != null) put("artworkUrl", podcast.artworkUrl)
        })
    }
    val episodeArray = JSONArray()
    for (episode in episodes) {
        // Only state worth restoring: untouched episodes would just add noise.
        if (episode.positionMs == 0L && !episode.finished && !episode.starred && !episode.archived) continue
        val feedUrl = feedById[episode.podcastId] ?: continue
        episodeArray.put(JSONObject().apply {
            put("podcastFeedUrl", feedUrl)
            put("audioUrl", episode.audioUrl)
            put("title", episode.title)
            put("positionMs", episode.positionMs)
            put("finished", episode.finished)
            put("starred", episode.starred)
            put("archived", episode.archived)
            episode.durationMs?.let { put("durationMs", it) }
        })
    }
    return JSONObject().apply {
        put("version", LIBRARY_BACKUP_VERSION)
        put("exportedAt", exportedAt)
        put("podcasts", podcastArray)
        put("episodes", episodeArray)
    }.toString(2)
}

fun parseLibraryBackup(json: String): LibraryBackup? = try {
    val root = JSONObject(json)
    if (root.optInt("version", 0) != LIBRARY_BACKUP_VERSION) {
        AppLog.w(TAG, "Unsupported backup version ${root.optInt("version", 0)}")
        null
    } else {
        val podcasts = ArrayList<BackupPodcast>()
        root.optJSONArray("podcasts")?.let { array ->
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val feedUrl = item.optString("feedUrl").trim()
                if (feedUrl.isEmpty()) continue
                podcasts.add(
                    BackupPodcast(
                        title = item.optString("title").ifEmpty { feedUrl },
                        feedUrl = feedUrl,
                        autoSkip = item.optBoolean("autoSkip", true),
                        artworkUrl = item.optString("artworkUrl").takeIf { it.isNotEmpty() }
                    )
                )
            }
        }
        val episodes = ArrayList<BackupEpisode>()
        root.optJSONArray("episodes")?.let { array ->
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val feedUrl = item.optString("podcastFeedUrl").trim()
                if (feedUrl.isEmpty()) continue
                episodes.add(
                    BackupEpisode(
                        podcastFeedUrl = feedUrl,
                        audioUrl = item.optString("audioUrl"),
                        title = item.optString("title"),
                        positionMs = item.optLong("positionMs", 0L).coerceAtLeast(0L),
                        finished = item.optBoolean("finished", false),
                        starred = item.optBoolean("starred", false),
                        archived = item.optBoolean("archived", false),
                        durationMs = item.optLong("durationMs", -1L).takeIf { it >= 0L }
                    )
                )
            }
        }
        LibraryBackup(root.optLong("exportedAt", 0L), podcasts, episodes)
    }
} catch (e: Exception) {
    AppLog.w(TAG, "Could not read library backup", e)
    null
}

/**
 * Returns episodes with restored progress/star/archive state. Matches by audio URL first (a feed
 * can retitle an episode) and by title second, always within the same podcast.
 */
fun matchBackupEpisodes(
    backup: LibraryBackup,
    podcasts: List<Podcast>,
    episodes: List<Episode>
): List<Episode> {
    val podcastByFeed = podcasts.associateBy { it.feedUrl.trim() }
    val byAudioUrl = episodes.associateBy { it.audioUrl }
    val byPodcastTitle = episodes.groupBy { it.podcastId to it.title }
    val restored = LinkedHashMap<String, Episode>()
    for (saved in backup.episodes) {
        val podcast = podcastByFeed[saved.podcastFeedUrl] ?: continue
        val match = byAudioUrl[saved.audioUrl]?.takeIf { it.podcastId == podcast.id }
            ?: byPodcastTitle[podcast.id to saved.title]?.firstOrNull()
            ?: continue
        restored[match.id] = match.copy(
            positionMs = saved.positionMs,
            finished = saved.finished,
            starred = saved.starred,
            archived = saved.archived,
            durationMs = match.durationMs ?: saved.durationMs
        )
    }
    return restored.values.toList()
}

private const val TAG = "LibraryBackup"
