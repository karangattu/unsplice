package com.echomute

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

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
