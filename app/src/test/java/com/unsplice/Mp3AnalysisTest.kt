package com.unsplice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class Mp3AnalysisTest {
    @Test fun poolsFineEnvelopeToTheWantedRate() {
        val fine = IntArray(400) { it }
        val pooled = poolEnvelope(fine, 400, 16)
        assertEquals(16, pooled.size)
        // Each 16 Hz bin spans 25 fine bins and keeps the largest.
        assertArrayEquals(IntArray(16) { it * 25 + 24 }, pooled)
    }

    @Test fun poolingDropsATrailingPartialBin() {
        assertArrayEquals(intArrayOf(7, 9), poolEnvelope(intArrayOf(7, 1, 2, 9, 5), 4, 2))
    }

    @Test fun poolingAtTheSameRateIsANoOp() {
        val fine = intArrayOf(3, 1, 2)
        assertSame(fine, poolEnvelope(fine, 10, 10))
    }

    @Test fun seekIndexFindsTheFrameAtOrBeforeATime() {
        val index = Mp3SeekIndex(longArrayOf(0, 100, 500, 900, 1000, 1700), endTicks = 2000)
        assertEquals(0L to 100L, index.at(0))
        assertEquals(0L to 100L, index.at(499))
        assertEquals(500L to 900L, index.at(500))
        assertEquals(1000L to 1700L, index.at(5000))
        // Before the first indexed frame there is nothing earlier to start from.
        assertEquals(500L to 900L, Mp3SeekIndex(longArrayOf(500, 900), 2000).at(10))
        assertEquals(0L to 0L, Mp3SeekIndex(LongArray(0), 0).at(10))
    }

    @Test fun ticksAndMillisecondsConvertExactly() {
        assertEquals(MP3_TICKS_PER_SECOND, mp3MsToTicks(1000))
        assertEquals(3_600_000L, mp3TicksToMs(mp3MsToTicks(3_600_000L)))
    }

    @Test fun nativeLengthMustRoughlyMatchThePlatformProbe() {
        assertTrue(mp3DurationPlausible(3_600_000, null))
        assertTrue(mp3DurationPlausible(3_600_000, 3_601_500))
        assertTrue(mp3DurationPlausible(3_600_000, 3_650_000))
        assertFalse(mp3DurationPlausible(1_800_000, 3_600_000))
        assertFalse(mp3DurationPlausible(0, 3_600_000))
    }
}
