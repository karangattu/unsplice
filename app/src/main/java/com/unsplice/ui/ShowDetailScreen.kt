package com.unsplice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ShowDetailScreen(
    podcast: Podcast,
    episodes: List<Episode>,
    visibleEpisodes: List<Episode>,
    unplayedCount: Int,
    segmentsByEpisode: Map<String, List<AdSegment>>,
    activeProgressMap: Map<String, EpisodeProgress>,
    filesDir: File,
    refreshing: Boolean,
    podcastSettingsOpen: Boolean,
    episodeFilter: String,
    episodeQuery: String,
    episodeSearchOpen: Boolean,
    oldestFirst: Boolean,
    expandedSegmentSet: Set<String>,
    expandedEpisodeSet: Set<String>,
    queuedEpisodeIds: Set<String> = emptySet(),
    nextEpisodeId: String? = null,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onTogglePodcastSettings: () -> Unit,
    onUpdatePodcast: (Podcast) -> Unit,
    onRequestRemovePodcast: () -> Unit,
    onFilterChange: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleSort: () -> Unit,
    onSelectSort: (Boolean) -> Unit = {},
    onToggleExpanded: (String) -> Unit,
    onToggleSegments: (String) -> Unit,
    onToggleStar: (Episode) -> Unit,
    onSeekTimestamp: (Episode, Long) -> Unit,
    onKeepSegment: (AdSegment) -> Unit,
    onScanAgain: (Episode) -> Unit,
    onOpenTranscript: (Episode) -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onPlayNext: (Episode) -> Unit,
    onDownloadEpisode: (Episode) -> Unit,
    onCancelEpisode: (Episode) -> Unit,
    onAddToQueue: (Episode) -> Unit,
    onDeleteDownload: (Episode) -> Unit,
    onToggleFinished: (Episode) -> Unit,
    onArchiveEpisode: (Episode) -> Unit,
    onArchivePlayedEpisodes: () -> Unit,
    onRestoreEpisode: (Episode) -> Unit,
    onRequestDeleteEpisode: (Episode) -> Unit
) {
    val auraColor = rememberPodcastAuraColor(podcast.title, podcast.artworkUrl)
    var showMenuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val headerScrolledAway by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    // Show settings open inside the header, so bring the header back when it has scrolled away.
    LaunchedEffect(podcastSettingsOpen) {
        if (podcastSettingsOpen) listState.animateScrollToItem(0)
    }
    val searchFocus = remember { FocusRequester() }
    var focusSearch by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        UnspliceTopBar(
            title = {
                AnimatedVisibility(
                    visible = headerScrolledAway,
                    enter = fadeIn(tween(UnspliceMotion.Quick)),
                    exit = fadeOut(tween(UnspliceMotion.Quick))
                ) { TopBarTitle(podcast.title) }
            },
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { focusSearch = !episodeSearchOpen; onToggleSearch() },
                    modifier = Modifier.testTag("toggle-episode-search")
                ) {
                    Icon(
                        if (episodeSearchOpen) Icons.Filled.SearchOff else Icons.Filled.Search,
                        contentDescription = if (episodeSearchOpen) "Close search" else "Search episodes"
                    )
                }
                IconButton(onClick = onTogglePodcastSettings, modifier = Modifier.testTag("toggle-podcast-settings")) {
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = "Podcast settings",
                        tint = if (podcastSettingsOpen) UnsplicePrimary else UnspliceIvory
                    )
                }
                Box {
                    IconButton(onClick = { showMenuOpen = true }, modifier = Modifier.testTag("show-more-actions")) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Show actions")
                    }
                    DropdownMenu(expanded = showMenuOpen, onDismissRequest = { showMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Refresh episodes") },
                            enabled = !refreshing,
                            onClick = { showMenuOpen = false; onRefresh() }
                        )
                        DropdownMenuItem(
                            text = { Text("Archive all played episodes") },
                            enabled = episodes.any { it.finished && !it.archived },
                            modifier = Modifier.testTag("archive-played-episodes"),
                            onClick = { showMenuOpen = false; onArchivePlayedEpisodes() }
                        )
                        DropdownMenuItem(
                            text = { Text("Unsubscribe & delete downloads", color = MaterialTheme.colorScheme.error) },
                            onClick = { showMenuOpen = false; onRequestRemovePodcast() }
                        )
                    }
                }
            }
        )
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                Modifier.fillMaxSize().testTag("episodes"),
                state = listState,
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
            item(key = "show-header") {
                Column {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(auraColor.copy(alpha = 0.35f), UnspliceInk)
                                )
                            )
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PodcastArtwork(podcast.title, podcast.artworkUrl, size = 84.dp, cornerRadius = 16.dp)
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        podcast.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = UnspliceIvory,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        formatShowEpisodeCount(episodes.count { !it.archived }, unplayedCount),
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = UnspliceIvory.copy(alpha = 0.78f)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = UnspliceSurfaceElevated.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, UnspliceHairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (podcast.autoSkip) UnsplicePrimaryContainer else UnspliceSurfaceBright),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Filled.Shield,
                                                contentDescription = null,
                                                tint = if (podcast.autoSkip) UnsplicePrimary else UnspliceMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                "Automatically skip detected ads",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = UnspliceIvory
                                            )
                                        }
                                        Switch(
                                            checked = podcast.autoSkip,
                                            onCheckedChange = { enabled -> onUpdatePodcast(podcast.copy(autoSkip = enabled)) },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = UnspliceOnPrimary,
                                                checkedTrackColor = UnsplicePrimary,
                                                uncheckedThumbColor = UnspliceSlate,
                                                uncheckedTrackColor = UnspliceSurfaceBright,
                                                uncheckedBorderColor = UnspliceOutline
                                            )
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(visible = podcastSettingsOpen) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = UnspliceSurfaceElevated.copy(alpha = 0.78f),
                                    border = BorderStroke(1.dp, UnspliceHairline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        Text(
                                            "Show settings",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                        SettingValueRow(
                                            label = "Skip intro",
                                            value = "${podcast.skipIntroSec}s",
                                            options = listOf(0, 15, 30, 45, 60).map { "${it}s" },
                                            onSelectOption = { selected ->
                                                onUpdatePodcast(podcast.copy(skipIntroSec = selected.dropLast(1).toInt()))
                                            }
                                        )
                                        SettingValueRow(
                                            label = "Skip outro",
                                            value = "${podcast.skipOutroSec}s",
                                            options = listOf(0, 15, 30, 45, 60).map { "${it}s" },
                                            onSelectOption = { selected ->
                                                onUpdatePodcast(podcast.copy(skipOutroSec = selected.dropLast(1).toInt()))
                                            }
                                        )
                                        SettingValueRow(
                                            label = "Playback speed",
                                            value = podcast.customSpeed?.let { "${it}x" } ?: "Default",
                                            options = listOf("Default", "1.2x", "1.5x", "2.0x"),
                                            onSelectOption = { selected ->
                                                onUpdatePodcast(
                                                    podcast.copy(
                                                        customSpeed = if (selected == "Default") null else selected.dropLast(1).toFloat()
                                                    )
                                                )
                                            }
                                        )
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Auto-download new episodes", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
                                            Switch(
                                                checked = podcast.autoDownload,
                                                onCheckedChange = { enabled -> onUpdatePodcast(podcast.copy(autoDownload = enabled)) },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = UnspliceOnPrimary,
                                                    checkedTrackColor = UnsplicePrimary,
                                                    uncheckedThumbColor = UnspliceSlate,
                                                    uncheckedTrackColor = UnspliceSurfaceBright,
                                                    uncheckedBorderColor = UnspliceOutline
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            stickyHeader(key = "episode-filters") {
                Column(Modifier.background(UnspliceInk)) {
                    Row(
                        Modifier.fillMaxWidth().padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("All", "Unplayed", "Downloaded", "Archived").forEach { filterOption ->
                                UnspliceFilterChip(
                                    selected = episodeFilter == filterOption,
                                    label = filterOption,
                                    onClick = { onFilterChange(filterOption) },
                                    modifier = Modifier.testTag("filter-$filterOption")
                                )
                            }
                        }
                        Box {
                        IconButton(onClick = { sortMenuOpen = true }, modifier = Modifier.testTag("sort-episodes")) {
                            Icon(
                                Icons.Filled.SwapVert,
                                contentDescription = if (oldestFirst) "Sorted oldest first" else "Sorted newest first",
                                tint = if (oldestFirst) UnsplicePrimary else UnspliceSlate
                            )
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Newest first") },
                                leadingIcon = if (!oldestFirst) { { Icon(Icons.Filled.Check, contentDescription = null, tint = UnsplicePrimary) } } else { null },
                                onClick = { sortMenuOpen = false; onSelectSort(false) }
                            )
                            DropdownMenuItem(
                                text = { Text("Oldest first") },
                                leadingIcon = if (oldestFirst) { { Icon(Icons.Filled.Check, contentDescription = null, tint = UnsplicePrimary) } } else { null },
                                onClick = { sortMenuOpen = false; onSelectSort(true) }
                            )
                        }
                        }
                    }
                    if (episodeSearchOpen || episodeQuery.isNotEmpty()) {
                        UnspliceSearchField(
                            value = episodeQuery,
                            onValueChange = onQueryChange,
                            label = "Search episodes",
                            modifier = Modifier
                                .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                                .focusRequester(searchFocus)
                                .testTag("episode-search")
                        )
                        // Focus only when the user just opened search, not when the header is recomposed by scrolling.
                        LaunchedEffect(Unit) {
                            if (focusSearch) {
                                focusSearch = false
                                searchFocus.requestFocus()
                            }
                        }
                    }
                }
            }
            if (visibleEpisodes.isEmpty()) {
                item(key = "empty-episodes") {
                    EmptyStateCard(
                        icon = Icons.Filled.Search,
                        title = if (episodeFilter == "Archived") "No archived episodes" else "No matching episodes",
                        subtitle = if (episodeFilter == "Archived") {
                            "Archived episodes stay here until you restore or delete them."
                        } else {
                            "Try clearing your filter or search query to see all episodes."
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                items(visibleEpisodes, key = { it.id }) { episode ->
                    val hasTranscript = remember(episode.id, episode.status) {
                        File(filesDir, "episodes/${episode.id}/transcript.tsv").isFile
                    }
                    EpisodeItem(
                        modifier = Modifier.animateItem(),
                        episode = episode,
                        autoSkip = podcast.autoSkip,
                        epSegments = segmentsByEpisode[episode.id].orEmpty(),
                        activeProgress = activeProgressMap[episode.id],
                        hasTranscript = hasTranscript,
                        expanded = episode.id in expandedEpisodeSet,
                        segmentsExpanded = episode.id in expandedSegmentSet,
                        inQueue = episode.id in queuedEpisodeIds,
                        isNextInQueue = episode.id == nextEpisodeId,
                        onToggleExpanded = { onToggleExpanded(episode.id) },
                        onToggleSegments = { onToggleSegments(episode.id) },
                        onToggleStar = { onToggleStar(episode) },
                        onSeekTimestamp = { ms -> onSeekTimestamp(episode, ms) },
                        onKeepSegment = onKeepSegment,
                        onScanAgain = { onScanAgain(episode) },
                        onOpenTranscript = { onOpenTranscript(episode) },
                        onPlay = { onPlayEpisode(episode) },
                        onPlayNext = { onPlayNext(episode) },
                        onDownload = { onDownloadEpisode(episode) },
                        onCancel = { onCancelEpisode(episode) },
                        onAddToQueue = { onAddToQueue(episode) },
                        onDeleteDownload = { onDeleteDownload(episode) },
                        onToggleFinished = { onToggleFinished(episode) },
                        onArchive = { onArchiveEpisode(episode) },
                        onRestore = { onRestoreEpisode(episode) },
                        onRequestDelete = { onRequestDeleteEpisode(episode) }
                    )
                }
            }
        }
        }
    }
}

/**
 * One episode as a compact row: when, title, what is happening to it, one play button and an
 * overflow. Tapping the row opens the notes, transcript, ad breaks and download underneath.
 */
@Composable
private fun EpisodeItem(
    modifier: Modifier = Modifier,
    episode: Episode,
    autoSkip: Boolean,
    epSegments: List<AdSegment>,
    activeProgress: EpisodeProgress?,
    hasTranscript: Boolean,
    expanded: Boolean,
    segmentsExpanded: Boolean,
    inQueue: Boolean,
    isNextInQueue: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleSegments: () -> Unit,
    onToggleStar: () -> Unit,
    onSeekTimestamp: (Long) -> Unit,
    onKeepSegment: (AdSegment) -> Unit,
    onScanAgain: () -> Unit,
    onOpenTranscript: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onAddToQueue: () -> Unit,
    onDeleteDownload: () -> Unit,
    onToggleFinished: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onRequestDelete: () -> Unit
) {
    var menuOpen by remember(episode.id) { mutableStateOf(false) }
    val downloaded = remember(episode.id, episode.localPath, episode.status) {
        episode.localPath != null && File(episode.localPath).isFile
    }
    SwipeActionBox(
        key = episode.id,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("episode-card-${episode.id}"),
        rightAction = if (inQueue) {
            null
        } else {
            SwipeAction(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                label = "Up Next",
                tint = UnsplicePrimary,
                background = UnsplicePrimaryContainer,
                onTrigger = onAddToQueue
            )
        },
        leftAction = if (episode.archived) {
            SwipeAction(
                icon = Icons.Filled.Unarchive,
                label = "Restore",
                tint = UnsplicePrimary,
                background = UnsplicePrimaryContainer,
                onTrigger = onRestore
            )
        } else {
            SwipeAction(
                icon = Icons.Filled.Archive,
                label = "Archive",
                tint = UnspliceTangerine,
                background = UnspliceTangerineContainer,
                onTrigger = onArchive
            )
        }
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = UnspliceSurface
        ) {
            val isWorking = activeProgress != null || episode.status in listOf("DOWNLOADING", "QUEUED", "PROCESSING")
            val adSummary = if (episode.status == "READY") formatAdSummary(epSegments, autoSkip, compact = true) else null
            // Details, ad breaks and progress come and go; the row grows and shrinks to fit them smoothly.
            Column(Modifier.animateContentSize(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle))) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            onClickLabel = if (expanded) "Hide details" else "Show details",
                            onClick = onToggleExpanded
                        )
                        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                        .testTag("episode-row-${episode.id}")
                        .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (episode.finished) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = UnsplicePrimary, modifier = Modifier.size(14.dp))
                            }
                            if (episode.starred) {
                                Icon(Icons.Filled.Star, contentDescription = "Starred", tint = UnspliceTangerine, modifier = Modifier.size(14.dp))
                            }
                            if (downloaded && !isWorking) {
                                Icon(Icons.Filled.DownloadDone, contentDescription = "Downloaded", tint = UnspliceSlate, modifier = Modifier.size(14.dp))
                            }
                            val details = listOfNotNull(
                                episode.publishedAt?.let(::formatPublished),
                                progressLabel(episode.positionMs, episode.durationMs, episode.finished)
                            )
                            if (details.isNotEmpty()) {
                                Text(
                                    details.joinToString(" \u2022 "),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = if (episode.finished) UnsplicePrimary.copy(alpha = 0.85f) else UnspliceSlate,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("episode-details-${episode.id}")
                                )
                            }
                        }
                        Text(
                            episode.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (episode.finished) UnspliceSlate else UnspliceIvory,
                            maxLines = if (expanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        if (adSummary != null && !expanded) {
                            Text(
                                adSummary,
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = UnspliceTangerine,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                        }
                    }
                    Box {
                        IconButton(
                            modifier = Modifier.testTag("episode-menu-${episode.id}"),
                            onClick = { menuOpen = true }
                        ) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "More options for ${episode.title}",
                                tint = UnspliceMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            @Composable
                            fun Action(label: String, icon: ImageVector, tag: String? = null, danger: Boolean = false, onClick: () -> Unit) {
                                val error = MaterialTheme.colorScheme.error
                                DropdownMenuItem(
                                    text = { Text(label, color = if (danger) error else Color.Unspecified) },
                                    leadingIcon = {
                                        if (danger) Icon(icon, contentDescription = null, tint = error)
                                        else Icon(icon, contentDescription = null)
                                    },
                                    modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
                                    onClick = { menuOpen = false; onClick() }
                                )
                            }
                            if (!isNextInQueue) Action("Play next", Icons.AutoMirrored.Filled.PlaylistPlay, "play-next-${episode.title}", onClick = onPlayNext)
                            if (!inQueue) Action("Add to Up Next", Icons.AutoMirrored.Filled.PlaylistAdd, "add-${episode.title}", onClick = onAddToQueue)
                            when {
                                isWorking -> Action("Cancel download", Icons.Filled.Close, onClick = onCancel)
                                episode.status != "READY" -> Action("Download", Icons.Filled.Download, "download-${episode.id}", onClick = onDownload)
                                downloaded -> Action("Delete download", Icons.Filled.DeleteOutline, onClick = onDeleteDownload)
                            }
                            Action(
                                if (episode.starred) "Unstar episode" else "Star episode",
                                if (episode.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                                "star-${episode.id}",
                                onClick = onToggleStar
                            )
                            Action(if (episode.finished) "Mark unplayed" else "Mark played", Icons.Filled.CheckCircle, onClick = onToggleFinished)
                            if (episode.archived) {
                                Action("Restore episode", Icons.Filled.Unarchive, onClick = onRestore)
                            } else {
                                Action("Archive episode", Icons.Filled.Archive, onClick = onArchive)
                            }
                            Action("Delete episode", Icons.Filled.Delete, danger = true, onClick = onRequestDelete)
                        }
                    }
                    FilledIconButton(
                        onClick = onPlay,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = UnsplicePrimaryContainer, contentColor = UnsplicePrimary),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${episode.title}", modifier = Modifier.size(22.dp))
                    }
                }
                val epDuration = episode.durationMs
                if (!episode.finished && episode.positionMs > 0 && epDuration != null && epDuration > 0) {
                    Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
                        UnspliceProgressBar(fraction = episode.positionMs.toFloat() / epDuration, height = 3.dp)
                    }
                }
                val statusText = activeProgress?.summary() ?: when (episode.status) {
                    "PROCESSING" -> "Finding ads…"
                    "DOWNLOADING" -> "Downloading episode"
                    "QUEUED" -> "Queued"
                    else -> null
                }
                if (statusText != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                statusText,
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = UnsplicePrimary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.testTag("episode-progress-${episode.id}")
                            )
                            Spacer(Modifier.height(5.dp))
                            UnspliceProgressBar(fraction = activeProgress?.percent?.let { it / 100f }, height = 4.dp)
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = onCancel, modifier = Modifier.testTag("cancel-${episode.id}")) {
                            Text("Cancel", color = UnspliceSlate, maxLines = 1, softWrap = false)
                        }
                    }
                }
                episode.error?.let { message ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        if (!isWorking && episode.status != "READY") {
                            TextButton(onClick = onDownload) { Text("Retry", color = UnsplicePrimary, maxLines = 1, softWrap = false) }
                        }
                    }
                }
                if (expanded) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val canDownload = !isWorking && episode.status != "READY"
                        val canReadTranscript = hasTranscript && episode.status == "READY"
                        if (canDownload || canReadTranscript) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (canDownload) DetailButton("Download", Icons.Filled.Download, onDownload)
                                if (canReadTranscript) DetailButton("Transcript", Icons.Filled.Subtitles, onOpenTranscript)
                            }
                        }
                        if (episode.status == "READY") {
                            if (epSegments.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = UnspliceTangerineContainer,
                                    border = BorderStroke(1.dp, UnspliceTangerine.copy(alpha = 0.28f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .heightIn(min = 48.dp)
                                        .clickable(onClick = onToggleSegments)
                                        .testTag("toggle-segments-${episode.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Filled.FastForward, contentDescription = null, tint = UnspliceTangerine, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            formatAdSummary(epSegments, autoSkip).orEmpty(),
                                            color = UnspliceTangerine,
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        // The chevron turns over as the ad list opens and closes.
                                        val chevronTurn by animateFloatAsState(if (segmentsExpanded) 180f else 0f, tween(UnspliceMotion.Standard), label = "segmentsChevron")
                                        Icon(
                                            Icons.Filled.ExpandMore,
                                            contentDescription = if (segmentsExpanded) "Hide ad segments" else "Show ad segments",
                                            tint = UnspliceTangerine,
                                            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = chevronTurn }
                                        )
                                    }
                                }
                                AnimatedVisibility(visible = segmentsExpanded) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = UnspliceSurfaceElevated,
                                        border = BorderStroke(1.dp, UnspliceHairline),
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AdBreakLegend()
                                            epSegments.forEachIndexed { idx, seg ->
                                                if (idx > 0) HorizontalDivider(color = UnspliceHairline)
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                                        Text(
                                                            "${formatTime(seg.startMs)} – ${formatTime(seg.endMs)}",
                                                            style = MaterialTheme.typography.bodySmall.tabular(),
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = UnspliceIvory,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                        Text(
                                                            "${formatAdSegmentLabel(seg.source)} • ${adBreakOutcomeLabel(seg)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = UnspliceSlate,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    FilledTonalButton(
                                                        onClick = { onKeepSegment(seg) },
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                        shape = RoundedCornerShape(50),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                        colors = ButtonDefaults.filledTonalButtonColors(
                                                            containerColor = UnspliceSurfaceBright,
                                                            contentColor = UnspliceIvory
                                                        )
                                                    ) {
                                                        Text("Keep audio", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (activeProgress == null) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "No ads found",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = UnspliceMuted
                                    )
                                    TextButton(
                                        onClick = onScanAgain,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = UnspliceSlate, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Scan again", style = MaterialTheme.typography.labelMedium, color = UnspliceSlate, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                        if (!episode.description.isNullOrBlank()) {
                            Text(episode.description, style = MaterialTheme.typography.bodySmall, color = UnspliceSlate)
                            val timestamps = remember(episode.description) { extractTimestamps(episode.description) }
                            if (timestamps.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    timestamps.forEach { ts ->
                                        AssistChip(
                                            onClick = { onSeekTimestamp(ts.positionMs) },
                                            shape = RoundedCornerShape(50),
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = UnspliceSurfaceElevated,
                                                labelColor = UnspliceIvory
                                            ),
                                            border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = UnspliceHairline),
                                            label = { Text(ts.label, style = MaterialTheme.typography.labelSmall.tabular(), maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(start = 14.dp, end = 18.dp),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = UnspliceSurfaceElevated, contentColor = UnspliceIvory)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1, softWrap = false)
    }
}
