package com.unsplice

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The in-process MP3 path, on a 40 s synthetic file of hopping tones. */
@RunWith(AndroidJUnit4::class)
class Mp3AnalysisTest {
    private val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    private val source = File(dir, "mp3-analysis-test.mp3")
    private val growing = File(dir, "mp3-analysis-test.part")

    @Before fun copyAsset() {
        InstrumentationRegistry.getInstrumentation().context.assets.open("hops.mp3").use { input ->
            source.outputStream().use { input.copyTo(it) }
        }
    }

    @After fun cleanUp() {
        source.delete()
        growing.delete()
    }

    private fun whole(rate: Int, workers: Int) =
        requireNotNull(runBlocking { analyzeMp3File(source, rate, true, workers) })

    private fun assertSameAnalysis(expected: DecodedAudioAnalysis, actual: DecodedAudioAnalysis) {
        assertArrayEquals(expected.fingerprints.sortedArray(), actual.fingerprints.sortedArray())
        // A merged envelope is cut to whole bins of the duration; a single pass can end one bin later.
        val bins = minOf(expected.envelope.size, actual.envelope.size)
        assertTrue(kotlin.math.abs(expected.envelope.size - actual.envelope.size) <= 1)
        assertArrayEquals(expected.envelope.copyOf(bins), actual.envelope.copyOf(bins))
    }

    @Test fun analysesAnMp3WithoutMediaCodec() {
        val analysis = whole(16, 1)
        assertTrue(analysis.durationMs in 39_900L..41_000L)
        assertTrue(analysis.fingerprints.size > 100)
        assertTrue(analysis.envelope.size in 638..656)
        assertTrue(analysis.envelope.any { it > 1000 })
    }

    @Test fun parallelRangesMatchASinglePassExactly() {
        assertSameAnalysis(whole(16, 1), whole(16, 2))
    }

    @Test fun decodeEntryPointUsesTheNativePathForMp3() {
        val analysis = runBlocking { decodeAudioForAnalysis(source, 8000, 16, true, workers = 1) }
        assertSameAnalysis(whole(16, 1), analysis)
    }

    @Test fun refusesAFileThatIsNotMp3() {
        source.writeBytes(ByteArray(400_000) { 0x41 })
        assertNull(runBlocking { analyzeMp3File(source, 16, true, 1) })
        assertNull(scanMp3(source))
    }

    @Test fun followsAFileWhileItIsWritten() {
        val bytes = source.readBytes()
        val growth = GrowingFile()
        val writer = thread {
            growing.outputStream().use { out ->
                var at = 0
                while (at < bytes.size) {
                    val n = minOf(7_000, bytes.size - at)
                    out.write(bytes, at, n)
                    at += n
                    growth.written = at.toLong()
                    Thread.sleep(2)
                }
            }
            growth.finished = true
        }
        val follow = followMp3(growing, growth, FOLLOW_ENVELOPE_RATE, handOver = false, shouldStop = { false })
        writer.join()
        assertTrue(follow is Mp3Follow.Complete)
        val analysis = runBlocking { analysisFromFollow(follow, source, 16, 2, probedDurationMs = 40_000) }
        assertSameAnalysis(whole(16, 1), requireNotNull(analysis))
    }

    @Test fun finishesInParallelWhenTheDownloadOutrunsTheDecoder() {
        // The download is already complete, so the follower decodes one read and hands over.
        val limited = GrowingFile().apply { written = 160_000 }
        val reader = thread { Thread.sleep(300); limited.written = source.length(); limited.finished = true }
        val follow = followMp3(source, limited, FOLLOW_ENVELOPE_RATE, handOver = true, handOverBytes = 1_000, minHeadMs = 5_000, shouldStop = { false })
        reader.join()
        assertTrue("Expected a hand-over, got $follow", follow is Mp3Follow.Partial)
        val partial = follow as Mp3Follow.Partial
        assertTrue(partial.keptUntilMs in 5_000L..30_000L)
        val analysis = runBlocking { analysisFromFollow(partial, source, 16, 2, probedDurationMs = null) }
        assertSameAnalysis(whole(16, 1), requireNotNull(analysis))
    }

    @Test fun rejectsAnAnalysisWhoseLengthDisagreesWithTheProbe() {
        val follow = Mp3Follow.Complete(whole(FOLLOW_ENVELOPE_RATE, 1))
        assertNull(runBlocking { analysisFromFollow(follow, source, 16, 1, probedDurationMs = 120_000) })
        assertEquals(null, runBlocking { analysisFromFollow(Mp3Follow.Unusable, source, 16, 1, null) })
    }
}
