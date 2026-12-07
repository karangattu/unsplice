package com.unsplice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class LearnedAdsTest {
    @Test fun extractionKeepsOnlyTheSegmentAndRebasesTime() {
        val packed = longArrayOf(
            packFingerprint(1, 10_000),
            packFingerprint(2, 15_000),
            packFingerprint(3, 20_000),
            packFingerprint(4, 25_000)
        )
        val learned = fingerprintsForSegment(packed, 15_000, 25_000)
        assertEquals(2, learned.size)
        assertEquals(2, packedHash(learned[0]))
        assertEquals(0L, packedTimeMs(learned[0]))
        assertEquals(3, packedHash(learned[1]))
        assertEquals(5_000L, packedTimeMs(learned[1]))
    }

    @Test fun storageRoundTrips() {
        val packed = longArrayOf(packFingerprint(7, 1_000), packFingerprint(9, 2_000))
        assertArrayEquals(packed, unpackLearnedFingerprints(packLearnedFingerprints(packed)))
    }

    @Test fun learnedAudioIsFoundAtANewOffset() {
        val ad = (0..20).map { packFingerprint(it + 500, 100_000L + it * 1_000) }.toLongArray()
        val learned = fingerprintsForSegment(ad, 100_000, 121_000)
        val newEpisode = (0..20).map { packFingerprint(it + 500, 400_000L + it * 1_000) }.toLongArray()
        val (found, _) = MatchFinder.crossEpisodeBidirectional(PackedHashIndex(newEpisode), learned)
        assertEquals(listOf(Segment(400_000, 421_000)), found)
    }
}
