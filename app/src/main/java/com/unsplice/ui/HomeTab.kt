package com.unsplice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Home: continue listening, then shows (searchable/sortable, list or grid) or the cross-show
 * episode feed behind the Episodes segment. Stats and Settings stay dialogs, reached from the
 * header overflow menu.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun HomeTab(
    version: String?,
    podcasts: List<Podcast>,
    unplayedCounts: Map<String, Int>,
    latestPublishedByPodcast: Map<String, Long> = emptyMap(),
    gridLayout: Boolean,
    update: AppRelease?,
    updateDownload: UpdateDownload = UpdateDownload(),
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    onToggleLayout: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
    onDownloadUpdate: (AppRelease) -> Unit,
    onSelectPodcast: (String) -> Unit,
    onRequestRemovePodcast: (Podcast) -> Unit,
    onOpenDiscover: () -> Unit,
    continueEpisodes: List<Episode> = emptyList(),
    podcastsById: Map<String, Podcast> = emptyMap(),
    onPlayEpisode: (Episode, Podcast) -> Unit = { _, _ -> },
    smartFilter: String = "New Releases",
    smartQuery: String = "",
    filteredEpisodes: List<Episode> = emptyList(),
    onSelectSmartFilter: (String) -> Unit = {},
    onSmartQueryChange: (String) -> Unit = {},
    onToggleStar: (Episode) -> Unit = {},
    onToggleFinished: (Episode) -> Unit = {}
) {
    val totalUnplayed = remember(unplayedCounts) { unplayedCounts.values.sum() }
    var homeSegment by rememberSaveable { mutableStateOf("Shows") }
    var showQuery by rememberSaveable { mutableStateOf("") }
    var sortMode by rememberSaveable { mutableStateOf("Recent") }
    var actionsMenuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val visiblePodcasts = remember(podcasts, showQuery, sortMode, latestPublishedByPodcast, unplayedCounts) {
        val query = showQuery.trim()
        val filtered = if (query.isEmpty()) podcasts else podcasts.filter { it.title.contains(query, ignoreCase = true) }
        when (sortMode) {
            "Title" -> filtered.sortedBy { it.title.lowercase() }
            "Unplayed" -> filtered.sortedWith(compareByDescending<Podcast> { unplayedCounts[it.id] ?: 0 }.thenBy { it.title.lowercase() })
            else -> filtered.sortedWith(compareByDescending<Podcast> { latestPublishedByPodcast[it.id] ?: 0L }.thenBy { it.title.lowercase() })
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Home", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (podcasts.isNotEmpty()) {
                    Text(
                        formatLibrarySummary(podcasts.size, totalUnplayed),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = UnspliceSlate,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = UnspliceIvory)
            }
            Box {
                IconButton(
                    onClick = { actionsMenuOpen = true },
                    modifier = Modifier.testTag("library-more-actions")
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More actions", tint = UnspliceIvory)
                }
                DropdownMenu(expanded = actionsMenuOpen, onDismissRequest = { actionsMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (gridLayout) "List view" else "Grid view") },
                        leadingIcon = {
                            Icon(
                                if (gridLayout) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                                contentDescription = null
                            )
                        },
                        modifier = Modifier.testTag("toggle-library-layout"),
                        onClick = { actionsMenuOpen = false; onToggleLayout() }
                    )
                    DropdownMenuItem(
                        text = { Text("Listening stats") },
                        leadingIcon = { Icon(Icons.Filled.Insights, contentDescription = null) },
                        modifier = Modifier.testTag("open-stats"),
                        onClick = { actionsMenuOpen = false; onOpenStats() }
                    )
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null) },
                        modifier = Modifier.testTag("open-settings"),
                        onClick = { actionsMenuOpen = false; onOpenSettings() }
                    )
                }
            }
        }
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            listOf("Shows", "Episodes").forEachIndexed { index, segment ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                    onClick = { homeSegment = segment },
                    selected = homeSegment == segment,
                    modifier = Modifier.heightIn(min = 48.dp).testTag(if (segment == "Shows") "home-segment-shows" else "home-segment-episodes"),
                    label = { Text(segment) }
                )
            }
        }
        // The update banner folds down from under the header, and folds away again.
        AnimatedVisibility(
            visible = update != null,
            enter = expandVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle)) + fadeIn(tween(UnspliceMotion.Quick)),
            exit = shrinkVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Leave)) + fadeOut(tween(UnspliceMotion.Quick))
        ) {
            update?.let { release ->
                val bannerShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(bannerShape)
                        .background(Brush.horizontalGradient(listOf(UnsplicePrimaryContainer, UnspliceSurfaceElevated)))
                        .border(1.dp, UnsplicePrimary.copy(alpha = 0.32f), bannerShape)
                        .testTag("update-banner")
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(UnsplicePrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = UnsplicePrimary, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Unsplice v${release.version} is available", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (updateDownload.active) {
                                        val percent = updateDownload.fraction?.let { " ${(it * 100).toInt()}%" }.orEmpty()
                                        "Downloading update$percent…"
                                    } else {
                                        "Tap download to update in place."
                                    },
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = UnspliceOnPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { onDownloadUpdate(release) },
                                enabled = !updateDownload.active,
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = UnsplicePrimary,
                                    contentColor = UnspliceOnPrimary
                                )
                            ) {
                                Text(
                                    if (updateDownload.active) "Downloading…" else "Download",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        if (updateDownload.active) {
                            Spacer(Modifier.height(10.dp))
                            UnspliceProgressBar(fraction = updateDownload.fraction, height = 4.dp)
                        }
                    }
                }
            }
        }
        val bodyContent: @Composable () -> Unit = {
            if (homeSegment == "Episodes") {
                FiltersTab(
                    smartFilter = smartFilter,
                    smartQuery = smartQuery,
                    episodes = filteredEpisodes,
                    podcastsById = podcastsById,
                    onSelectFilter = onSelectSmartFilter,
                    onQueryChange = onSmartQueryChange,
                    onToggleStar = onToggleStar,
                    onToggleFinished = onToggleFinished,
                    onPlayEpisode = onPlayEpisode,
                    showHeader = false
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (podcasts.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                            EmptyStateCard(
                                icon = Icons.Filled.Podcasts,
                                title = "No podcasts yet",
                                subtitle = "Find shows in Discover or paste an RSS feed URL to start listening without ads.",
                                actionLabel = "Browse Discover",
                                onAction = onOpenDiscover
                            )
                        }
                    } else {
                        if (continueEpisodes.isNotEmpty()) {
                            Text(
                                "Continue listening",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 2.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                lazyItems(continueEpisodes, key = { it.id }) { ep ->
                                    val pod = podcastsById[ep.podcastId]
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = UnspliceSurface,
                                        border = BorderStroke(1.dp, UnspliceHairline),
                                        modifier = Modifier
                                            .width(268.dp)
                                            .clickable { if (pod != null) onPlayEpisode(ep, pod) }
                                            .testTag("continue-${ep.id}")
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                PodcastArtwork(pod?.title ?: ep.title, pod?.artworkUrl, size = 48.dp, cornerRadius = 12.dp)
                                                Spacer(Modifier.width(12.dp))
                                                EpisodeMetaTexts(ep, pod?.title, Modifier.weight(1f))
                                                FilledIconButton(
                                                    onClick = { if (pod != null) onPlayEpisode(ep, pod) },
                                                    shape = CircleShape,
                                                    colors = IconButtonDefaults.filledIconButtonColors(
                                                        containerColor = UnsplicePrimary,
                                                        contentColor = UnspliceOnPrimary
                                                    ),
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${ep.title}", modifier = Modifier.size(20.dp))
                                                }
                                            }
                                            val epDuration = ep.durationMs
                                            if (epDuration != null && epDuration > 0) {
                                                Spacer(Modifier.height(10.dp))
                                                UnspliceProgressBar(fraction = ep.positionMs.toFloat() / epDuration, height = 3.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UnspliceSearchField(
                                value = showQuery,
                                onValueChange = { showQuery = it },
                                label = "Search shows",
                                modifier = Modifier.weight(1f)
                            )
                            Box {
                                Surface(
                                    onClick = { sortMenuOpen = true },
                                    shape = RoundedCornerShape(50),
                                    color = UnspliceSurface,
                                    border = BorderStroke(1.dp, UnspliceHairline),
                                    modifier = Modifier.height(48.dp).testTag("library-sort")
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.SwapVert, contentDescription = null, tint = UnspliceSlate, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(sortMode, style = MaterialTheme.typography.labelMedium, color = UnspliceSlate, maxLines = 1, softWrap = false)
                                    }
                                }
                                DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                                    listOf("Recent", "Title", "Unplayed").forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text(mode) },
                                            leadingIcon = {
                                                if (mode == sortMode) {
                                                    Icon(Icons.Filled.Check, contentDescription = null, tint = UnsplicePrimary, modifier = Modifier.size(18.dp))
                                                }
                                            },
                                            onClick = { sortMode = mode; sortMenuOpen = false }
                                        )
                                    }
                                }
                            }
                        }
                        if (visiblePodcasts.isEmpty()) {
                            Box(Modifier.weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
                                EmptyStateCard(
                                    icon = Icons.Filled.Search,
                                    title = "No shows match your search",
                                    subtitle = "Try a different search, or clear it to see all your shows."
                                )
                            }
                        } else if (gridLayout) {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 148.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(visiblePodcasts, key = { it.id }) { podcast ->
                                    val unplayed = unplayedCounts[podcast.id] ?: 0
                                    Column(
                                        Modifier
                                            .clickable { onSelectPodcast(podcast.id) }
                                            .padding(bottom = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                                            PodcastArtwork(podcast.title, podcast.artworkUrl, size = maxWidth, cornerRadius = 16.dp)
                                            if (unplayed > 0) {
                                                Box(
                                                    Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                        .clip(CircleShape)
                                                        .background(UnspliceInk.copy(alpha = 0.85f))
                                                        .border(1.dp, UnsplicePrimary.copy(alpha = 0.55f), CircleShape)
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        "$unplayed",
                                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                                        color = UnsplicePrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            podcast.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = UnspliceIvory,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
                                itemsIndexed(visiblePodcasts, key = { _, it -> it.id }) { index, podcast ->
                                    val unplayed = unplayedCounts[podcast.id] ?: 0
                                    val latestPublished = latestPublishedByPodcast[podcast.id]?.let { formatPublished(it) }
                                    var menuOpen by remember(podcast.id) { mutableStateOf(false) }
                                    Column(Modifier.animateItem()) {
                                        if (index > 0) {
                                            HorizontalDivider(
                                                color = UnspliceHairline,
                                                thickness = 0.8.dp,
                                                modifier = Modifier.padding(start = 94.dp, end = 16.dp)
                                            )
                                        }
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clickable { onSelectPodcast(podcast.id) }
                                                .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PodcastArtwork(podcast.title, podcast.artworkUrl, size = 60.dp, cornerRadius = 14.dp)
                                            Spacer(Modifier.width(14.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    podcast.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = UnspliceIvory,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    Icon(
                                                        Icons.Filled.Shield,
                                                        contentDescription = null,
                                                        tint = if (podcast.autoSkip) UnsplicePrimary.copy(alpha = 0.85f) else UnspliceMuted,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    val subtitleText = buildString {
                                                        append(if (podcast.autoSkip) "Auto-skip on" else "Auto-skip off")
                                                        if (latestPublished != null) {
                                                            append(" \u2022 ")
                                                            append(latestPublished)
                                                        }
                                                    }
                                                    Text(
                                                        subtitleText,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = UnspliceSlate,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (unplayed > 0) {
                                                Spacer(Modifier.width(8.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = UnspliceSurfaceElevated,
                                                    border = BorderStroke(1.dp, UnspliceHairline)
                                                ) {
                                                    Text(
                                                        "$unplayed",
                                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                                        fontWeight = FontWeight.Bold,
                                                        color = UnspliceIvory,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                            Box {
                                                IconButton(onClick = { menuOpen = true }) {
                                                    Icon(
                                                        Icons.Filled.MoreVert,
                                                        contentDescription = "More options for ${podcast.title}",
                                                        tint = UnspliceMuted
                                                    )
                                                }
                                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                    DropdownMenuItem(
                                                        text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                                                        onClick = {
                                                            menuOpen = false
                                                            onRequestRemovePodcast(podcast)
                                                        }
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
        }
        if (onRefresh != null) {
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f)
            ) { bodyContent() }
        } else {
            Box(Modifier.weight(1f)) { bodyContent() }
        }
    }
}
