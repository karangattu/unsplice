package com.unsplice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiHelpersTest {
    @Test fun artworkPaletteIsStableAndInRange() {
        val titles = listOf("Example Show", "Another Show", "", "深夜ラジオ", "A very long podcast title with spaces")
        for (title in titles) {
            val index = artworkPaletteIndex(title)
            assertTrue("$title produced an out-of-range index", index in ArtworkPalette.indices)
            assertEquals("The same title must keep its colour", index, artworkPaletteIndex(title))
        }
        assertTrue("Different titles should not all share one colour", titles.map(::artworkPaletteIndex).toSet().size > 1)
    }

    @Test fun cyclesSpeedPresets() {
        assertEquals(1.25f, nextSpeedPreset(1f), 0.001f)
        assertEquals(1.5f, nextSpeedPreset(1.25f), 0.001f)
        assertEquals(2f, nextSpeedPreset(1.5f), 0.001f)
        assertEquals(1f, nextSpeedPreset(2f), 0.001f)
        assertEquals(1f, nextSpeedPreset(1.3f), 0.001f)
    }

    @Test fun cyclesIntOptionsAndCustomSpeed() {
        val options = listOf(0, 15, 30, 45, 60)
        assertEquals(15, nextCycleInt(0, options))
        assertEquals(60, nextCycleInt(45, options))
        assertEquals(0, nextCycleInt(60, options))
        assertEquals(0, nextCycleInt(99, options))

        assertEquals(1.2f, nextCustomSpeed(null)!!, 0.001f)
        assertEquals(1.5f, nextCustomSpeed(1.2f)!!, 0.001f)
        assertEquals(2.0f, nextCustomSpeed(1.5f)!!, 0.001f)
        assertNull(nextCustomSpeed(2.0f))
    }

    @Test fun cyclesSleepTimerStates() {
        val now = 1_000_000L
        val step1 = nextSleepTimerUpdate(now, 0L, false)
        assertEquals("15m", step1.label)
        assertEquals(false, step1.endOfEpisode)
        assertEquals(now + 15 * 60_000L, step1.untilEpochMs)

        val step2 = nextSleepTimerUpdate(now, now + 10 * 60_000L, false)
        assertEquals("30m", step2.label)
        assertEquals(now + 30 * 60_000L, step2.untilEpochMs)

        val step3 = nextSleepTimerUpdate(now, now + 25 * 60_000L, false)
        assertEquals("60m", step3.label)
        assertEquals(now + 60 * 60_000L, step3.untilEpochMs)

        val step4 = nextSleepTimerUpdate(now, now + 45 * 60_000L, false)
        assertEquals("End of ep", step4.label)
        assertEquals(true, step4.endOfEpisode)
        assertEquals(0L, step4.untilEpochMs)

        val step5 = nextSleepTimerUpdate(now, 0L, true)
        assertEquals("Off", step5.label)
        assertEquals(false, step5.endOfEpisode)
        assertEquals(0L, step5.untilEpochMs)
    }

    @Test fun formatsLibraryShowAndQueueSummaries() {
        assertEquals("1 show", formatLibrarySummary(1, 0))
        assertEquals("3 shows \u2022 7 unplayed", formatLibrarySummary(3, 7))

        assertEquals("1 episode \u2022 All played", formatShowEpisodeCount(1, 0))
        assertEquals("12 episodes \u2022 4 unplayed", formatShowEpisodeCount(12, 4))

        assertEquals("Your listening queue", formatQueueSummary(0))
        assertEquals("1 episode in queue", formatQueueSummary(1))
        assertEquals("5 episodes in queue", formatQueueSummary(5))
    }

    @Test fun formatsAdSegmentLabelsAndRemainingTime() {
        assertEquals("Ad break", formatAdSegmentLabel("marker"))
        assertEquals("Chapter", formatAdSegmentLabel("chapter"))
        assertEquals("Sponsor read", formatAdSegmentLabel("transcript"))
        assertEquals("Repeat", formatAdSegmentLabel("repeat"))
        assertEquals("Repeat", formatAdSegmentLabel("unknown"))

        val seg = AdSegment(id = 1, episodeId = "e1", startMs = 10_000L, endMs = 45_000L, source = "marker", confidence = 0.9f)
        assertEquals("Ad break \u2022 25s left", formatAdRemainingLabel(seg, 20_000L))
        assertEquals("Ad break detected", formatAdRemainingLabel(seg, 45_000L))
        assertEquals("Ad break detected", formatAdRemainingLabel(seg, 50_000L))
    }

    @Test fun selectingUpcomingEpisodeSwapsItToFrontAndKeepsCurrentNext() {
        val queue = mutableListOf("a", "b", "c")
        val move = queueSelectionMove(currentIndex = 0, targetIndex = 1)
        assertEquals(1 to 0, move)
        queue.add(move!!.second, queue.removeAt(move.first))
        assertEquals(listOf("b", "a", "c"), queue)

        val later = mutableListOf("old", "a", "b", "c")
        val jump = queueSelectionMove(currentIndex = 1, targetIndex = 3)!!
        later.add(jump.second, later.removeAt(jump.first))
        assertEquals(listOf("old", "c", "a", "b"), later)

        assertNull(queueSelectionMove(currentIndex = 1, targetIndex = 1))
        assertNull(queueSelectionMove(currentIndex = 2, targetIndex = 0))
        assertNull(queueSelectionMove(currentIndex = -1, targetIndex = 0))
    }

    @Test fun newEpisodeGoesOnTopAndPushesExistingIntoQueue() {
        val queue = mutableListOf("a", "b", "c")
        val insertAt = newEpisodeInsertIndex(currentIndex = 0, mediaItemCount = queue.size)
        assertEquals(0, insertAt)
        queue.add(insertAt, "d")
        assertEquals(listOf("d", "a", "b", "c"), queue)
        assertEquals("a", queue[insertAt + 1])

        // With a current item in the middle, the new episode still lands right on top of it.
        assertEquals(2, newEpisodeInsertIndex(currentIndex = 2, mediaItemCount = 4))

        // Nothing playing yet (or an empty queue): append at the start.
        assertEquals(0, newEpisodeInsertIndex(currentIndex = -1, mediaItemCount = 0))
        assertEquals(3, newEpisodeInsertIndex(currentIndex = -1, mediaItemCount = 3))
    }

    @Test fun playNextInsertsRightAfterCurrentTrack() {
        val queue = mutableListOf("a", "b", "c")
        val insertAt = playNextInsertIndex(currentIndex = 0, mediaItemCount = queue.size)
        assertEquals(1, insertAt)
        queue.add(insertAt, "d")
        assertEquals(listOf("a", "d", "b", "c"), queue)

        // Last track in the queue means "play next" appends to the end.
        assertEquals(3, playNextInsertIndex(currentIndex = 2, mediaItemCount = 3))
        assertEquals(0, playNextInsertIndex(currentIndex = -1, mediaItemCount = 0))
    }

    @Test fun sleepLabelFormatsCountdownAndEndOfEpisode() {
        assertEquals("End of ep", formatSleepLabel(0L, true, nowMs = 1_000L))
        assertEquals("Off", formatSleepLabel(0L, false, nowMs = 1_000L))
        assertEquals("1m", formatSleepLabel(30_000L, false, nowMs = 0L))
        assertEquals("30m", formatSleepLabel(30 * 60_000L, false, nowMs = 0L))
    }

    @Test fun autoDownloadLimitCyclesThroughPresets() {
        assertEquals(listOf(1, 2, 5, 10, 0), (0..4).fold(emptyList<Int>()) { acc, _ ->
            acc + if (acc.isEmpty()) nextAutoDownloadLimit(0) else nextAutoDownloadLimit(acc.last())
        })
    }

    @Test fun artworkAuraExtractionIgnoresGrayscaleAndHarmonizesVibrantPixels() {
        assertNull(extractArtworkAuraArgb(intArrayOf()))
        assertNull(extractArtworkAuraArgb(intArrayOf(0x00FF0000, 0x7F00FF00)))
        assertNull(extractArtworkAuraArgb(intArrayOf(0xFFFFFFFF.toInt(), 0xFF808080.toInt(), 0xFF000000.toInt())))

        val vibrantRed = extractArtworkAuraArgb(intArrayOf(0xFFFF2222.toInt(), 0xFFCCCCCC.toInt()))!!
        val alpha = (vibrantRed ushr 24) and 0xFF
        val r = (vibrantRed ushr 16) and 0xFF
        val g = (vibrantRed ushr 8) and 0xFF
        val b = vibrantRed and 0xFF
        assertEquals(255, alpha)
        assertTrue("Expected red-dominant aura, got $r,$g,$b", r > g && r > b)
        assertTrue("Expected darkened aura suitable for ivory text, got max=${maxOf(r, g, b)}", maxOf(r, g, b) < 150)
    }

    @Test fun fallbackArtworkAuraIsDeterministicAndDarkSafe() {
        val first = fallbackArtworkAuraArgb("Example Show")
        assertEquals(first, fallbackArtworkAuraArgb("Example Show"))
        val maxChannel = maxOf((first ushr 16) and 0xFF, (first ushr 8) and 0xFF, first and 0xFF)
        assertEquals(255, (first ushr 24) and 0xFF)
        assertTrue(maxChannel in 20..150)
        assertNotEquals(0, first)
    }

    @Test fun skipCanOnlyBeUndoneForAShortWhile() {
        assertEquals(UNDO_SKIP_WINDOW_MS, undoSkipRemainingMs(skippedAtMs = 1_000L, nowMs = 1_000L))
        assertEquals(1L, undoSkipRemainingMs(1_000L, 1_000L + UNDO_SKIP_WINDOW_MS - 1))
        assertEquals(0L, undoSkipRemainingMs(1_000L, 1_000L + UNDO_SKIP_WINDOW_MS))
        assertEquals(0L, undoSkipRemainingMs(skippedAtMs = 0L, nowMs = 1_800_000_000_000L))
        assertEquals("A clock set back must not extend the offer", 0L, undoSkipRemainingMs(5_000L, 1_000L))
    }
}
