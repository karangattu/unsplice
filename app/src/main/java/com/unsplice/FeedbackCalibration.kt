package com.unsplice

/**
 * Turns the listener's local feedback into small per-source confidence adjustments.
 *
 * A kept segment (or an undone auto-skip) means the detector was too eager and lowers that
 * source's confidence; a flagged ad means it was too shy and raises it. The adjustment is
 * clamped so a handful of decisions nudges, but never overrides, the detector's own score.
 */
fun feedbackAdjustments(counts: List<SourceActionCount>, podcastId: String? = null): Map<String, Float> {
    fun scores(rows: List<SourceActionCount>): Map<String, Float> {
        val score = HashMap<String, Float>()
        for (row in rows) {
            val weight = when (row.action) {
                "kept" -> -1f
                "undone" -> -1.5f
                "flagged" -> 1f
                else -> 0f
            }
            if (weight != 0f) score[row.source] = (score[row.source] ?: 0f) + weight * row.count
        }
        return score
    }
    val score = scores(counts).toMutableMap()
    if (podcastId != null) {
        // Decisions about this show are more specific than the library-wide tally, so they win.
        for ((source, value) in scores(counts.filter { it.podcastId == podcastId })) score[source] = value
    }
    return score.mapValues { (_, value) -> (value * FEEDBACK_STEP).coerceIn(-MAX_FEEDBACK_DELTA, MAX_FEEDBACK_DELTA) }
}

fun calibratedConfidence(source: String, confidence: Float, adjustments: Map<String, Float>): Float =
    (confidence + (adjustments[source] ?: 0f)).coerceIn(0f, 1f)

/** Confidence points per net feedback event. */
const val FEEDBACK_STEP = 0.03f

/** Most a source's confidence can move from feedback, in either direction. */
const val MAX_FEEDBACK_DELTA = 0.12f

/** Applies the saved feedback tally before persisting newly detected segments. */
internal suspend fun LibraryDao.saveNewSegmentsCalibrated(episodeId: String, candidates: List<AdSegment>) {
    if (candidates.isEmpty()) return
    val adjustments = feedbackAdjustments(feedbackCounts(), episode(episodeId)?.podcastId)
    saveNewSegments(
        episodeId,
        candidates.map { it.copy(confidence = calibratedConfidence(it.source, it.confidence, adjustments)) }
    )
}
