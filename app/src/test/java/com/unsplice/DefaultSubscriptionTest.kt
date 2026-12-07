package com.unsplice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DefaultSubscriptionTest {

    private class FakeDao : LibraryDao {
        val podcasts = mutableMapOf<String, Podcast>()
        val episodes = mutableMapOf<String, Episode>()

        override suspend fun savePodcast(podcast: Podcast) { podcasts[podcast.id] = podcast }
        override suspend fun setArtworkIfMissing(id: String, url: String) {
            podcasts[id]?.takeIf { it.artworkUrl == null }?.let { podcasts[id] = it.copy(artworkUrl = url) }
        }
        override suspend fun saveEpisode(episode: Episode) { episodes[episode.id] = episode }
        override suspend fun saveSegments(segments: List<AdSegment>) {}
        override suspend fun saveFeedback(feedback: SegmentFeedback) {}
        override suspend fun saveLearnedAd(ad: LearnedAd) {}
        override suspend fun learnedAds(): List<LearnedAd> = emptyList()
        override suspend fun clearLearnedAds() {}
        override suspend fun feedbackCounts(): List<SourceActionCount> = emptyList()
        override fun observePodcasts(): Flow<List<Podcast>> = flowOf(podcasts.values.toList())
        override suspend fun podcast(id: String): Podcast? = podcasts[id]
        override fun observeEpisodes(id: String): Flow<List<Episode>> = flowOf(episodes.values.filter { it.podcastId == id })
        override fun observeAllEpisodes(): Flow<List<Episode>> = flowOf(episodes.values.toList())
        override suspend fun episodesForPodcast(id: String): List<Episode> = episodes.values.filter { it.podcastId == id }
        override suspend fun episodesWithFingerprints(): List<Episode> = episodes.values.filter { it.fingerprintPath != null }
        override fun observeDownloads(): Flow<List<EpisodeFile>> = flowOf(episodes.values.mapNotNull { e -> e.localPath?.let { EpisodeFile(e.id, it) } })
        override suspend fun savePosition(id: String, positionMs: Long, durationMs: Long?) { episodes[id]?.let { episodes[id] = it.copy(positionMs = positionMs, durationMs = durationMs, finished = false) } }
        override suspend fun markFinished(id: String) { episodes[id]?.let { episodes[id] = it.copy(positionMs = 0, finished = true) } }
        override suspend fun setFinished(id: String, finished: Boolean) { episodes[id]?.let { episodes[id] = it.copy(positionMs = 0, finished = finished) } }
        override suspend fun setStarred(id: String, starred: Boolean) { episodes[id]?.let { episodes[id] = it.copy(starred = starred) } }
        override suspend fun setArchived(id: String, archived: Boolean) { episodes[id]?.let { episodes[id] = it.copy(archived = archived) } }
        override suspend fun episode(id: String): Episode? = episodes[id]
        override suspend fun segments(id: String): List<AdSegment> = emptyList()
        override fun observeAutoSkip(episodeId: String): Flow<Boolean?> = flowOf(null)
        override fun observeSegments(id: String): Flow<List<AdSegment>> = flowOf(emptyList())
        override fun observePodcastSegments(podcastId: String): Flow<List<AdSegment>> = flowOf(emptyList())
        override suspend fun deleteSegments(id: String) {}
        override suspend fun deleteSegment(id: Long) {}
        override suspend fun deletePodcast(id: String) { podcasts.remove(id) }
        override suspend fun deleteEpisode(id: String) { episodes.remove(id) }
    }

    @Test
    fun savesArtworkOnSubscriptionAndPreservesExistingState() = runBlocking {
        val dao = FakeDao()
        val url = "https://example.org/feed"
        val id = stableHash(url)
        dao.savePodcast(Podcast(id, "Old title", url, autoSkip = false))
        val episodeId = stableHash("$id\u0000episode")
        dao.saveEpisode(Episode(episodeId, id, "Old episode", "https://example.org/old.mp3", localPath = "/download.mp3", status = "READY", archived = true))
        DefaultSubscription.subscribeFeed(url, dao) {
            Feed("Show", listOf(FeedEpisode("episode", "Episode", "https://example.org/new.mp3")), "https://example.org/cover.jpg")
        }
        assertEquals("https://example.org/cover.jpg", dao.podcast(id)?.artworkUrl)
        assertEquals(false, dao.podcast(id)?.autoSkip)
        assertEquals("/download.mp3", dao.episode(episodeId)?.localPath)
        assertEquals(true, dao.episode(episodeId)?.archived)
    }

    @Test
    fun persistsTranscriptPscAndRssDurationDistinctFromPlayerDuration() = runBlocking {
        val dao = FakeDao()
        val url = "https://example.org/feed"
        val id = stableHash(url)
        val epId = stableHash("$id\u0000ep1")
        dao.saveEpisode(Episode(epId, id, "Ep 1", "https://example.org/1.mp3", durationMs = 1_920_000L))
        DefaultSubscription.subscribeFeed(url, dao) {
            Feed(
                "Show",
                listOf(
                    FeedEpisode(
                        id = "ep1",
                        title = "Ep 1",
                        audioUrl = "https://example.org/1.mp3",
                        durationMs = 1_800_000L,
                        transcriptUrl = "https://example.org/1.vtt",
                        transcriptType = "text/vtt",
                        pscChaptersJson = """{"chapters":[{"startTime":0,"title":"Intro"}]}"""
                    )
                )
            )
        }
        val saved = dao.episode(epId)!!
        assertEquals(1_920_000L, saved.durationMs)
        assertEquals(1_800_000L, saved.rssDurationMs)
        assertEquals("https://example.org/1.vtt", saved.transcriptUrl)
        assertEquals("text/vtt", saved.transcriptType)
        assertNotNull(saved.pscChaptersJson)
    }

    @Test
    fun backfillsExistingArtworkAndRetriesFailuresWithoutRepeatedEmptyResults() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        dao.savePodcast(Podcast("has", "Has", "https://example.org/has", artworkUrl = "https://example.org/existing.jpg"))
        dao.savePodcast(Podcast("found", "Found", "https://example.org/found", autoSkip = false))
        dao.savePodcast(Podcast("empty", "Empty", "https://example.org/empty"))
        dao.savePodcast(Podcast("failed", "Failed", "https://example.org/failed"))
        val calls = mutableListOf<String>()
        suspend fun fetch(url: String): Feed {
            calls += url
            if (url.endsWith("failed")) throw java.io.IOException("offline")
            return Feed("Show", emptyList(), if (url.endsWith("found")) "https://example.org/found.jpg" else null)
        }
        DefaultSubscription.refreshMissingArtwork(prefs, dao, now = 1000L, fetcher = ::fetch)
        assertEquals("https://example.org/found.jpg", dao.podcast("found")?.artworkUrl)
        assertEquals(false, dao.podcast("found")?.autoSkip)
        assertEquals("https://example.org/existing.jpg", dao.podcast("has")?.artworkUrl)
        calls.clear()
        DefaultSubscription.refreshMissingArtwork(prefs, dao, now = 2000L, fetcher = ::fetch)
        assertEquals(listOf("https://example.org/failed"), calls)
    }

    @Test
    fun refreshesEveryFeedAtMostOncePerInterval() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()
        val a = "https://example.org/a"; val b = "https://example.org/b"
        dao.savePodcast(Podcast(stableHash(a), "A", a, autoSkip = false))
        dao.savePodcast(Podcast(stableHash(b), "B", b))
        val calls = mutableListOf<String>()
        suspend fun fetch(url: String): Feed {
            calls += url
            if (url == b) throw java.io.IOException("offline")
            return Feed("A refreshed", listOf(FeedEpisode("new", "New episode", "https://example.org/new.mp3", publishedAt = 5L)))
        }
        DefaultSubscription.refreshFeeds(prefs, dao, now = 100_000L, fetcher = ::fetch)
        assertEquals(setOf(a, b), calls.toSet())
        assertEquals("A refreshed", dao.podcast(stableHash(a))?.title)
        assertEquals(false, dao.podcast(stableHash(a))?.autoSkip)
        assertEquals(1, dao.episodesForPodcast(stableHash(a)).size)
        assertEquals("B", dao.podcast(stableHash(b))?.title)
        calls.clear()
        DefaultSubscription.refreshFeeds(prefs, dao, now = 200_000L, fetcher = ::fetch)
        assertTrue("Within the interval nothing is fetched", calls.isEmpty())
        DefaultSubscription.refreshFeeds(prefs, dao, now = 100_000L + 15 * 60 * 1000L, fetcher = ::fetch)
        assertEquals(setOf(a, b), calls.toSet())
    }

    @Test
    fun subscribesTheNewsJunkieByDefault() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()

        val fakeFeed = Feed(
            title = "The News Junkie",
            episodes = listOf(
                FeedEpisode("ep1", "Episode 1", "https://audio.example.com/1.mp3"),
                FeedEpisode("ep2", "Episode 2", "https://audio.example.com/2.mp3")
            )
        )

        DefaultSubscription.ensureDefaultSubscribed(prefs, dao) { fakeFeed }

        val podcastId = stableHash(DefaultSubscription.NEWS_JUNKIE_FEED_URL)
        val podcast = dao.podcast(podcastId)
        assertNotNull(podcast)
        assertEquals("The News Junkie", podcast?.title)
        assertEquals(2, dao.episodesForPodcast(podcastId).size)
        assertTrue(prefs.getBoolean("news_junkie_subscribed", false))
    }

    @Test
    fun handlesOfflineNetworkGracefully() = runBlocking {
        val dao = FakeDao()
        val prefs = FakePrefs()

        DefaultSubscription.ensureDefaultSubscribed(prefs, dao) {
            throw java.io.IOException("Network unreachable")
        }

        val podcastId = stableHash(DefaultSubscription.NEWS_JUNKIE_FEED_URL)
        val podcast = dao.podcast(podcastId)
        assertNotNull(podcast)
        assertEquals("The News Junkie", podcast?.title)
        assertEquals(0, dao.episodesForPodcast(podcastId).size)
        assertFalse(prefs.getBoolean("news_junkie_subscribed", false))
    }
}
