package com.unsplice

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.MessageDigest

internal fun stableHash(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

object DefaultSubscription {
    const val NEWS_JUNKIE_FEED_URL =
        "https://www.omnycontent.com/d/playlist/98a2599f-cd9b-4f2a-9be4-b22c00e585f2/cf386c8a-37eb-415e-abd5-b32f0124a981/5183d8e7-a5ca-40e2-9641-b32f0124a98b/podcast.rss"
    const val NEWS_JUNKIE_TITLE = "The News Junkie"

    suspend fun subscribeFeed(
        url: String,
        dao: LibraryDao,
        fetcher: suspend (String) -> Feed = { fetchFeed(it) }
    ): String = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        val feed = fetcher(trimmed)
        val podcastId = stableHash(trimmed)
        val old = dao.podcast(podcastId)
        dao.savePodcast(
            old?.copy(
                title = feed.title.ifEmpty { NEWS_JUNKIE_TITLE },
                feedUrl = trimmed,
                artworkUrl = feed.artworkUrl ?: old.artworkUrl
            ) ?: Podcast(podcastId, feed.title.ifEmpty { NEWS_JUNKIE_TITLE }, trimmed, true, feed.artworkUrl)
        )
        for (item in feed.episodes) {
            val id = stableHash("$podcastId\u0000${item.id}")
            val existing = dao.episode(id)
            dao.saveEpisode(
                existing?.copy(
                    title = item.title,
                    audioUrl = item.audioUrl,
                    chaptersUrl = item.chaptersUrl ?: existing.chaptersUrl,
                    publishedAt = item.publishedAt,
                    description = item.description ?: existing.description,
                    durationMs = existing.durationMs ?: item.durationMs,
                    transcriptUrl = item.transcriptUrl ?: existing.transcriptUrl,
                    transcriptType = item.transcriptType ?: existing.transcriptType,
                    rssDurationMs = item.durationMs ?: existing.rssDurationMs,
                    pscChaptersJson = item.pscChaptersJson ?: existing.pscChaptersJson
                ) ?: Episode(
                    id,
                    podcastId,
                    item.title,
                    item.audioUrl,
                    chaptersUrl = item.chaptersUrl,
                    publishedAt = item.publishedAt,
                    description = item.description,
                    durationMs = item.durationMs,
                    transcriptUrl = item.transcriptUrl,
                    transcriptType = item.transcriptType,
                    rssDurationMs = item.durationMs,
                    pscChaptersJson = item.pscChaptersJson
                )
            )
        }
        podcastId
    }

    suspend fun refreshMissingArtwork(context: Context, dao: LibraryDao) =
        refreshMissingArtwork(context.getSharedPreferences("artwork_refresh", Context.MODE_PRIVATE), dao)

    suspend fun refreshMissingArtwork(
        prefs: SharedPreferences,
        dao: LibraryDao,
        now: Long = System.currentTimeMillis(),
        fetcher: suspend (String) -> Feed = { fetchFeed(it) }
    ) = withContext(Dispatchers.IO) {
        for (podcast in dao.observePodcasts().first()) {
            if (podcast.artworkUrl != null) continue
            val checkedAt = prefs.getLong(podcast.id, 0L)
            if (checkedAt > 0 && now >= checkedAt && now - checkedAt < 7 * 24 * 60 * 60 * 1000L) continue
            try {
                val artwork = fetcher(podcast.feedUrl).artworkUrl
                if (artwork != null) dao.setArtworkIfMissing(podcast.id, artwork)
                else prefs.edit().putLong(podcast.id, now).apply()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Retry failed feed requests on the next launch.
                AppLog.w(TAG, "Could not refresh artwork for ${podcast.title}", e)
            }
        }
    }

    suspend fun refreshFeeds(context: Context, dao: LibraryDao) =
        refreshFeeds(context.getSharedPreferences("feed_refresh", Context.MODE_PRIVATE), dao)

    /** Fetches new episodes for every subscription, at most once per [minIntervalMs] per launch. */
    suspend fun refreshFeeds(
        prefs: SharedPreferences,
        dao: LibraryDao,
        now: Long = System.currentTimeMillis(),
        minIntervalMs: Long = 15 * 60 * 1000L,
        fetcher: suspend (String) -> Feed = { fetchFeed(it) }
    ) = withContext(Dispatchers.IO) {
        val last = prefs.getLong("last", 0L)
        if (last > 0 && now >= last && now - last < minIntervalMs) return@withContext
        prefs.edit().putLong("last", now).apply()
        var failures = 0
        for (podcast in dao.observePodcasts().first()) {
            try {
                subscribeFeed(podcast.feedUrl, dao, fetcher)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A feed that is down keeps its episodes until the next refresh.
                failures++
                AppLog.w(TAG, "Could not refresh feed ${podcast.title}", e)
            }
        }
        if (failures > 0) {
            Notices.show("$failures feed${if (failures == 1) "" else "s"} could not be refreshed", NoticeKind.Error)
        }
    }

    suspend fun ensureDefaultSubscribed(
        context: Context,
        dao: LibraryDao,
        fetcher: suspend (String) -> Feed = { fetchFeed(it) }
    ) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("app_defaults", Context.MODE_PRIVATE)
        ensureDefaultSubscribed(prefs, dao, fetcher)
    }

    suspend fun ensureDefaultSubscribed(
        prefs: SharedPreferences,
        dao: LibraryDao,
        fetcher: suspend (String) -> Feed = { fetchFeed(it) }
    ) = withContext(Dispatchers.IO) {
        if (prefs.getBoolean("news_junkie_subscribed", false)) return@withContext
        val podcastId = stableHash(NEWS_JUNKIE_FEED_URL)
        if (dao.podcast(podcastId) == null) {
            dao.savePodcast(Podcast(podcastId, NEWS_JUNKIE_TITLE, NEWS_JUNKIE_FEED_URL, true))
        }
        try {
            subscribeFeed(NEWS_JUNKIE_FEED_URL, dao, fetcher)
            prefs.edit().putBoolean("news_junkie_subscribed", true).apply()
        } catch (e: Exception) {
            AppLog.w(TAG, "Could not subscribe to the default feed", e)
        }
    }

    private const val TAG = "DefaultSubscription"
}
