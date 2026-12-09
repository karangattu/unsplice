package com.unsplice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal enum class NoticeKind(val accent: Color, val icon: ImageVector) {
    Success(UnsplicePrimary, Icons.Filled.CheckCircle),
    Info(UnspliceIvory, Icons.Filled.Info),
    Error(UnspliceError, Icons.Filled.Error)
}

/** A short message for something the user just did, or something that finished while they were elsewhere. */
internal class AppNotice(
    val text: String,
    val kind: NoticeKind = NoticeKind.Info,
    /** Shown as a button. Notices with an action stay on screen longer. */
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val durationMs: Long = when {
        kind == NoticeKind.Error -> 5_000L
        actionLabel != null -> 5_000L
        else -> 2_400L
    }
)

/** The notice on screen right now. [dismissing] is true while its exit animation plays. */
internal class ShownNotice(val notice: AppNotice, val dismissing: Boolean)

/**
 * Queues notices from anywhere in the app and shows them one at a time, in order. Screens call [show];
 * the app root runs [run] and hosts [NoticeHost] wherever the notice should appear.
 */
internal object Notices {
    /** Time the exit animation needs before the next notice may appear. */
    private const val EXIT_MS = 200L

    private val queue = Channel<AppNotice>(Channel.UNLIMITED)
    private val shownState = MutableStateFlow<ShownNotice?>(null)
    private val dismissals = MutableStateFlow(0L)

    val shown: StateFlow<ShownNotice?> = shownState

    fun show(text: String, kind: NoticeKind = NoticeKind.Info) = show(AppNotice(text, kind))

    fun show(notice: AppNotice) {
        queue.trySend(notice)
    }

    /** Dismisses the visible notice. Safe to call when nothing is shown. */
    fun dismiss() {
        if (shownState.value?.dismissing == false) dismissals.value = dismissals.value + 1
    }

    fun clear() {
        while (queue.tryReceive().isSuccess) {}
        shownState.value = null
    }

    /** Displays queued notices until the caller is cancelled. Run it once, from the app root. */
    suspend fun run() {
        try {
            shownState.value = null
            for (notice in queue) {
                shownState.value = ShownNotice(notice, dismissing = false)
                val expected = dismissals.value
                withTimeoutOrNull(notice.durationMs) { dismissals.first { it != expected } }
                shownState.value = ShownNotice(notice, dismissing = true)
                delay(EXIT_MS)
                shownState.value = null
            }
        } finally {
            while (queue.tryReceive().isSuccess) {}
            shownState.value = null
        }
    }
}

/**
 * Shows the current notice, sliding in from below. It leaves by itself, or at once when tapped
 * or swiped down. More than one host may show the same notice, for example under a full-screen
 * player; the one drawn last is the one the user sees.
 */
@Composable
internal fun NoticeHost(modifier: Modifier = Modifier) {
    val shown by Notices.shown.collectAsState()
    val current = shown ?: return
    val transition = remember(current.notice) { MutableTransitionState(false).apply { targetState = true } }
    LaunchedEffect(current.dismissing) { transition.targetState = !current.dismissing }
    AnimatedVisibility(
        visibleState = transition,
        enter = slideInVertically(UnspliceMotion.pop()) { it / 2 } + fadeIn(tween(UnspliceMotion.Quick)),
        exit = slideOutVertically(tween(UnspliceMotion.Quick)) { it / 2 } + fadeOut(tween(UnspliceMotion.Quick)),
        modifier = modifier
    ) {
        NoticeCard(current.notice)
    }
}

@Composable
private fun NoticeCard(notice: AppNotice) {
    val accent = notice.kind.accent
    val swipeY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dismissThreshold = with(LocalDensity.current) { 44.dp.toPx() }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = UnspliceSurfaceBright,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer { translationY = swipeY.value }
            .clickable(onClickLabel = "Dismiss") { Notices.dismiss() }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (swipeY.value > dismissThreshold) Notices.dismiss()
                        else scope.launch { swipeY.animateTo(0f, UnspliceMotion.pop()) }
                    },
                    onDragCancel = { scope.launch { swipeY.animateTo(0f, UnspliceMotion.pop()) } }
                ) { _, dragAmount ->
                    scope.launch { swipeY.snapTo((swipeY.value + dragAmount).coerceAtLeast(0f)) }
                }
            }
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = if (notice.actionLabel != null) 6.dp else 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(notice.kind.icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                notice.text,
                style = MaterialTheme.typography.bodyMedium,
                color = UnspliceIvory,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (notice.actionLabel != null) {
                Spacer(Modifier.width(4.dp))
                TextButton(
                    onClick = {
                        Notices.dismiss()
                        notice.onAction?.invoke()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Text(notice.actionLabel, color = UnsplicePrimary, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}
