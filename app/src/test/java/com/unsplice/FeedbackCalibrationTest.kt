package com.unsplice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackCalibrationTest {
    private fun counts(vararg rows: Triple<String, String, Int>) =
        rows.map { SourceActionCount(it.first, it.second, it.third) }

    private fun showRow(source: String, action: String, count: Int, podcastId: String) =
        SourceActionCount(source, action, count, podcastId)

    @Test fun noFeedbackLeavesConfidenceUntouched() {
        assertEquals(emptyMap<String, Float>(), feedbackAdjustments(emptyList()))
        assertEquals(0.6f, calibratedConfidence("repeat", 0.6f, emptyMap()), 0.0001f)
    }

    @Test fun keptAndUndoneLowerConfidenceAndFlaggedRaisesIt() {
        val adjustments = feedbackAdjustments(
            counts(
                Triple("repeat", "kept", 2),
                Triple("transcript", "flagged", 1)
            )
        )
        assertEquals(-2 * FEEDBACK_STEP, adjustments.getValue("repeat"), 0.0001f)
        assertEquals(FEEDBACK_STEP, adjustments.getValue("transcript"), 0.0001f)
        assertEquals(0.6f - 2 * FEEDBACK_STEP, calibratedConfidence("repeat", 0.6f, adjustments), 0.0001f)
        assertEquals(0.45f + FEEDBACK_STEP, calibratedConfidence("transcript", 0.45f, adjustments), 0.0001f)
        assertEquals(0.9f, calibratedConfidence("chapter", 0.9f, adjustments), 0.0001f)
    }

    @Test fun showFeedbackOverridesTheGlobalTally() {
        val rows = counts(Triple("repeat", "kept", 2)) + showRow("repeat", "flagged", 2, "show-a")
        // Library-wide the two decisions cancel out; for the show they clearly point to ads.
        assertEquals(0f, feedbackAdjustments(rows).getValue("repeat"), 0.0001f)
        assertEquals(2 * FEEDBACK_STEP, feedbackAdjustments(rows, "show-a").getValue("repeat"), 0.0001f)
    }

    @Test fun showWithoutItsOwnFeedbackFallsBackToTheGlobalTally() {
        val rows = counts(Triple("transcript", "flagged", 1)) + showRow("repeat", "kept", 2, "show-a")
        assertEquals(FEEDBACK_STEP, feedbackAdjustments(rows, "show-b").getValue("transcript"), 0.0001f)
        assertEquals(-2 * FEEDBACK_STEP, feedbackAdjustments(rows, "show-b").getValue("repeat"), 0.0001f)
    }

    @Test fun undoWeighsMoreThanKeepAndAdjustmentsAreClamped() {
        val undone = feedbackAdjustments(counts(Triple("acoustic", "undone", 1))).getValue("acoustic")
        val kept = feedbackAdjustments(counts(Triple("acoustic", "kept", 1))).getValue("acoustic")
        assertTrue(undone < kept)
        val huge = feedbackAdjustments(counts(Triple("repeat", "kept", 100))).getValue("repeat")
        assertEquals(-MAX_FEEDBACK_DELTA, huge, 0.0001f)
        assertEquals(0f, calibratedConfidence("repeat", 0.05f, mapOf("repeat" to -MAX_FEEDBACK_DELTA)), 0.0001f)
        assertEquals(1f, calibratedConfidence("repeat", 0.95f, mapOf("repeat" to MAX_FEEDBACK_DELTA)), 0.0001f)
    }
}
