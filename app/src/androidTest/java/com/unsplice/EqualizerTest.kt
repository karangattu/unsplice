package com.unsplice

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EqualizerTest {
    @get:Rule val compose = createComposeRule()

    @Test fun barsBounceWhilePlayingAndCollapseWhenPaused() {
        compose.mainClock.autoAdvance = false
        var playing by mutableStateOf(true)
        compose.setContent { PlayingEqualizer(playing = playing) }

        fun barHeights() = List(3) { index ->
            compose.onNodeWithTag("equalizer-bar-$index").fetchSemanticsNode().size.height
        }

        compose.mainClock.advanceTimeBy(160)
        val firstHeights = barHeights()
        assertTrue(firstHeights.all { it > 0 })
        compose.mainClock.advanceTimeBy(160)
        assertNotEquals(firstHeights, barHeights())

        compose.runOnIdle { playing = false }
        compose.mainClock.advanceTimeBy(250)
        assertTrue(barHeights().all { it == 0 })
    }
}
