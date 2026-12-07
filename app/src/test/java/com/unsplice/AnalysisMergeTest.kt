package com.unsplice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalysisMergeTest {
    @Test
    fun laterSegmentOverwritesBoundaryBins() {
        val merged = mergeAnalysisSegments(
            listOf(
                SegmentAnalysis(startBin = 0, envelope = intArrayOf(1, 2, 3), fingerprints = longArrayOf(5, 1)),
                SegmentAnalysis(startBin = 2, envelope = intArrayOf(30, 40), fingerprints = longArrayOf(3))
            ),
            durationMs = 1000,
            envelopeRate = 4
        )
        assertArrayEquals(intArrayOf(1, 2, 30, 40), merged.envelope)
        assertArrayEquals(longArrayOf(1, 3, 5), merged.fingerprints)
    }

    @Test
    fun clampsToDurationAndDropsBinsBeforeZero() {
        val merged = mergeAnalysisSegments(
            listOf(
                SegmentAnalysis(startBin = -2, envelope = intArrayOf(9, 8, 7), fingerprints = LongArray(0)),
                SegmentAnalysis(startBin = 1, envelope = intArrayOf(1, 2, 3, 4), fingerprints = LongArray(0))
            ),
            durationMs = 500,
            envelopeRate = 4
        )
        // Two bins for 500 ms: the first segment contributes 7 at bin 0, the second overwrites bin 1.
        assertArrayEquals(intArrayOf(7, 1), merged.envelope)
    }

    @Test
    fun noEnvelopeWhenRateIsZero() {
        val merged = mergeAnalysisSegments(
            listOf(SegmentAnalysis(0, intArrayOf(1, 2), longArrayOf(7))),
            durationMs = 1000,
            envelopeRate = 0
        )
        assertEquals(0, merged.envelope.size)
        assertArrayEquals(longArrayOf(7), merged.fingerprints)
    }

    @Test
    fun emptySegmentsGiveEmptyFingerprints() {
        val merged = mergeAnalysisSegments(emptyList(), durationMs = 1000, envelopeRate = 10)
        assertEquals(10, merged.envelope.size)
        assertArrayEquals(IntArray(10), merged.envelope)
        assertEquals(0, merged.fingerprints.size)
    }
}
