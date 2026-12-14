package com.unsplice

/**
 * Merges time-ranged decode results into one analysis.
 *
 * Each worker decodes past its assigned range so a codec's priming samples and the
 * fingerprint lookahead stay outside the kept part. Workers are placed on the absolute
 * time grid by their kept range, and later workers overwrite the boundary bins of
 * earlier ones so the envelope has one value per time slot.
 */

/** One worker's kept slice: envelope starting at absolute bin [startBin], fingerprints at absolute times. */
internal class SegmentAnalysis(
    val startBin: Int,
    val envelope: IntArray,
    val fingerprints: LongArray
)

/**
 * Cuts one worker's output down to the part it keeps. The analyzer reports absolute
 * fingerprint times and says which absolute bin its envelope starts at, so nothing is
 * shifted here: fingerprints in [keepStartMs, keepEndMs) stay, and so do the envelope bins
 * from the one holding keepStartMs up to the one holding keepEndMs. Both ends round the
 * same way, so neighbouring ranges leave no bin between them unfilled.
 */
internal fun keptSegment(
    fingerprints: LongArray,
    envelope: IntArray,
    envelopeStartBin: Long,
    keepStartMs: Long,
    keepEndMs: Long,
    envelopeRate: Int
): SegmentAnalysis {
    val size = envelope.size.toLong()
    val from = (keepStartMs * envelopeRate / 1000 - envelopeStartBin).coerceIn(0L, size).toInt()
    val to = (keepEndMs * envelopeRate / 1000 - envelopeStartBin).coerceIn(from.toLong(), size).toInt()
    var kept = 0
    val inRange = LongArray(fingerprints.size)
    for (p in fingerprints) {
        val timeMs = p and 0xffffffffL
        if (timeMs >= keepStartMs && timeMs < keepEndMs) inRange[kept++] = p
    }
    return SegmentAnalysis((envelopeStartBin + from).toInt(), envelope.copyOfRange(from, to), inRange.copyOf(kept))
}

internal class MergedAnalysis(val envelope: IntArray, val fingerprints: LongArray)

internal fun mergeAnalysisSegments(
    segments: List<SegmentAnalysis>,
    durationMs: Long,
    envelopeRate: Int
): MergedAnalysis {
    val envelope = if (envelopeRate > 0) {
        IntArray((durationMs * envelopeRate / 1000).toInt().coerceAtLeast(0))
    } else IntArray(0)
    for (segment in segments.sortedBy { it.startBin }) {
        val drop = if (segment.startBin < 0) -segment.startBin else 0
        val from = (segment.startBin + drop).coerceAtLeast(0)
        if (from >= envelope.size || drop >= segment.envelope.size) continue
        val count = minOf(segment.envelope.size - drop, envelope.size - from)
        if (count > 0) segment.envelope.copyInto(envelope, from, drop, drop + count)
    }

    var total = 0
    for (segment in segments) total += segment.fingerprints.size
    val fingerprints = LongArray(total)
    var at = 0
    for (segment in segments) {
        segment.fingerprints.copyInto(fingerprints, at)
        at += segment.fingerprints.size
    }
    fingerprints.sort()
    return MergedAnalysis(envelope, fingerprints)
}
