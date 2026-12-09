package com.unsplice

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Subtitles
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun MiniPlayerBar(
    title: String,
    artistName: String,
    artworkUrl: String?,
    playing: Boolean,
    readPosition: () -> Long,
    duration: Long,
    segments: List<AdSegment>,
    autoSkip: Boolean,
    currentAd: AdSegment?,
    showUndoSkip: Boolean,
    onTogglePlayPause: () -> Unit,
    onExpand: () -> Unit,
    onSkipAd: (AdSegment) -> Unit,
    onUndoSkip: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    // The border warms to amber while an ad break is playing and cools again afterwards.
    val borderColor by animateColorAsState(
        targetValue = if (currentAd != null) UnspliceTangerine.copy(alpha = 0.55f) else UnspliceHairline,
        animationSpec = tween(UnspliceMotion.Standard),
        label = "miniPlayerBorder"
    )
    val playInteractions = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = UnspliceSurfaceElevated,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpand)
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val miniArtModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                    with(sharedTransitionScope) {
                        Modifier.sharedElement(
                            rememberSharedContentState(key = "player-artwork"),
                            animatedVisibilityScope = animatedVisibilityScope,
                            boundsTransform = { _, _ -> tween(UnspliceMotion.Slow, easing = UnspliceMotion.Settle) }
                        )
                    }
                } else {
                    Modifier
                }
                Box(miniArtModifier) {
                    PodcastArtwork(
                        title = artistName.ifBlank { title },
                        url = artworkUrl,
                        size = 44.dp,
                        cornerRadius = 11.dp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = UnspliceIvory,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (currentAd != null) {
                        Text(
                            formatAdRemainingLabel(currentAd, readPosition()),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = UnspliceTangerine,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            artistName.ifBlank { "Now Playing" },
                            style = MaterialTheme.typography.bodySmall,
                            color = UnspliceSlate,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                PlayingEqualizer(playing = playing, modifier = Modifier.padding(horizontal = 6.dp))
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    interactionSource = playInteractions,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = UnspliceSurfaceBright,
                        contentColor = UnspliceIvory
                    ),
                    modifier = Modifier.size(48.dp).pressScale(playInteractions)
                ) {
                    AnimatedIcon(playing) { isPlaying ->
                        Icon(
                            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause playback" else "Resume playback",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onExpand, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Filled.ExpandLess,
                        contentDescription = "Expand player",
                        tint = UnspliceSlate
                    )
                }
            }
            val adToolsVisible = currentAd != null || showUndoSkip
            val progressBottom by animateDpAsState(if (adToolsVisible) 6.dp else 4.dp, tween(UnspliceMotion.Standard), label = "miniProgressInset")
            if (duration > 0) {
                Box(Modifier.padding(horizontal = 12.dp).padding(bottom = progressBottom)) {
                    MiniPlaybackProgress(readPosition, duration, segments, autoSkip, highlightSkip = showUndoSkip)
                }
            }
            // "Skip ad" and "Undo skip" slide open under the controls instead of jumping into place.
            AnimatedVisibility(
                visible = adToolsVisible,
                enter = expandVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle)) + fadeIn(tween(UnspliceMotion.Quick)),
                exit = shrinkVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Leave)) + fadeOut(tween(UnspliceMotion.Quick))
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentAd != null) {
                        FilledTonalButton(
                            onClick = { onSkipAd(currentAd) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = UnspliceTangerineContainer,
                                contentColor = UnspliceTangerine
                            )
                        ) {
                            Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Skip ad", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                    if (showUndoSkip) {
                        OutlinedButton(
                            onClick = onUndoSkip,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, UnsplicePrimary.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = UnsplicePrimary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Undo skip", color = UnsplicePrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun NowPlayingSheet(
    visible: Boolean,
    title: String,
    artistName: String,
    artworkUrl: String?,
    playing: Boolean,
    readPosition: () -> Long,
    duration: Long,
    speed: Float,
    trimSilence: Boolean,
    voiceBoost: Boolean,
    sleepLabel: String,
    segments: List<AdSegment>,
    chapters: List<Chapter>,
    autoSkip: Boolean,
    canToggleAutoSkip: Boolean,
    episodeStatus: String?,
    episodeProgress: EpisodeProgress?,
    showPlayerChapters: Boolean,
    showPlayerAds: Boolean,
    hasTranscript: Boolean,
    currentAd: AdSegment?,
    showUndoSkip: Boolean,
    onCollapse: () -> Unit,
    onOpenShow: (() -> Unit)?,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onStepSpeed: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleTrimSilence: () -> Unit,
    onToggleVoiceBoost: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onSelectSpeed: (Float) -> Unit = {},
    onSelectSleepTimer: (String) -> Unit = {},
    onToggleAutoSkip: () -> Unit,
    onToggleChapters: () -> Unit,
    onShowAdBreaks: () -> Unit,
    onDismissAdBreaks: () -> Unit,
    onOpenTranscript: () -> Unit,
    onToggleChapterSkip: (Chapter, Long, AdSegment?) -> Unit,
    onKeepSegment: (AdSegment) -> Unit,
    onScanAds: () -> Unit,
    onSkipAd: (AdSegment) -> Unit,
    onUndoSkip: () -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null
) {
    val rawAuraColor = rememberPodcastAuraColor(artistName.ifBlank { title }, artworkUrl)
    val auraColor by animateColorAsState(rawAuraColor, tween(UnspliceMotion.Slow), label = "playerAura")
    val artScale by animateFloatAsState(if (playing) 1f else 0.93f, UnspliceMotion.pop(), label = "artworkScale")
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Settle)) { it } + fadeIn(tween(UnspliceMotion.Quick)),
        exit = slideOutVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Leave)) { it }
    ) {
        val position = readPosition()
        val sheetVisibilityScope = this
        BackHandler(enabled = visible, onBack = onCollapse)
        // The sheet follows the finger while it is dragged down, then springs back unless it was
        // pulled far enough to close.
        val dragY = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val dismissThresholdPx = with(LocalDensity.current) { 140.dp.toPx() }
        LaunchedEffect(visible) { if (visible) dragY.snapTo(0f) }
        Surface(
            color = UnspliceInk,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = dragY.value }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragY.value > dismissThresholdPx) onCollapse()
                            else scope.launch { dragY.animateTo(0f, UnspliceMotion.pop()) }
                        },
                        onDragCancel = { scope.launch { dragY.animateTo(0f, UnspliceMotion.pop()) } },
                        onVerticalDrag = { _, dragAmount ->
                            scope.launch { dragY.snapTo((dragY.value + dragAmount).coerceAtLeast(0f)) }
                        }
                    )
                }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to auraColor.copy(alpha = 0.55f),
                            0.42f to auraColor.copy(alpha = 0.18f),
                            0.72f to UnspliceInk,
                            1.0f to UnspliceInk
                        )
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val widePlayer = maxWidth >= 700.dp
                    val artSize = if (widePlayer) 240.dp else minOf(168.dp, maxHeight * 0.22f)
                    val artBoxSize = artSize + 24.dp

                    @Composable
                    fun TopBlock() {
                        Box(
                            Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(UnspliceIvory.copy(alpha = 0.25f))
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onCollapse) {
                                Icon(
                                    Icons.Filled.ExpandMore,
                                    contentDescription = "Collapse player",
                                    tint = UnspliceIvory
                                )
                            }
                            Column(
                                Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    "NOW PLAYING",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                    color = UnspliceIvory.copy(alpha = 0.65f),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.size(48.dp))
                        }
                    }

                    @Composable
                    fun ArtworkBlock() {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(artBoxSize)
                                .background(
                                    Brush.radialGradient(
                                        listOf(auraColor.copy(alpha = 0.28f), UnsplicePrimary.copy(alpha = 0.06f), Color.Transparent)
                                    ),
                                    CircleShape
                                )
                        ) {
                            val sheetArtModifier = if (sharedTransitionScope != null) {
                                with(sharedTransitionScope) {
                                    Modifier.sharedElement(
                                        rememberSharedContentState(key = "player-artwork"),
                                        animatedVisibilityScope = sheetVisibilityScope,
                                        boundsTransform = { _, _ -> tween(UnspliceMotion.Slow, easing = UnspliceMotion.Settle) }
                                    )
                                }
                            } else {
                                Modifier
                            }
                            Box(
                                sheetArtModifier.graphicsLayer {
                                    scaleX = artScale
                                    scaleY = artScale
                                }
                            ) {
                                PodcastArtwork(
                                    title = artistName.ifBlank { title },
                                    url = artworkUrl,
                                    size = artSize,
                                    cornerRadius = 22.dp
                                )
                            }
                        }
                    }

                    @Composable
                    fun TitleBlock() {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = UnspliceIvory,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (artistName.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    artistName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = UnsplicePrimary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = if (onOpenShow != null) Modifier.clickable(onClick = onOpenShow) else Modifier
                                )
                            }
                        }
                    }

                    @Composable
                    fun AdStatusPill() {
                        AnimatedVisibility(
                            visible = currentAd != null || showUndoSkip,
                            enter = expandVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle)) + fadeIn(tween(UnspliceMotion.Quick)),
                            exit = shrinkVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Leave)) + fadeOut(tween(UnspliceMotion.Quick))
                        ) {
                            Column {
                                Spacer(Modifier.height(14.dp))
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (currentAd != null) UnspliceTangerineContainer.copy(alpha = 0.9f) else UnsplicePrimaryContainer.copy(alpha = 0.7f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (currentAd != null) UnspliceTangerine.copy(alpha = 0.35f) else UnsplicePrimary.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            if (currentAd != null) formatAdRemainingLabel(currentAd, position) else "Skipped ad segment",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = if (currentAd != null) UnspliceTangerine else UnsplicePrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (currentAd != null) {
                                            FilledTonalButton(
                                                onClick = { onSkipAd(currentAd) },
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.heightIn(min = 48.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = UnspliceTangerine,
                                                    contentColor = UnspliceOnTangerine
                                                )
                                            ) {
                                                Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Skip ad", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            }
                                        }
                                        if (showUndoSkip) {
                                            OutlinedButton(
                                                onClick = onUndoSkip,
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.heightIn(min = 48.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                border = BorderStroke(1.dp, UnsplicePrimary.copy(alpha = 0.5f))
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = UnsplicePrimary, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Undo skip", color = UnsplicePrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    @Composable
                    fun TransportRow() {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(30.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SeekButton(label = "15", mirrored = false, contentDescription = "Rewind 15 seconds") {
                                onSeek((position - 15_000).coerceAtLeast(0))
                            }
                            val playInteractions = remember { MutableInteractionSource() }
                            FilledIconButton(
                                onClick = onTogglePlayPause,
                                interactionSource = playInteractions,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = UnsplicePrimary,
                                    contentColor = UnspliceOnPrimary
                                ),
                                modifier = Modifier.size(72.dp).pressScale(playInteractions, pressedScale = 0.9f)
                            ) {
                                AnimatedIcon(playing) { isPlaying ->
                                    Icon(
                                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                            SeekButton(label = "30", mirrored = true, contentDescription = "Forward 30 seconds") {
                                onSeek((position + 30_000).coerceAtMost(duration))
                            }
                        }
                    }

                    @Composable
                    fun DetailsList(modifier: Modifier) {
                        LazyColumn(
                            modifier = modifier,
                            contentPadding = PaddingValues(bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item(key = "player-ad-breaks") {
                                Surface(
                                    onClick = onShowAdBreaks,
                                    shape = RoundedCornerShape(16.dp),
                                    color = UnspliceSurface,
                                    border = BorderStroke(1.dp, UnspliceHairline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(UnspliceTangerineContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.FastForward, contentDescription = null, tint = UnspliceTangerine, modifier = Modifier.size(18.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text("Ad breaks", style = MaterialTheme.typography.labelLarge, color = UnspliceIvory)
                                            Text(
                                                remember(segments, autoSkip) { formatAdSummary(segments, autoSkip) }
                                                    ?: "Review or scan for ads",
                                                style = MaterialTheme.typography.bodySmall.tabular(),
                                                color = UnspliceSlate
                                            )
                                        }
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = UnspliceMuted
                                        )
                                    }
                                }
                            }
                            item(key = "player-controls") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = UnspliceSurface,
                                    border = BorderStroke(1.dp, UnspliceHairline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        var speedMenuOpen by remember { mutableStateOf(false) }
                                        var sleepMenuOpen by remember { mutableStateOf(false) }
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(UnspliceSurfaceElevated)
                                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    modifier = Modifier.size(48.dp).testTag("speed-down"),
                                                    onClick = { onStepSpeed(-0.1f) }
                                                ) {
                                                    Icon(Icons.Filled.Remove, contentDescription = "Decrease speed", tint = UnspliceIvory, modifier = Modifier.size(16.dp))
                                                }
                                                Box {
                                                    TextButton(
                                                        onClick = { speedMenuOpen = true },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Text(
                                                            "${speed}x",
                                                            fontWeight = FontWeight.Bold,
                                                            color = UnsplicePrimary,
                                                            style = MaterialTheme.typography.labelLarge.tabular(),
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                    DropdownMenu(expanded = speedMenuOpen, onDismissRequest = { speedMenuOpen = false }) {
                                                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f).forEach { option ->
                                                            val optionLabel = if (option % 1f == 0f) "${option.toInt()}x" else "${option}x"
                                                            DropdownMenuItem(
                                                                text = { Text(optionLabel) },
                                                                leadingIcon = if (kotlin.math.abs(option - speed) < 0.001f) {
                                                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = UnsplicePrimary) }
                                                                } else {
                                                                    null
                                                                },
                                                                onClick = {
                                                                    speedMenuOpen = false
                                                                    onSelectSpeed(option)
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                                IconButton(
                                                    modifier = Modifier.size(48.dp).testTag("speed-up"),
                                                    onClick = { onStepSpeed(0.1f) }
                                                ) {
                                                    Icon(Icons.Filled.Add, contentDescription = "Increase speed", tint = UnspliceIvory, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Box {
                                                UnspliceFilterChip(
                                                    selected = sleepLabel != "Off",
                                                    label = "Sleep: $sleepLabel",
                                                    leadingIcon = Icons.Filled.Bedtime,
                                                    onClick = { sleepMenuOpen = true }
                                                )
                                                DropdownMenu(expanded = sleepMenuOpen, onDismissRequest = { sleepMenuOpen = false }) {
                                                    listOf("Off", "5m", "10m", "15m", "30m", "45m", "60m", "End of ep").forEach { option ->
                                                        DropdownMenuItem(
                                                            text = { Text(if (option == "End of ep") "End of episode" else option) },
                                                            leadingIcon = if (option == sleepLabel) {
                                                                { Icon(Icons.Filled.Check, contentDescription = null, tint = UnsplicePrimary) }
                                                            } else {
                                                                null
                                                            },
                                                            onClick = {
                                                                sleepMenuOpen = false
                                                                onSelectSleepTimer(option)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        FlowRow(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            UnspliceFilterChip(
                                                selected = autoSkip,
                                                enabled = canToggleAutoSkip,
                                                label = if (autoSkip) "Auto-skip: ON" else "Auto-skip: OFF",
                                                leadingIcon = Icons.Filled.Shield,
                                                onClick = onToggleAutoSkip
                                            )
                                            UnspliceFilterChip(
                                                selected = trimSilence,
                                                label = "Trim silence",
                                                leadingIcon = Icons.Filled.GraphicEq,
                                                onClick = onToggleTrimSilence
                                            )
                                            UnspliceFilterChip(
                                                selected = voiceBoost,
                                                label = "Voice boost",
                                                leadingIcon = Icons.Filled.RecordVoiceOver,
                                                onClick = onToggleVoiceBoost
                                            )
                                            if (chapters.isNotEmpty()) {
                                                UnspliceFilterChip(
                                                    selected = showPlayerChapters,
                                                    label = "Chapters (${chapters.size})",
                                                    leadingIcon = Icons.AutoMirrored.Filled.List,
                                                    onClick = onToggleChapters
                                                )
                                            }
                                            if (hasTranscript) {
                                                AssistChip(
                                                    onClick = onOpenTranscript,
                                                    label = { Text("Transcript") },
                                                    leadingIcon = {
                                                        Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    },
                                                    shape = RoundedCornerShape(50),
                                                    colors = AssistChipDefaults.assistChipColors(
                                                        containerColor = UnspliceSurfaceElevated,
                                                        labelColor = UnspliceSlate,
                                                        leadingIconContentColor = UnspliceSlate
                                                    ),
                                                    border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = UnspliceHairline),
                                                    modifier = Modifier.heightIn(min = 40.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (showPlayerChapters && chapters.isNotEmpty()) {
                                item(key = "player-chapters") {
                                    val activeChapter = remember(chapters, position, duration) { currentChapter(chapters, position, duration) }
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = UnspliceSurface,
                                        border = BorderStroke(1.dp, UnspliceHairline),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            chapters.forEachIndexed { idx, ch ->
                                                val chEnd = ch.endMs ?: chapters.getOrNull(idx + 1)?.startMs ?: duration
                                                val skippedSeg = segments.firstOrNull { it.startMs == ch.startMs && it.source == "chapter" }
                                                val isActive = activeChapter?.startMs == ch.startMs
                                                Row(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (isActive) UnsplicePrimaryContainer else Color.Transparent)
                                                        .heightIn(min = 48.dp)
                                                        .clickable { onSeek(ch.startMs) }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        formatTime(ch.startMs),
                                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                                        color = if (isActive) UnsplicePrimary else UnspliceSlate,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.width(52.dp)
                                                    )
                                                    Text(
                                                        ch.title,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (isActive) UnspliceIvory else UnspliceIvory.copy(alpha = 0.88f),
                                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                        modifier = Modifier.weight(1f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    TextButton(
                                                        onClick = { onToggleChapterSkip(ch, chEnd, skippedSeg) },
                                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                                    ) {
                                                        Text(
                                                            if (skippedSeg != null) "Unskip" else "Skip",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = UnspliceTangerine,
                                                            maxLines = 1,
                                                            softWrap = false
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

                    if (widePlayer) {
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TopBlock()
                            Spacer(Modifier.height(16.dp))
                            Row(
                                Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(28.dp)
                            ) {
                                Column(
                                    Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    ArtworkBlock()
                                    Spacer(Modifier.height(18.dp))
                                    TitleBlock()
                                }
                                Column(Modifier.weight(1.15f)) {
                                    AdStatusPill()
                                    Spacer(Modifier.height(18.dp))
                                    PlaybackProgress(position, duration, segments, chapters, autoSkip, highlightSkip = showUndoSkip, onSeek = onSeek)
                                    Spacer(Modifier.height(14.dp))
                                    TransportRow()
                                    Spacer(Modifier.height(20.dp))
                                    DetailsList(Modifier.weight(1f).fillMaxWidth())
                                }
                            }
                        }
                    } else {
                        Column(
                            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TopBlock()
                            Spacer(Modifier.height(14.dp))
                            ArtworkBlock()
                            Spacer(Modifier.height(18.dp))
                            TitleBlock()
                            AdStatusPill()
                            Spacer(Modifier.height(18.dp))
                            PlaybackProgress(position, duration, segments, chapters, autoSkip, highlightSkip = showUndoSkip, onSeek = onSeek)
                            Spacer(Modifier.height(14.dp))
                            TransportRow()
                            Spacer(Modifier.height(20.dp))
                            DetailsList(Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
                // Notices raised from the full player (sleep timer, auto-skip, kept breaks) appear
                // here, above the player, rather than behind it.
                NoticeHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
            }
        }
        if (visible && showPlayerAds) {
            val isScanning = episodeProgress != null || episodeStatus in listOf("QUEUED", "DOWNLOADING", "PROCESSING")
            ModalBottomSheet(
                onDismissRequest = onDismissAdBreaks,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = UnspliceSurface,
                contentColor = UnspliceIvory
            ) {
                DarkSheetSystemBars()
                Column(
                    Modifier.fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Ad breaks",
                                style = MaterialTheme.typography.titleLarge,
                                color = UnspliceIvory
                            )
                            Text(
                                if (autoSkip) "Auto-skip enabled for this show" else "Auto-skip disabled • manual skip only",
                                style = MaterialTheme.typography.bodySmall,
                                color = UnspliceSlate
                            )
                        }
                        IconButton(onClick = onDismissAdBreaks) {
                            Icon(Icons.Filled.Close, contentDescription = "Close ad breaks", tint = UnspliceSlate)
                        }
                    }
                    if (!isScanning && episodeStatus != null) {
                        FilledTonalButton(
                            onClick = onScanAds,
                            modifier = Modifier.heightIn(min = 48.dp),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = UnspliceSurfaceElevated,
                                contentColor = UnspliceIvory
                            )
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan again")
                        }
                    }
                    if (segments.isNotEmpty()) {
                        AdBreakLegend(Modifier.padding(top = 2.dp))
                    }
                    if (isScanning) {
                        val scanLabel = episodeProgress?.summary() ?: when (episodeStatus) {
                            "PROCESSING" -> "Finding ads…"
                            "DOWNLOADING" -> "Downloading episode…"
                            else -> "Queued for ad scan…"
                        }
                        Text(scanLabel, style = MaterialTheme.typography.bodySmall.tabular(), color = UnsplicePrimary, fontWeight = FontWeight.Medium)
                        UnspliceProgressBar(fraction = episodeProgress?.percent?.let { it / 100f }, height = 4.dp)
                    } else if (segments.isEmpty()) {
                        Text(
                            "No ad breaks detected yet for this episode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = UnspliceSlate
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = UnspliceSurfaceElevated,
                            border = BorderStroke(1.dp, UnspliceHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                segments.forEachIndexed { idx, seg ->
                                    if (idx > 0) HorizontalDivider(color = UnspliceHairline)
                                    val isCurrentSeg = position >= seg.startMs && position < seg.endMs
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isCurrentSeg) UnspliceTangerineContainer else Color.Transparent)
                                            .heightIn(min = 56.dp)
                                            .clickable(onClickLabel = "Play from this point") { onSeek(seg.startMs) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f).padding(end = 6.dp)) {
                                            Text(
                                                "${formatTime(seg.startMs)} – ${formatTime(seg.endMs)}",
                                                style = MaterialTheme.typography.bodySmall.tabular(),
                                                color = if (isCurrentSeg) UnspliceTangerine else UnspliceIvory,
                                                fontWeight = FontWeight.SemiBold,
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
                                            onClick = { onSkipAd(seg) },
                                            shape = RoundedCornerShape(50),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = UnspliceTangerineContainer,
                                                contentColor = UnspliceTangerine
                                            ),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Skip ad", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                        TextButton(
                                            onClick = { onKeepSegment(seg) },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Keep audio", style = MaterialTheme.typography.labelMedium, color = UnsplicePrimary, maxLines = 1, softWrap = false)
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
