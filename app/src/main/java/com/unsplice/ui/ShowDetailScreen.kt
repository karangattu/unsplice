package com.unsplice

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

private enum class EpisodeActionState { Working, NotDownloaded, Ready }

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
    expandedNotesSet: Set<String>,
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
    onToggleNotes: (String) -> Unit,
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
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(UnspliceInk)
                .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = UnspliceIvory
                )
                Spacer(Modifier.width(6.dp))
                Text("All podcasts", color = UnspliceIvory, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.weight(1f))
            Surface(
                onClick = onRefresh,
                enabled = !refreshing,
                shape = CircleShape,
                color = UnspliceInk.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, UnspliceHairline),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (refreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = UnsplicePrimary)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh episodes", tint = UnspliceIvory, modifier = Modifier.size(19.dp))
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                onClick = onTogglePodcastSettings,
                shape = CircleShape,
                color = if (podcastSettingsOpen) UnsplicePrimaryContainer else UnspliceInk.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, if (podcastSettingsOpen) UnsplicePrimary.copy(alpha = 0.45f) else UnspliceHairline),
                modifier = Modifier.size(48.dp).testTag("toggle-podcast-settings")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = "Podcast settings",
                        tint = if (podcastSettingsOpen) UnsplicePrimary else UnspliceIvory,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Box {
                IconButton(onClick = { showMenuOpen = true }, modifier = Modifier.testTag("show-more-actions")) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Show actions", tint = UnspliceIvory)
                }
                DropdownMenu(expanded = showMenuOpen, onDismissRequest = { showMenuOpen = false }) {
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
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                Modifier.fillMaxSize().testTag("episodes"),
                contentPadding = PaddingValues(bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            item(key = "show-header") {
                Column {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(auraColor.copy(alpha = 0.56f), UnspliceInk)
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
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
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
                        Surface(
                            onClick = { sortMenuOpen = true },
                            shape = RoundedCornerShape(50),
                            color = UnspliceSurface,
                            border = BorderStroke(1.dp, UnspliceHairline),
                            modifier = Modifier.height(48.dp).testTag("sort-episodes")
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.SwapVert,
                                    contentDescription = if (oldestFirst) "Sorted oldest first" else "Sorted newest first",
                                    tint = if (oldestFirst) UnsplicePrimary else UnspliceSlate,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (oldestFirst) "Oldest" else "Newest",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = if (oldestFirst) UnsplicePrimary else UnspliceSlate,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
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
                    Column {
                        UnspliceSearchField(
                            value = episodeQuery,
                            onValueChange = onQueryChange,
                            label = "Search episodes",
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("episode-search")
                        )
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
                    EpisodeCard(
                        modifier = Modifier.animateItem(),
                        episode = episode,
                        autoSkip = podcast.autoSkip,
                        epSegments = segmentsByEpisode[episode.id].orEmpty(),
                        activeProgress = activeProgressMap[episode.id],
                        hasTranscript = hasTranscript,
                        notesExpanded = episode.id in expandedNotesSet,
                        segmentsExpanded = episode.id in expandedSegmentSet,
                        inQueue = episode.id in queuedEpisodeIds,
                        isNextInQueue = episode.id == nextEpisodeId,
                        onToggleNotes = { onToggleNotes(episode.id) },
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

@Composable
private fun EpisodeCard(
    modifier: Modifier = Modifier,
    episode: Episode,
    autoSkip: Boolean,
    epSegments: List<AdSegment>,
    activeProgress: EpisodeProgress?,
    hasTranscript: Boolean,
    notesExpanded: Boolean,
    segmentsExpanded: Boolean,
    inQueue: Boolean,
    isNextInQueue: Boolean,
    onToggleNotes: () -> Unit,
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
            color = UnspliceSurface,
            border = BorderStroke(1.dp, UnspliceHairline)
        ) {
        // Notes, ad breaks and progress come and go; the card grows and shrinks to fit them smoothly.
        Column(Modifier.animateContentSize(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle)).padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val details = listOfNotNull(
                    episode.publishedAt?.let(::formatPublished),
                    progressLabel(episode.positionMs, episode.durationMs, episode.finished)
                )
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (episode.finished) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = UnsplicePrimary, modifier = Modifier.size(14.dp))
                    }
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
                StarToggleButton(
                    starred = episode.starred,
                    onToggle = onToggleStar,
                    modifier = Modifier.size(48.dp).testTag("star-${episode.id}")
                )
                Box {
                    IconButton(
                        modifier = Modifier.testTag("episode-menu-${episode.id}"),
                        onClick = { menuOpen = true }
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "More options for ${episode.title}",
                            tint = UnspliceMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (episode.finished) "Mark unplayed" else "Mark played") },
                            leadingIcon = { Icon(Icons.Filled.CheckCircle, contentDescription = null) },
                            onClick = { menuOpen = false; onToggleFinished() }
                        )
                        if (episode.archived) {
                            DropdownMenuItem(
                                text = { Text("Restore episode") },
                                leadingIcon = { Icon(Icons.Filled.Unarchive, contentDescription = null) },
                                onClick = { menuOpen = false; onRestore() }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Archive episode") },
                                leadingIcon = { Icon(Icons.Filled.Archive, contentDescription = null) },
                                onClick = { menuOpen = false; onArchive() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete episode", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onRequestDelete() }
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                episode.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (episode.finished) UnspliceSlate else UnspliceIvory,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            val epDuration = episode.durationMs
            if (!episode.finished && episode.positionMs > 0 && epDuration != null && epDuration > 0) {
                Spacer(Modifier.height(10.dp))
                UnspliceProgressBar(fraction = episode.positionMs.toFloat() / epDuration, height = 3.dp)
            }
            if (!episode.description.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = onToggleNotes,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("notes-${episode.id}")
                    ) {
                        Text(
                            if (notesExpanded) "Hide show notes" else "Show notes",
                            style = MaterialTheme.typography.labelMedium,
                            color = UnspliceSlate,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            if (notesExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = UnspliceSlate,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (hasTranscript && episode.status == "READY") {
                        StatusPill(
                            text = "View transcript",
                            containerColor = UnspliceSurfaceElevated,
                            contentColor = UnspliceIvory,
                            borderColor = UnspliceHairline,
                            icon = Icons.Filled.Subtitles,
                            minHeight = 48.dp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onOpenTranscript)
                        )
                    }
                }
                AnimatedVisibility(visible = notesExpanded) {
                    Column(Modifier.padding(top = 8.dp)) {
                        Text(
                            episode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = UnspliceSlate
                        )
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
            } else if (hasTranscript && episode.status == "READY") {
                Spacer(Modifier.height(8.dp))
                StatusPill(
                    text = "View transcript",
                    containerColor = UnspliceSurfaceElevated,
                    contentColor = UnspliceIvory,
                    borderColor = UnspliceHairline,
                    icon = Icons.Filled.Subtitles,
                            minHeight = 48.dp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onOpenTranscript)
                )
            }
            val statusText = activeProgress?.summary() ?: when (episode.status) {
                "PROCESSING" -> "Finding ads…"
                "DOWNLOADING" -> "Downloading episode"
                "QUEUED" -> "Queued"
                else -> null
            }
            if (statusText != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = UnsplicePrimary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.testTag("episode-progress-${episode.id}")
                )
                Spacer(Modifier.height(5.dp))
                UnspliceProgressBar(
                    fraction = activeProgress?.percent?.let { it / 100f },
                    height = 4.dp
                )
            }
            if (episode.status == "READY") {
                Spacer(Modifier.height(10.dp))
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
            episode.error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = UnsplicePrimary, contentColor = UnspliceOnPrimary)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                val isWorking = activeProgress != null || episode.status in listOf("DOWNLOADING", "QUEUED", "PROCESSING")
                val actionState = when {
                    isWorking -> EpisodeActionState.Working
                    episode.status != "READY" -> EpisodeActionState.NotDownloaded
                    else -> EpisodeActionState.Ready
                }
                AnimatedContent(
                    targetState = actionState,
                    transitionSpec = {
                        (fadeIn(tween(UnspliceMotion.Quick)) + scaleIn(UnspliceMotion.pop(), initialScale = 0.92f))
                            .togetherWith(fadeOut(tween(UnspliceMotion.Quick)))
                    },
                    label = "episodeActionState"
                ) { state ->
                    when (state) {
                        EpisodeActionState.Working -> {
                            OutlinedButton(
                                modifier = Modifier.testTag("cancel-${episode.id}"),
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                border = BorderStroke(1.dp, UnspliceHairline),
                                onClick = onCancel
                            ) {
                                Text("Cancel", maxLines = 1, softWrap = false, color = UnspliceSlate)
                            }
                        }
                        EpisodeActionState.NotDownloaded -> {
                            FilledTonalButton(
                                onClick = onDownload,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = UnspliceSurfaceElevated,
                                    contentColor = UnspliceIvory
                                )
                            ) {
                                Icon(
                                    if (episode.status == "FAILED") Icons.Filled.Refresh else Icons.Filled.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(if (episode.status == "FAILED") "Retry" else "Download", maxLines = 1, softWrap = false)
                            }
                        }
                        EpisodeActionState.Ready -> Spacer(Modifier.width(0.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!isNextInQueue) {
                    IconButton(
                        modifier = Modifier.size(48.dp).testTag("play-next-${episode.title}"),
                        onClick = onPlayNext
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = "Play ${episode.title} next",
                            tint = UnspliceSlate
                        )
                    }
                }
                if (!inQueue) {
                    IconButton(
                        modifier = Modifier.size(48.dp).testTag("add-${episode.title}"),
                        onClick = onAddToQueue
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "Add to Up Next",
                            tint = UnspliceSlate
                        )
                    }
                }
                if (!isWorking && downloaded) {
                    IconButton(
                        modifier = Modifier.size(48.dp),
                        onClick = onDeleteDownload
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete download",
                            tint = UnspliceMuted
                        )
                    }
                }
            }
        }
    }
    }
}
