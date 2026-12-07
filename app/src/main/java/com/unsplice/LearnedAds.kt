package com.unsplice

/** Fingerprints inside [startMs, endMs], rebased so the segment starts at 0, for cross-episode matching. */
fun fingerprintsForSegment(packed: LongArray, startMs: Long, endMs: Long): LongArray {
    if (endMs <= startMs || packed.isEmpty()) return LongArray(0)
    val out = ArrayList<Long>()
    for (p in packed) {
        val time = p and 0xffffffffL
        if (time >= startMs && time < endMs) {
            out.add(((p ushr 32) shl 32) or (time - startMs))
        }
    }
    return out.toLongArray()
}

/** Packs fingerprints as big-endian 8-byte records for storage in the learned_ads table. */
fun packLearnedFingerprints(packed: LongArray): ByteArray {
    val bytes = ByteArray(packed.size * 8)
    for (i in packed.indices) {
        val value = packed[i]
        for (b in 0 until 8) {
            bytes[i * 8 + b] = (value ushr (56 - b * 8)).toByte()
        }
    }
    return bytes
}

fun unpackLearnedFingerprints(bytes: ByteArray): LongArray {
    val count = bytes.size / 8
    val result = LongArray(count)
    for (i in 0 until count) {
        var value = 0L
        for (b in 0 until 8) {
            value = (value shl 8) or (bytes[i * 8 + b].toLong() and 0xFF)
        }
        result[i] = value
    }
    return result
}
