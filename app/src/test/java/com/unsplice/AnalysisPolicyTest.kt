package com.unsplice

import org.junit.Assert.*
import org.junit.Test

class AnalysisPolicyTest {
    @Test fun runsTwoAnalysesOnlyWhileCharging() {
        assertEquals(2, analysisPermits(charging = true))
        assertEquals(1, analysisPermits(charging = false))
    }

    @Test fun defersOnlyWhenPlayingOnBattery() {
        assertTrue(shouldDeferAnalysis(charging = false, audioPlaying = true))
        assertFalse(shouldDeferAnalysis(charging = true, audioPlaying = true))
        assertFalse(shouldDeferAnalysis(charging = false, audioPlaying = false))
    }

    @Test fun countsOnlyTheFastCoresOfAMixedPhone() {
        // One prime, three performance and four efficiency cores.
        val mixed = listOf(3_000_000L) + List(3) { 2_400_000L } + List(4) { 1_800_000L }
        assertEquals(4, performanceCoreCount(mixed))
        assertEquals(8, performanceCoreCount(List(8) { 2_000_000L }))
        assertEquals(0, performanceCoreCount(emptyList()))
    }

    @Test fun sizesDecodeWorkersToPerformanceCoresWhileCharging() {
        assertEquals(4, analysisDecodeWorkers(charging = true, cores = 8, performanceCores = 4))
        assertEquals(6, analysisDecodeWorkers(charging = true, cores = 8, performanceCores = 8))
        assertEquals(2, analysisDecodeWorkers(charging = true, cores = 8, performanceCores = 1))
        assertEquals(4, analysisDecodeWorkers(charging = true, cores = 8, performanceCores = 0))
        assertEquals(2, analysisDecodeWorkers(charging = false, cores = 8, performanceCores = 6))
        assertEquals(1, analysisDecodeWorkers(charging = true, cores = 1, performanceCores = 0))
    }
}
