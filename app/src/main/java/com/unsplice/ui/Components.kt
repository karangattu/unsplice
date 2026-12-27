package com.unsplice

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag as semanticsTestTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.scale
import androidx.core.view.WindowCompat
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return if (min >= 60) "%d:%02d:%02d".format(min / 60, min % 60, sec) else "%02d:%02d".format(min, sec)
}

/**
 * Returns [value], or the last non-null value once it is cleared. Lets a composable keep its
 * content while it animates out, instead of blanking the moment its data goes away.
 */
@Composable
internal fun <T> retainLast(value: T?): T? {
    val holder = remember { object { var last: T? = null } }
    if (value != null) holder.last = value
    return holder.last
}

@Composable
internal fun DarkSheetSystemBars() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        window?.let {
            WindowCompat.getInsetsController(it, it.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
            if (Build.VERSION.SDK_INT >= 29) it.isNavigationBarContrastEnforced = false
        }
    }
}

@Composable
internal fun UnspliceBrandLockup(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.unsplice_logo),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.width(38.dp).height(25.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "Unsplice",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = UnspliceIvory,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** The one top app bar: every screen gets the same height, title style and back button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UnspliceTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = title,
        modifier = modifier,
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        },
        actions = actions,
        // The app scaffold already pads its content past the status bar.
        windowInsets = WindowInsets(0),
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = UnspliceInk,
            titleContentColor = UnspliceIvory,
            navigationIconContentColor = UnspliceIvory,
            actionIconContentColor = UnspliceIvory
        )
    )
}

@Composable
internal fun TopBarTitle(text: String) {
    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
}

@Composable
internal fun SettingsAction(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag("open-settings")) {
        Icon(Icons.Filled.Settings, contentDescription = "Settings")
    }
}

@Composable
internal fun UnspliceFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true
) {
    FilterChip(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        shape = RoundedCornerShape(50),
        leadingIcon = leadingIcon?.let {
            { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp)) }
        },
        label = {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = UnspliceSurfaceElevated,
            labelColor = UnspliceSlate,
            iconColor = UnspliceSlate,
            selectedContainerColor = UnsplicePrimaryContainer,
            selectedLabelColor = UnsplicePrimary,
            selectedLeadingIconColor = UnsplicePrimary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = UnspliceHairline,
            selectedBorderColor = UnsplicePrimary.copy(alpha = 0.40f),
            borderWidth = 1.dp,
            selectedBorderWidth = 1.dp
        ),
        modifier = modifier.heightIn(min = 40.dp)
    )
}

@Composable
internal fun UnspliceProgressBar(
    fraction: Float?,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    color: Color = UnsplicePrimary,
    trackColor: Color = UnspliceTrack
) {
    val barModifier = modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50))
    if (fraction != null) {
        val clamped = fraction.coerceIn(0f, 1f)
        // Progress arrives in jumps; gliding to each new value reads as movement rather than ticking.
        val gliding by animateFloatAsState(
            targetValue = clamped,
            animationSpec = tween(UnspliceMotion.Standard, easing = LinearEasing),
            label = "progress"
        )
        LinearProgressIndicator(
            progress = { gliding },
            modifier = barModifier,
            color = color,
            trackColor = trackColor
        )
    } else {
        LinearProgressIndicator(
            modifier = barModifier,
            color = color,
            trackColor = trackColor
        )
    }
}

@Composable
internal fun PlaybackProgress(
    position: Long,
    duration: Long,
    segments: List<AdSegment>,
    chapters: List<Chapter> = emptyList(),
    autoSkip: Boolean = true,
    highlightSkip: Boolean = false,
    onSeek: (Long) -> Unit
) {
    if (duration <= 0) return
    var scrubPosition by remember(duration) { mutableStateOf<Long?>(null) }
    val shownPosition = scrubPosition ?: position
    val fraction = (shownPosition.toFloat() / duration).coerceIn(0f, 1f)
    val skipPulse = remember { Animatable(0f) }
    LaunchedEffect(highlightSkip) {
        if (highlightSkip) {
            skipPulse.snapTo(0f)
            skipPulse.animateTo(1f, tween(220, easing = UnspliceMotion.Settle))
            skipPulse.animateTo(0f, tween(480, easing = UnspliceMotion.Leave))
        }
    }
    val activeChapter = remember(chapters, shownPosition, duration) { currentChapter(chapters, shownPosition, duration) }
    Column {
        if (activeChapter != null && activeChapter.title.isNotBlank()) {
            AnimatedContent(
                targetState = activeChapter.title,
                transitionSpec = {
                    (fadeIn(tween(UnspliceMotion.Standard)) + slideInVertically(tween(UnspliceMotion.Standard, easing = UnspliceMotion.Settle)) { it / 2 })
                        .togetherWith(fadeOut(tween(UnspliceMotion.Quick)))
                },
                label = "chapterTitle"
            ) { chapterTitle ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(UnsplicePrimary)
                    )
                    Text(
                        chapterTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = UnsplicePrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("current-chapter-title")
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(6.dp).clearAndSetSemantics { }) {
                val y = size.height / 2
                drawLine(UnspliceTrack, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                if (fraction > 0) drawLine(UnsplicePrimary, Offset(0f, y), Offset(size.width * fraction, y), size.height, StrokeCap.Round)
                val minWidthPx = 3.dp.toPx()
                segments.forEach { ad ->
                    val start = (ad.startMs.toFloat() / duration).coerceIn(0f, 1f) * size.width
                    val rawEnd = (ad.endMs.toFloat() / duration).coerceIn(0f, 1f) * size.width
                    val end = maxOf(rawEnd, (start + minWidthPx).coerceAtMost(size.width))
                    val color = if (autoSkip && ad.confidence >= AUTO_SKIP_CONFIDENCE) UnspliceTangerine else UnspliceTangerine.copy(alpha = 0.55f)
                    if (end > start) {
                        drawLine(color, Offset(start, y), Offset(end, y), size.height, StrokeCap.Round)
                        if (skipPulse.value > 0f && kotlin.math.abs(position - ad.endMs) <= 5_000L) {
                            drawLine(
                                UnsplicePrimary.copy(alpha = 0.65f * skipPulse.value),
                                Offset(start, y),
                                Offset(end, y),
                                size.height + 6.dp.toPx() * skipPulse.value,
                                StrokeCap.Round
                            )
                        }
                    }
                }
                if (skipPulse.value > 0f) {
                    drawCircle(
                        color = UnsplicePrimary.copy(alpha = 0.45f * skipPulse.value),
                        radius = 8.dp.toPx() + 10.dp.toPx() * skipPulse.value,
                        center = Offset(size.width * fraction, y)
                    )
                }
                chapters.forEach { chapter ->
                    if (chapter.startMs in 1 until duration) {
                        val x = (chapter.startMs.toFloat() / duration).coerceIn(0f, 1f) * size.width
                        drawLine(UnspliceIvory.copy(alpha = 0.72f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                    }
                }
            }
            Slider(
                value = shownPosition.toFloat().coerceIn(0f, duration.toFloat()),
                onValueChange = { scrubPosition = it.toLong() },
                onValueChangeFinished = {
                    scrubPosition?.let(onSeek)
                    scrubPosition = null
                },
                valueRange = 0f..duration.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = UnspliceIvory,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth().height(44.dp).semantics {
                    contentDescription = "Playback position"
                    stateDescription = "${formatTime(shownPosition)} of ${formatTime(duration)}"
                }
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                formatTime(shownPosition),
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                formatTime(duration),
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun MiniPlaybackProgress(
    readPosition: () -> Long,
    duration: Long,
    segments: List<AdSegment>,
    autoSkip: Boolean = true,
    highlightSkip: Boolean = false
) {
    if (duration <= 0) return
    val skipPulse = remember { Animatable(0f) }
    LaunchedEffect(highlightSkip) {
        if (highlightSkip) {
            skipPulse.snapTo(0f)
            skipPulse.animateTo(1f, tween(220, easing = UnspliceMotion.Settle))
            skipPulse.animateTo(0f, tween(480, easing = UnspliceMotion.Leave))
        }
    }
    Canvas(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)).clearAndSetSemantics { }) {
        val fraction = (readPosition().toFloat() / duration).coerceIn(0f, 1f)
        val y = size.height / 2
        drawLine(UnspliceTrack, Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
        if (fraction > 0) drawLine(UnsplicePrimary, Offset(0f, y), Offset(size.width * fraction, y), size.height, StrokeCap.Round)
        val minWidthPx = 2.dp.toPx()
        segments.forEach { ad ->
            val start = (ad.startMs.toFloat() / duration).coerceIn(0f, 1f) * size.width
            val rawEnd = (ad.endMs.toFloat() / duration).coerceIn(0f, 1f) * size.width
            val end = maxOf(rawEnd, (start + minWidthPx).coerceAtMost(size.width))
            val color = if (autoSkip && ad.confidence >= AUTO_SKIP_CONFIDENCE) UnspliceTangerine else UnspliceTangerine.copy(alpha = 0.55f)
            if (end > start) drawLine(color, Offset(start, y), Offset(end, y), size.height, StrokeCap.Round)
        }
        if (skipPulse.value > 0f) {
            drawLine(
                UnsplicePrimary.copy(alpha = 0.6f * skipPulse.value),
                Offset(0f, y),
                Offset(size.width * fraction, y),
                size.height + 2.dp.toPx() * skipPulse.value,
                StrokeCap.Round
            )
        }
    }
}

@Composable
internal fun PlayingEqualizer(playing: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.height(18.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(9.dp, 14.dp, 7.dp).forEachIndexed { index, height ->
            Box(
                Modifier
                    .width(3.dp)
                    .height(if (playing) height else 0.dp)
                    .clip(RoundedCornerShape(50))
                    .background(UnsplicePrimary)
                    .testTag("equalizer-bar-$index")
            )
        }
    }
}

/**
 * A settings row whose value is chosen from [options] in a dropdown menu. Rows without
 * options are plain actions ([hasAction]) and show a chevron instead of a menu affordance.
 * Values are never changed by blind tap-to-cycle.
 */
@Composable
internal fun SettingValueRow(
    label: String,
    value: String,
    options: List<String> = emptyList(),
    onSelectOption: (String) -> Unit = {},
    hasAction: Boolean = false,
    onClick: () -> Unit = {}
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = options.isNotEmpty() || hasAction) {
                    if (options.isNotEmpty()) menuOpen = true else onClick()
                }
                .padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = UnspliceSurfaceBright,
                border = BorderStroke(1.dp, UnspliceHairline)
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        value,
                        color = UnsplicePrimary,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (options.isNotEmpty()) {
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = UnspliceSlate,
                            modifier = Modifier.size(16.dp)
                        )
                    } else if (hasAction) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = UnspliceSlate,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        if (options.isNotEmpty()) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        leadingIcon = if (option == value) {
                            { Icon(Icons.Filled.Check, contentDescription = null, tint = UnsplicePrimary) }
                        } else {
                            null
                        },
                        onClick = {
                            menuOpen = false
                            onSelectOption(option)
                        }
                    )
                }
            }
        }
    }
}

/** Plain-language outcome for a detected break: what will actually happen during playback. */
internal fun adBreakOutcomeLabel(seg: AdSegment): String =
    if (seg.confidence >= AUTO_SKIP_CONFIDENCE) "Will auto-skip" else "Tap Skip ad to skip"

/** The colour key for ad markers, shown wherever breaks are listed or drawn on the scrubber. */
@Composable
internal fun AdBreakLegend(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AdLegendSwatch(UnspliceTangerine, "Will auto-skip")
        AdLegendSwatch(UnspliceTangerine.copy(alpha = 0.55f), "Manual skip")
        AdLegendSwatch(UnsplicePrimary, "Played")
    }
}

@Composable
private fun AdLegendSwatch(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(18.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = UnspliceSlate)
    }
}

@Composable
internal fun SeekButton(label: String, mirrored: Boolean, contentDescription: String, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        interactionSource = interactions,
        modifier = Modifier.size(56.dp).pressScale(interactions, pressedScale = 0.9f)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Filled.Replay,
                contentDescription = null,
                tint = UnspliceIvory,
                modifier = Modifier.size(36.dp).graphicsLayer { scaleX = if (mirrored) -1f else 1f }
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = UnspliceIvory,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

private val artworkClient = OkHttpClient()
private val artworkCache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}
private val auraColorCache = LruCache<String, Int>(256)

private fun computeAuraFromBitmap(url: String, bitmap: Bitmap): Int? {
    auraColorCache.get(url)?.let { return it }
    val scaled = bitmap.scale(16, 16)
    val pixels = IntArray(16 * 16)
    scaled.getPixels(pixels, 0, 16, 0, 0, 16, 16)
    if (scaled !== bitmap) scaled.recycle()
    val aura = extractArtworkAuraArgb(pixels)
    if (aura != null) auraColorCache.put(url, aura)
    return aura
}

private suspend fun loadArtwork(url: String, pixels: Int): Bitmap? {
    if (!httpUrl(url)) return null
    val key = "$url@$pixels"
    artworkCache.get(key)?.let { cached ->
        if (auraColorCache.get(url) == null) computeAuraFromBitmap(url, cached)
        return cached
    }
    val request = runCatching { Request.Builder().url(url).build() }.getOrNull() ?: return null
    return suspendCancellableCoroutine { continuation ->
        val call = artworkClient.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                val bitmap = try {
                    response.use {
                        val source = it.body?.source()
                        if (!it.isSuccessful || source == null || source.request(5 * 1024 * 1024L + 1)) null
                        else {
                            val bytes = source.readByteArray()
                            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                            if (options.outWidth <= 0 || options.outHeight <= 0) null else {
                                var sample = 1
                                while (maxOf(options.outWidth, options.outHeight) / sample > pixels * 2 && sample < (1 shl 29)) sample *= 2
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                            }
                        }
                    }
                } catch (_: Exception) { null }
                if (bitmap != null) {
                    artworkCache.put(key, bitmap)
                    computeAuraFromBitmap(url, bitmap)
                }
                if (continuation.isActive) continuation.resume(bitmap)
            }
        })
    }
}

@Composable
internal fun rememberPodcastAuraColor(title: String, url: String?): Color {
    val fallback = remember(title) { Color(fallbackArtworkAuraArgb(title)) }
    val cachedAura = url?.let { auraColorCache.get(it) }
    val resolvedArgb by produceState<Int?>(initialValue = cachedAura, url) {
        if (url == null) {
            value = null
            return@produceState
        }
        auraColorCache.get(url)?.let {
            value = it
            return@produceState
        }
        loadArtwork(url, 128)
        value = auraColorCache.get(url)
    }
    val target = resolvedArgb?.let(::Color) ?: fallback
    val animated by animateColorAsState(targetValue = target, animationSpec = tween(420), label = "artworkAura")
    return animated
}

private fun artworkGradient(seed: String): Brush {
    val (start, end) = ArtworkPalette[artworkPaletteIndex(seed)]
    return Brush.linearGradient(listOf(Color(start), Color(end)))
}

@Composable
internal fun PodcastArtwork(title: String, url: String?, size: Dp = 44.dp, cornerRadius: Dp = 10.dp) {
    val pixels = (size.value * LocalContext.current.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
    val bitmap by produceState<Bitmap?>(initialValue = null, url, pixels) {
        value = null
        value = url?.let { loadArtwork(it, pixels) }
    }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(artworkGradient(title), shape)
            .border(1.dp, UnspliceHairline, shape),
        contentAlignment = Alignment.Center
    ) {
        // Covers fade in over the initials, so a loading list never blinks as images arrive.
        Crossfade(targetState = bitmap, animationSpec = tween(UnspliceMotion.Slow), label = "artwork") { loaded ->
            if (loaded == null) {
                val initials = title.take(2).uppercase()
                Text(
                    initials,
                    modifier = Modifier.clearAndSetSemantics {
                        semanticsTestTag = "podcast-artwork-initials-$initials"
                    },
                    style = if (size >= 80.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = UnspliceIvory
                )
            } else {
                Image(
                    loaded.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(shape).testTag("podcast-artwork-image")
                )
            }
        }
    }
}

/** Star toggle that pops when tapped and swaps its icon with a scale and fade. */
@Composable
internal fun StarToggleButton(
    starred: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    starredLabel: String = "Unstar episode",
    unstarredLabel: String = "Star episode"
) {
    val interactions = remember { MutableInteractionSource() }
    IconButton(onClick = onToggle, interactionSource = interactions, modifier = modifier.pressScale(interactions)) {
        AnimatedIcon(starred) { isStarred ->
            Icon(
                if (isStarred) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = if (isStarred) starredLabel else unstarredLabel,
                tint = if (isStarred) UnspliceTangerine else UnspliceMuted,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

/** Title, date and progress lines shared by every episode row variant. */
@Composable
internal fun EpisodeMetaTexts(
    episode: Episode,
    podcastTitle: String?,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Text(
            episode.title,
            style = MaterialTheme.typography.titleMedium,
            color = UnspliceIvory,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        episode.publishedAt?.let { publishedAt ->
            Text(
                formatPublished(publishedAt),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = UnspliceSlate,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        val meta = listOfNotNull(
            progressLabel(episode.positionMs, episode.durationMs, episode.finished),
            podcastTitle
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
}

/**
 * Compact row for the Home episodes feed: artwork, shared meta texts, an overflow slot and one
 * play button. Starring lives in the overflow; a starred episode shows a small star.
 */
@Composable
internal fun EpisodeRow(
    episode: Episode,
    podcast: Podcast?,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    leftSwipe: SwipeAction? = null,
    rightSwipe: SwipeAction? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    SwipeActionBox(
        key = episode.id,
        modifier = modifier.fillMaxWidth(),
        leftAction = leftSwipe,
        rightAction = rightSwipe
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = UnspliceSurface,
            border = BorderStroke(1.dp, UnspliceHairline)
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PodcastArtwork(podcast?.title ?: episode.title, podcast?.artworkUrl, size = 48.dp, cornerRadius = 12.dp)
                    Spacer(Modifier.width(12.dp))
                    EpisodeMetaTexts(episode, podcast?.title, Modifier.weight(1f))
                    if (episode.starred) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = "Starred",
                            tint = UnspliceTangerine,
                            modifier = Modifier.padding(start = 8.dp).size(16.dp)
                        )
                    }
                    trailing?.invoke()
                    FilledIconButton(
                        onClick = onPlay,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = UnsplicePrimaryContainer,
                            contentColor = UnsplicePrimary
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${episode.title}", modifier = Modifier.size(20.dp))
                    }
                }
                val epDuration = episode.durationMs
                if (!episode.finished && episode.positionMs > 0 && epDuration != null && epDuration > 0) {
                    Spacer(Modifier.height(10.dp))
                    UnspliceProgressBar(fraction = episode.positionMs.toFloat() / epDuration, height = 3.dp)
                }
            }
        }
    }
}

@Composable
internal fun UnspliceSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Search,
    onSubmit: () -> Unit = {}
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = UnspliceSlate) },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear", tint = UnspliceSlate, modifier = Modifier.size(18.dp))
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }, onDone = { onSubmit() }),
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = UnsplicePrimary,
            unfocusedBorderColor = UnspliceOutline,
            focusedPlaceholderColor = UnspliceSlate,
            unfocusedPlaceholderColor = UnspliceSlate,
            focusedContainerColor = UnspliceSurface,
            unfocusedContainerColor = UnspliceSurface
        ),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label }
    )
}

@Composable
internal fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    EnterOnce(modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = UnspliceSurface,
            border = BorderStroke(1.dp, UnspliceHairline)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(UnsplicePrimary.copy(alpha = 0.28f), UnspliceTangerine.copy(alpha = 0.10f), Color.Transparent)
                            ),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(UnsplicePrimaryContainer, CircleShape)
                            .border(1.dp, UnsplicePrimary.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = UnsplicePrimary, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (actionLabel != null && onAction != null) {
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onAction,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 11.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = UnsplicePrimary, contentColor = UnspliceOnPrimary)
                    ) {
                        Text(actionLabel, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = Color.Transparent,
    icon: ImageVector? = null,
    minHeight: Dp = 0.dp
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null
    ) {
        Row(
            modifier = Modifier.heightIn(min = minHeight).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(13.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
