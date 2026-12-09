package com.unsplice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.coroutines.launch

/**
 * A podcast's episodes with their own filter, search, refresh and expansion state. Keeping that
 * state here, rather than in the app root, lets the screen keep rendering while it animates away.
 */
@Composable
internal fun ShowDetailRoute(
    podcast: Podcast,
    dao: LibraryDao,
    unplayedCount: Int,
    oldestFirst: Boolean,
    activeProgressMap: Map<String, EpisodeProgress>,
    filesDir: File,
    queuedEpisodeIds: Set<String>,
    nextEpisodeId: String?,
    onBack: () -> Unit,
    onToggleSort: () -> Unit,
    onSelectSort: (Boolean) -> Unit = {},
    onPlayEpisode: (Episode, Podcast) -> Unit,
    onPlayNext: (Episode, Podcast) -> Unit,
    onAddToQueue: (Episode, Podcast) -> Unit,
    onSeekTimestamp: (Episode, Podcast, Long) -> Unit,
    onScanAgain: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
    onCancelEpisode: (Episode) -> Unit,
    onDeleteDownload: (Episode) -> Unit,
    onToggleFinished: (Episode) -> Unit,
    onToggleStar: (Episode) -> Unit,
    onKeepSegment: (AdSegment) -> Unit,
    onOpenTranscript: (Episode) -> Unit,
    onRequestRemovePodcast: (Podcast) -> Unit,
    onArchiveEpisode: (Episode) -> Unit,
    onArchivePlayedEpisodes: (String, List<Episode>) -> Unit,
    onRestoreEpisode: (Episode) -> Unit,
    onRequestDeleteEpisode: (Episode) -> Unit
) {
    val episodes by remember(podcast.id) { dao.observeEpisodes(podcast.id) }.collectAsState(initial = emptyList())
    val podcastSegments by remember(podcast.id) { dao.observePodcastSegments(podcast.id) }.collectAsState(initial = emptyList())
    val segmentsByEpisode = remember(podcastSegments) { podcastSegments.groupBy { it.episodeId } }
    var podcastSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var episodeFilter by rememberSaveable { mutableStateOf("All") }
    var episodeQuery by rememberSaveable { mutableStateOf("") }
    var episodeSearchOpen by rememberSaveable { mutableStateOf(false) }
    var expandedSegmentEpisodes by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var expandedNotesEpisodes by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val expandedSegmentSet = remember(expandedSegmentEpisodes) { expandedSegmentEpisodes.toSet() }
    val expandedNotesSet = remember(expandedNotesEpisodes) { expandedNotesEpisodes.toSet() }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val visibleEpisodes = remember(episodes, episodeQuery, episodeFilter, oldestFirst) {
        filterEpisodes(episodes, episodeQuery, episodeFilter, oldestFirst)
    }
    ShowDetailScreen(
        podcast = podcast,
        episodes = episodes,
        visibleEpisodes = visibleEpisodes,
        unplayedCount = unplayedCount,
        segmentsByEpisode = segmentsByEpisode,
        activeProgressMap = activeProgressMap,
        filesDir = filesDir,
        queuedEpisodeIds = queuedEpisodeIds,
        nextEpisodeId = nextEpisodeId,
        refreshing = refreshing,
        podcastSettingsOpen = podcastSettingsOpen,
        episodeFilter = episodeFilter,
        episodeQuery = episodeQuery,
        episodeSearchOpen = episodeSearchOpen,
        oldestFirst = oldestFirst,
        expandedSegmentSet = expandedSegmentSet,
        expandedNotesSet = expandedNotesSet,
        onBack = onBack,
        onRefresh = {
            scope.launch {
                refreshing = true
                val known = dao.episodesForPodcast(podcast.id).map { it.id }.toSet()
                try {
                    DefaultSubscription.subscribeFeed(podcast.feedUrl, dao)
                    val fresh = dao.episodesForPodcast(podcast.id).count { it.id !in known }
                    Notices.show(if (fresh > 0) "$fresh new episode${if (fresh == 1) "" else "s"}" else "Episodes are up to date", NoticeKind.Success)
                } catch (e: Exception) {
                    Notices.show(e.message ?: "Could not refresh the feed", NoticeKind.Error)
                } finally {
                    refreshing = false
                }
            }
        },
        onTogglePodcastSettings = { podcastSettingsOpen = !podcastSettingsOpen },
        onUpdatePodcast = { updated -> scope.launch { dao.savePodcast(updated) } },
        onRequestRemovePodcast = { onRequestRemovePodcast(podcast) },
        onFilterChange = { episodeFilter = it },
        onToggleSearch = {
            episodeSearchOpen = !episodeSearchOpen
            if (!episodeSearchOpen) episodeQuery = ""
        },
        onQueryChange = { episodeQuery = it },
        onToggleSort = onToggleSort,
        onSelectSort = onSelectSort,
        onToggleNotes = { id ->
            expandedNotesEpisodes = if (id in expandedNotesSet) expandedNotesEpisodes - id else expandedNotesEpisodes + id
        },
        onToggleSegments = { id ->
            expandedSegmentEpisodes = if (id in expandedSegmentSet) expandedSegmentEpisodes - id else expandedSegmentEpisodes + id
        },
        onToggleStar = onToggleStar,
        onSeekTimestamp = { ep, ms -> onSeekTimestamp(ep, podcast, ms) },
        onKeepSegment = onKeepSegment,
        onScanAgain = onScanAgain,
        onOpenTranscript = onOpenTranscript,
        onPlayEpisode = { ep -> onPlayEpisode(ep, podcast) },
        onPlayNext = { ep -> onPlayNext(ep, podcast) },
        onDownloadEpisode = onDownloadEpisode,
        onCancelEpisode = onCancelEpisode,
        onAddToQueue = { ep -> onAddToQueue(ep, podcast) },
        onDeleteDownload = onDeleteDownload,
        onToggleFinished = onToggleFinished,
        onArchiveEpisode = onArchiveEpisode,
        onArchivePlayedEpisodes = { onArchivePlayedEpisodes(podcast.id, episodes) },
        onRestoreEpisode = onRestoreEpisode,
        onRequestDeleteEpisode = onRequestDeleteEpisode
    )
}

