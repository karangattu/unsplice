package com.echomute

/** Precision/recall of detected ad ranges against labeled ones, for offline detector benchmarks. */
data class AdDetectionMetrics(
    val precision: Float,
    val recall: Float,
    val f1: Float,
    val matched: Int,
    val detected: Int,
    val expected: Int
)

/** Intersection over union of two millisecond ranges, 0 when they do not overlap. */
fun rangeIoU(a: LongRange, b: LongRange): Float {
    val intersection = (minOf(a.last, b.last) - maxOf(a.first, b.first) + 1).coerceAtLeast(0L)
    if (intersection <= 0L) return 0f
    val union = (a.last - a.first + 1) + (b.last - b.first + 1) - intersection
    return if (union <= 0L) 0f else intersection.toFloat() / union
}

/**
 * Greedily pairs each expected range with the best unclaimed detected range (by IoU >= [minIoU]).
 * Empty-vs-empty scores 1; detected-but-not-expected scores 0 precision, and the reverse 0 recall.
 */
fun adDetectionMetrics(
    detected: List<LongRange>,
    expected: List<LongRange>,
    minIoU: Float = 0.5f
): AdDetectionMetrics {
    val claimed = BooleanArray(detected.size)
    var matched = 0
    for (truth in expected) {
        var bestIndex = -1
        var bestScore = minIoU
        detected.forEachIndexed { index, candidate ->
            if (claimed[index]) return@forEachIndexed
            val score = rangeIoU(candidate, truth)
            if (score >= bestScore) {
                bestScore = score
                bestIndex = index
            }
        }
        if (bestIndex >= 0) {
            claimed[bestIndex] = true
            matched++
        }
    }
    val precision = when {
        detected.isEmpty() -> if (expected.isEmpty()) 1f else 0f
        else -> matched.toFloat() / detected.size
    }
    val recall = when {
        expected.isEmpty() -> if (detected.isEmpty()) 1f else 1f
        else -> matched.toFloat() / expected.size
    }
    val f1 = if (precision + recall == 0f) 0f else 2 * precision * recall / (precision + recall)
    return AdDetectionMetrics(precision, recall, f1, matched, detected.size, expected.size)
}
