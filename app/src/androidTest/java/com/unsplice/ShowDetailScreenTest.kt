package com.unsplice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ShowDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showDetailRendersHeaderAutoSkipAndEpisodeSegments() {
        val podcast = Podcast("p1", "Example Show", "https://example.com/feed", autoSkip = true)
        val episode = Episode(
            id = "e1",
            podcastId = "p1",
            title = "Episode One",
            audioUrl = "https://example.com/1.mp3",
            status = "READY",
            positionMs = 30_000L,
            durationMs = 120_000L
        )
        val segments = listOf(AdSegment(1L, "e1", 10_000L, 40_000L, "marker", 0.9f))
        val filesDir = kotlin.io.path.createTempDirectory("show-detail-test").toFile()
        try {
            compose.setContent {
                UnspliceTheme {
                    ShowDetailScreen(
                        podcast = podcast,
                        episodes = listOf(episode),
                        visibleEpisodes = listOf(episode),
                        unplayedCount = 1,
                        segmentsByEpisode = mapOf("e1" to segments),
                        activeProgressMap = emptyMap(),
                        filesDir = filesDir,
                        refreshing = false,
                        podcastSettingsOpen = false,
                        episodeFilter = "All",
                        episodeQuery = "",
                        episodeSearchOpen = false,
                        oldestFirst = false,
                        expandedSegmentSet = setOf("e1"),
                        expandedEpisodeSet = setOf("e1"),
                        onBack = {},
                        onRefresh = {},
                        onTogglePodcastSettings = {},
                        onUpdatePodcast = {},
                        onRequestRemovePodcast = {},
                        onFilterChange = {},
                        onToggleSearch = {},
                        onQueryChange = {},
                        onToggleSort = {},
                        onToggleExpanded = {},
                        onToggleSegments = {},
                        onToggleStar = {},
                        onSeekTimestamp = { _, _ -> },
                        onKeepSegment = {},
                        onScanAgain = {},
                        onOpenTranscript = {},
                        onPlayEpisode = {},
                        onPlayNext = {},
                        onDownloadEpisode = {},
                        onCancelEpisode = {},
                        onAddToQueue = {},
                        onDeleteDownload = {},
                        onToggleFinished = {},
                        onArchiveEpisode = {},
                        onArchivePlayedEpisodes = {},
                        onRestoreEpisode = {},
                        onRequestDeleteEpisode = {}
                    )
                }
            }
            compose.onNodeWithText("Example Show").assertIsDisplayed()
            compose.onNodeWithText("Automatically skip detected ads").assertIsDisplayed()
            compose.onNodeWithText("Episode One").assertIsDisplayed()
            compose.onNodeWithTag("toggle-segments-e1").assertIsDisplayed()
            compose.onNodeWithText("Keep audio").assertIsDisplayed()
        } finally {
            filesDir.deleteRecursively()
        }
    }

    @Test fun playedEpisodesCanBeArchivedRestoredAndDeleted() {
        val podcast = Podcast("p1", "Example Show", "https://example.com/feed")
        var episode by mutableStateOf(Episode(
            id = "played", podcastId = "p1", title = "Played Episode",
            audioUrl = "https://example.com/played.mp3", finished = true
        ))
        var deleteRequested = false
        var archivePlayedRequested = false
        val filesDir = kotlin.io.path.createTempDirectory("episode-actions-test").toFile()
        try {
            compose.setContent {
                UnspliceTheme {
                    ShowDetailScreen(
                        podcast = podcast,
                        episodes = listOf(episode),
                        visibleEpisodes = listOf(episode),
                        unplayedCount = 0,
                        segmentsByEpisode = emptyMap(),
                        activeProgressMap = emptyMap(),
                        filesDir = filesDir,
                        refreshing = false,
                        podcastSettingsOpen = true,
                        episodeFilter = if (episode.archived) "Archived" else "All",
                        episodeQuery = "",
                        episodeSearchOpen = false,
                        oldestFirst = false,
                        expandedSegmentSet = emptySet(),
                        expandedEpisodeSet = emptySet(),
                        onBack = {}, onRefresh = {}, onTogglePodcastSettings = {},
                        onUpdatePodcast = {}, onRequestRemovePodcast = {},
                        onFilterChange = {}, onToggleSearch = {}, onQueryChange = {},
                        onToggleSort = {}, onToggleExpanded = {}, onToggleSegments = {},
                        onToggleStar = {}, onSeekTimestamp = { _, _ -> },
                        onKeepSegment = {}, onScanAgain = {}, onOpenTranscript = {},
                        onPlayEpisode = {}, onPlayNext = {}, onDownloadEpisode = {},
                        onCancelEpisode = {}, onAddToQueue = {}, onDeleteDownload = {},
                        onToggleFinished = {},
                        onArchiveEpisode = { episode = it.copy(archived = true) },
                        onArchivePlayedEpisodes = { archivePlayedRequested = true },
                        onRestoreEpisode = { episode = it.copy(archived = false) },
                        onRequestDeleteEpisode = { deleteRequested = true }
                    )
                }
            }
            compose.onNodeWithTag("episode-menu-played").performClick()
            compose.onNodeWithText("Archive episode").assertIsDisplayed().performClick()
            compose.onNodeWithTag("episode-menu-played").performClick()
            compose.onNodeWithText("Restore episode").assertIsDisplayed().performClick()
            compose.onNodeWithTag("episode-card-played").performScrollTo().performTouchInput { swipeLeft() }
            compose.onNodeWithTag("episode-card-played").performTouchInput { swipeLeft() }
            compose.onNodeWithTag("episode-menu-played").performClick()
            compose.onNodeWithText("Delete episode").assertIsDisplayed().performClick()
            assertTrue(deleteRequested)
            compose.onNodeWithTag("show-more-actions").performClick()
            compose.onNodeWithTag("archive-played-episodes").performClick()
            assertTrue(archivePlayedRequested)
        } finally { filesDir.deleteRecursively() }
    }

    @Test fun listeningStatsSheetDisplaysSavedTimeBreakdown() {
        compose.setContent {
            UnspliceTheme {
                ListeningStatsDialog(
                    stats = ListeningStats(
                        totalListenedMs = 3_600_000L,
                        adSkippedMs = 180_000L,
                        speedSavedMs = 300_000L,
                        silenceSavedMs = 60_000L
                    ),
                    onDismiss = {}
                )
            }
        }
        compose.onNodeWithText("Listening Stats").assertIsDisplayed()
        compose.onNodeWithText("TOTAL TIME SAVED").assertIsDisplayed()
        compose.onNodeWithText("Ads & intros skipped").assertIsDisplayed()
    }
}
