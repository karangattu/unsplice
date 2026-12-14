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

    @Test
    fun keptSegmentCutsAbsoluteOutputToItsRange() {
        // A worker that started at bin 40 (10 s at 4 Hz) and keeps 15 s to 20 s.
        val envelope = IntArray(60) { it }
        val fingerprints = longArrayOf(
            packFingerprint(1, 14_999), packFingerprint(2, 15_000), packFingerprint(3, 19_999), packFingerprint(4, 20_000)
        )
        val kept = keptSegment(fingerprints, envelope, envelopeStartBin = 40, keepStartMs = 15_000, keepEndMs = 20_000, envelopeRate = 4)
        assertEquals(60, kept.startBin)
        assertArrayEquals(IntArray(20) { it + 20 }, kept.envelope)
        assertArrayEquals(longArrayOf(packFingerprint(2, 15_000), packFingerprint(3, 19_999)), kept.fingerprints)
    }

    @Test
    fun keptSegmentStaysInsideWhatWasDecoded() {
        val kept = keptSegment(LongArray(0), IntArray(8) { it }, envelopeStartBin = 4, keepStartMs = 0, keepEndMs = 60_000, envelopeRate = 4)
        assertEquals(4, kept.startBin)
        assertArrayEquals(IntArray(8) { it }, kept.envelope)
    }
}
