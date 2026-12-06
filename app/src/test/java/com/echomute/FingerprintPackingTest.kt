package com.echomute
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
class FingerprintPackingTest {
    @Test fun decodesUnsignedHashAndTimestamp() {
        assertEquals(Fingerprint(-1, 4_000_000_000L), unpackFingerprint(-294967296L))
    }

    @Test fun packedFingerprintsRoundTripThroughDisk() {
        val packed = longArrayOf(0x1234567890ABCDEFL, -1L, 0L, 0x0000000AFFFFFFFFL)
        val file = kotlin.io.path.createTempFile("fingerprints", ".bin").toFile()
        try {
            writePackedFingerprints(file, packed)
            assertArrayEquals(packed, readPackedFingerprints(file))
            // A trailing partial record is ignored rather than read as a fingerprint.
            file.appendBytes(byteArrayOf(1, 2, 3))
            assertArrayEquals(packed, readPackedFingerprints(file))
        } finally {
            file.delete()
        }
    }
}
