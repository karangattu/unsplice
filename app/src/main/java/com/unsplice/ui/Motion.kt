package com.unsplice

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Motion tokens shared by every animation in the app. Screens, sheets, buttons and notices all
 * ease the same way, which is what makes the interface feel like one piece.
 */
internal object UnspliceMotion {
    /** Material "emphasized decelerate": starts quickly and settles gently. For things entering. */
    val Settle: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** Material "emphasized accelerate": starts slowly and leaves quickly. For things exiting. */
    val Leave: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val Quick = 150
    const val Standard = 260
    const val Slow = 360

    /** A gentle overshoot for things that should feel physical: notices, pressed buttons, snapping back. */
    fun <T> pop() = spring<T>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)
}

/** Scales the composable down while it is pressed and springs back on release. */
@Composable
internal fun Modifier.pressScale(interactionSource: InteractionSource, pressedScale: Float = 0.88f): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = UnspliceMotion.pop(),
        label = "pressScale"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Swaps between two same-sized icons with a small scale and fade instead of a hard cut. */
@Composable
internal fun <T> AnimatedIcon(target: T, modifier: Modifier = Modifier, icon: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            (scaleIn(UnspliceMotion.pop(), initialScale = 0.55f) + fadeIn(tween(UnspliceMotion.Quick)))
                .togetherWith(scaleOut(tween(UnspliceMotion.Quick / 2), targetScale = 0.55f) + fadeOut(tween(UnspliceMotion.Quick / 2)))
        },
        modifier = modifier,
        label = "icon"
    ) { value ->
        Box(contentAlignment = Alignment.Center) { icon(value) }
    }
}

/** Fades and lifts its content into place the first time it appears. */
@Composable
internal fun EnterOnce(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(UnspliceMotion.Slow)) +
            slideInVertically(tween(UnspliceMotion.Slow, easing = UnspliceMotion.Settle)) { it / 12 },
        modifier = modifier
    ) { content() }
}

internal enum class SwipeDirection { None, Left, Right }

internal fun swipeDirectionAt(
    travelled: Float,
    threshold: Float,
    allowRight: Boolean,
    allowLeft: Boolean
): SwipeDirection = when {
    allowRight && travelled > threshold -> SwipeDirection.Right
    allowLeft && travelled < -threshold -> SwipeDirection.Left
    else -> SwipeDirection.None
}

internal data class SwipeAction(
    val icon: ImageVector,
    val label: String,
    val tint: Color,
    val background: Color,
    val onTrigger: () -> Unit
)

@Composable
internal fun SwipeActionBox(
    key: Any,
    rightAction: SwipeAction? = null,
    leftAction: SwipeAction? = null,
    threshold: Dp = 56.dp,
    shape: Shape = RoundedCornerShape(18.dp),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val swipe = remember(key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentRight by rememberUpdatedState(rightAction)
    val currentLeft by rememberUpdatedState(leftAction)
    // Thresholds are specified in dp so the physical swipe distance is the same on every
    // screen density; drag gestures report raw pixels.
    val density = LocalDensity.current
    val thresholdPx = with(density) { threshold.toPx() }
    val maxDragPx = with(density) { 80.dp.toPx() }
    val minDrag = if (leftAction != null) -maxDragPx else 0f
    val maxDrag = if (rightAction != null) maxDragPx else 0f

    val activeDir = when {
        swipe.value > 4f && rightAction != null -> SwipeDirection.Right
        swipe.value < -4f && leftAction != null -> SwipeDirection.Left
        else -> SwipeDirection.None
    }
    val activeAction = when (activeDir) {
        SwipeDirection.Right -> rightAction
        SwipeDirection.Left -> leftAction
        SwipeDirection.None -> null
    }
    val crossed = swipeDirectionAt(swipe.value, thresholdPx, rightAction != null, leftAction != null) != SwipeDirection.None
    val iconScale by animateFloatAsState(
        targetValue = if (crossed) 1.18f else 0.85f,
        animationSpec = UnspliceMotion.pop(),
        label = "swipeActionScale"
    )
    val backdropAlpha = (abs(swipe.value) / thresholdPx).coerceIn(0f, 1f)

    Box(modifier = modifier) {
        if (activeAction != null && backdropAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(activeAction.background.copy(alpha = 0.35f + 0.55f * backdropAlpha))
                    .padding(horizontal = 20.dp),
                contentAlignment = if (activeDir == SwipeDirection.Right) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.graphicsLayer { alpha = backdropAlpha }
                ) {
                    if (activeDir == SwipeDirection.Left) {
                        Text(
                            activeAction.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = activeAction.tint
                        )
                    }
                    Icon(
                        activeAction.icon,
                        contentDescription = null,
                        tint = activeAction.tint,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                    if (activeDir == SwipeDirection.Right) {
                        Text(
                            activeAction.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = activeAction.tint
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .offset { IntOffset((swipe.value.coerceIn(-maxDragPx, maxDragPx) * 0.45f).roundToInt(), 0) }
                .pointerInput(key, rightAction != null, leftAction != null) {
                    var travelled = 0f
                    var wasCrossed = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            travelled = 0f
                            wasCrossed = false
                        },
                        onDragCancel = { scope.launch { swipe.animateTo(0f, UnspliceMotion.pop()) } },
                        onDragEnd = {
                            when (swipeDirectionAt(travelled, thresholdPx, currentRight != null, currentLeft != null)) {
                                SwipeDirection.Right -> currentRight?.onTrigger?.invoke()
                                SwipeDirection.Left -> currentLeft?.onTrigger?.invoke()
                                SwipeDirection.None -> Unit
                            }
                            scope.launch { swipe.animateTo(0f, UnspliceMotion.pop()) }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            travelled = (travelled + dragAmount).coerceIn(minDrag, maxDrag)
                            val nowCrossed = swipeDirectionAt(travelled, thresholdPx, currentRight != null, currentLeft != null) != SwipeDirection.None
                            if (nowCrossed && !wasCrossed) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            wasCrossed = nowCrossed
                            scope.launch { swipe.snapTo(travelled) }
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@Composable
internal fun RollingCountText(
    count: Int,
    style: TextStyle,
    color: Color,
    fontWeight: FontWeight = FontWeight.Bold,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            val dir = if (targetState >= initialState) 1 else -1
            (slideInVertically(tween(UnspliceMotion.Quick, easing = UnspliceMotion.Settle)) { dir * it } +
                fadeIn(tween(UnspliceMotion.Quick)))
                .togetherWith(
                    slideOutVertically(tween(UnspliceMotion.Quick, easing = UnspliceMotion.Leave)) { -dir * it } +
                        fadeOut(tween(UnspliceMotion.Quick))
                )
        },
        modifier = modifier,
        label = "rollingCount"
    ) { value ->
        Text(
            "$value",
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
            softWrap = false
        )
    }
}
