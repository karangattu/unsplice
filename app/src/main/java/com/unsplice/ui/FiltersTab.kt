package com.unsplice

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Cross-show episode feed, shown on Home behind the Episodes segment. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FiltersTab(
    smartFilter: String,
    smartQuery: String,
    episodes: List<Episode>,
    podcastsById: Map<String, Podcast>,
    onSelectFilter: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleStar: (Episode) -> Unit,
    onToggleFinished: (Episode) -> Unit,
    onPlayEpisode: (Episode, Podcast) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "episode-search") {
            UnspliceSearchField(
                value = smartQuery,
                onValueChange = onQueryChange,
                label = "Search all episodes",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
            )
        }
        // Search scrolls away; the filters stay in reach.
        stickyHeader(key = "episode-filters") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(UnspliceInk)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("New Releases", "In Progress", "Downloaded", "Starred").forEach { name ->
                    UnspliceFilterChip(
                        selected = smartFilter == name,
                        label = name,
                        onClick = { onSelectFilter(name) },
                        modifier = Modifier.testTag("smart-filter-$name")
                    )
                }
            }
        }
        if (episodes.isEmpty()) {
            item(key = "episodes-empty") {
                EmptyStateCard(
                    icon = Icons.Filled.FilterList,
                    title = "No episodes in $smartFilter",
                    subtitle = "Episodes matching this view will appear here automatically.",
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        items(episodes, key = { it.id }) { ep ->
            val pod = podcastsById[ep.podcastId]
            var rowMenuOpen by remember(ep.id) { mutableStateOf(false) }
            EpisodeRow(
                episode = ep,
                podcast = pod,
                onPlay = { if (pod != null) onPlayEpisode(ep, pod) },
                trailing = {
                    Box {
                        IconButton(onClick = { rowMenuOpen = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "More options for ${ep.title}",
                                tint = UnspliceSlate
                            )
                        }
                        DropdownMenu(expanded = rowMenuOpen, onDismissRequest = { rowMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (ep.starred) "Unstar episode" else "Star episode") },
                                leadingIcon = {
                                    Icon(if (ep.starred) Icons.Filled.Star else Icons.Filled.StarBorder, contentDescription = null)
                                },
                                onClick = { rowMenuOpen = false; onToggleStar(ep) }
                            )
                            DropdownMenuItem(
                                text = { Text(if (ep.finished) "Mark unplayed" else "Mark played") },
                                leadingIcon = { Icon(Icons.Filled.CheckCircle, contentDescription = null) },
                                onClick = { rowMenuOpen = false; onToggleFinished(ep) }
                            )
                        }
                    }
                },
                modifier = Modifier.animateItem().padding(horizontal = 16.dp),
                leftSwipe = SwipeAction(
                    icon = Icons.Filled.CheckCircle,
                    label = if (ep.finished) "Unplayed" else "Played",
                    tint = UnsplicePrimary,
                    background = UnsplicePrimaryContainer,
                    onTrigger = { onToggleFinished(ep) }
                )
            )
        }
    }
}
