package com.unsplice

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Cross-show episode feed. Shown as its own screen historically; now embedded in Home behind the
 * Episodes segment, so [showHeader] is false there.
 */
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
    onPlayEpisode: (Episode, Podcast) -> Unit,
    showHeader: Boolean = true
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = if (showHeader) 14.dp else 0.dp, bottom = 10.dp)) {
            if (showHeader) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text("Filters", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    if (episodes.isNotEmpty()) {
                        Text(
                            if (episodes.size == 1) "1 episode" else "${episodes.size} episodes",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = UnspliceSlate,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 10.dp),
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
            UnspliceSearchField(
                value = smartQuery,
                onValueChange = onQueryChange,
                label = "Filter episodes across all shows",
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        if (episodes.isEmpty()) {
            Box(Modifier.weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Filled.FilterList,
                    title = "No episodes in $smartFilter",
                    subtitle = "Episodes matching this view will appear here automatically."
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                                        text = { Text(if (ep.finished) "Mark unplayed" else "Mark played") },
                                        onClick = { rowMenuOpen = false; onToggleFinished(ep) }
                                    )
                                }
                            }
                        },
                        modifier = Modifier.animateItem(),
                        onToggleStar = { onToggleStar(ep) },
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
    }
}
