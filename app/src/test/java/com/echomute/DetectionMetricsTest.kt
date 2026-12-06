package com.echomute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionMetricsTest {
    @Test fun perfectOverlapScoresOne() {
        val metrics = adDetectionMetrics(
            detected = listOf(10_000L..30_000L, 60_000L..90_000L),
            expected = listOf(10_000L..30_000L, 60_000L..90_000L)
        )
        assertEquals(1f, metrics.precision, 0.0001f)
        assertEquals(1f, metrics.recall, 0.0001f)
        assertEquals(1f, metrics.f1, 0.0001f)
        assertEquals(2, metrics.matched)
    }

    @Test fun partialOverlapMustClearTheThreshold() {
        val detected = listOf(10_000L..17_000L)
        val expected = listOf(10_000L..30_000L)
        val strict = adDetectionMetrics(detected, expected, minIoU = 0.5f)
        assertEquals(0, strict.matched)
        assertEquals(0f, strict.precision, 0.0001f)
        assertEquals(0f, strict.recall, 0.0001f)
        val lenient = adDetectionMetrics(detected, expected, minIoU = 0.3f)
        assertEquals(1, lenient.matched)
    }

    @Test fun falsePositivesAndMissesAreCounted() {
        val metrics = adDetectionMetrics(
            detected = listOf(0L..10_000L, 50_000L..60_000L, 100_000L..110_000L),
            expected = listOf(0L..10_000L, 100_000L..110_000L, 200_000L..210_000L)
        )
        assertEquals(2, metrics.matched)
        assertEquals(3, metrics.detected)
        assertEquals(3, metrics.expected)
        assertEquals(2f / 3f, metrics.precision, 0.0001f)
        assertEquals(2f / 3f, metrics.recall, 0.0001f)
    }

    @Test fun eachDetectionCanOnlyMatchOnce() {
        val metrics = adDetectionMetrics(
            detected = listOf(0L..10_000L),
            expected = listOf(0L..10_000L, 0L..10_000L)
        )
        assertEquals(1, metrics.matched)
        assertEquals(0.5f, metrics.recall, 0.0001f)
    }

    @Test fun emptyInputsAreHandled() {
        val empty = adDetectionMetrics(emptyList(), emptyList())
        assertEquals(1f, empty.precision, 0.0001f)
        val onlyDetected = adDetectionMetrics(listOf(0L..5_000L), emptyList())
        assertEquals(0f, onlyDetected.precision, 0.0001f)
        val onlyExpected = adDetectionMetrics(emptyList(), listOf(0L..5_000L))
        assertEquals(0f, onlyExpected.recall, 0.0001f)
    }

    @Test fun iouOfDisjointRangesIsZero() {
        assertEquals(0f, rangeIoU(0L..100L, 200L..300L), 0.0001f)
        assertTrue(rangeIoU(0L..100L, 50L..150L) > 0.3f)
        assertEquals(1f, rangeIoU(7L..7L, 7L..7L), 0.0001f)
    }
}
