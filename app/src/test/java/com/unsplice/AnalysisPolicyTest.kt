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
}
