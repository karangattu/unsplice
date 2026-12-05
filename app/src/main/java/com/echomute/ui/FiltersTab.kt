package com.echomute

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)) {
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
                    // The card leans toward a swipe and springs back when the finger lifts.
                    val swipe = remember(ep.id) { Animatable(0f) }
                    val scope = rememberCoroutineScope()
                    val swipeOffset = swipe.value.coerceIn(-120f, 0f)
                    Surface(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .offset { IntOffset((swipeOffset * 0.35f).roundToInt(), 0) }
                            .pointerInput(ep.id, ep.finished) {
                                var travelled = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { travelled = 0f },
                                    onDragCancel = { scope.launch { swipe.animateTo(0f, UnspliceMotion.pop()) } },
                                    onDragEnd = {
                                        if (travelled < -160f) onToggleFinished(ep)
                                        scope.launch { swipe.animateTo(0f, UnspliceMotion.pop()) }
                                    },
                                    onHorizontalDrag = { _, dragAmount ->
                                        travelled += dragAmount
                                        scope.launch { swipe.snapTo(travelled) }
                                    }
                                )
                            },
                        shape = RoundedCornerShape(18.dp),
                        color = UnspliceSurface,
                        border = BorderStroke(1.dp, UnspliceHairline)
                    ) {
                        Column(Modifier.padding(13.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                PodcastArtwork(pod?.title ?: ep.title, pod?.artworkUrl, size = 48.dp, cornerRadius = 12.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        ep.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = UnspliceIvory,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    ep.publishedAt?.let { publishedAt ->
                                        Text(
                                            formatPublished(publishedAt),
                                            style = MaterialTheme.typography.bodySmall.tabular(),
                                            color = UnspliceSlate,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                    val meta = listOfNotNull(
                                        progressLabel(ep.positionMs, ep.durationMs, ep.finished),
                                        pod?.title
                                    )
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            meta.joinToString(" \u2022 "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = UnspliceMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                StarToggleButton(starred = ep.starred, onToggle = { onToggleStar(ep) })
                                Spacer(Modifier.width(2.dp))
                                FilledIconButton(
                                    onClick = { if (pod != null) onPlayEpisode(ep, pod) },
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = UnspliceMint,
                                        contentColor = UnspliceOnMint
                                    ),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${ep.title}", modifier = Modifier.size(20.dp))
                                }
                            }
                            val epDuration = ep.durationMs
                            if (!ep.finished && ep.positionMs > 0 && epDuration != null && epDuration > 0) {
                                Spacer(Modifier.height(10.dp))
                                UnspliceProgressBar(fraction = ep.positionMs.toFloat() / epDuration, height = 3.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
