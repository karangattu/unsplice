package com.unsplice

import android.media.MediaCodec
import android.media.MediaExtractor
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedOutputStream
import java.io.File

/**
 * Times each ad-detection stage on a long episode. Push a file to the app's external files dir as
 * bench.mp3 first (see docs/benchmarking.md), then run:
 * ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.unsplice.PipelineBenchmarkTest
 * Results are logged as UnspliceBench and written to files/benchmark.txt.
 */
@RunWith(AndroidJUnit4::class)
class PipelineBenchmarkTest {
    private val tag = "UnspliceBench"
    private val sink = StringBuilder()

    private fun record(label: String, ms: Long) {
        Log.i(tag, "$label: $ms ms")
        sink.appendLine("$label: $ms ms")
    }

    private inline fun timed(label: String, block: () -> Unit): Long {
        val t0 = System.nanoTime()
        block()
        val ms = (System.nanoTime() - t0) / 1_000_000
        record(label, ms)
        return ms
    }

    /** MediaCodec decode with no resampling, no JNI and no disk write: the codec's own cost. */
    private fun rawDecode(source: File, codecName: String? = null, priorityHints: Boolean = false, limitMs: Long? = null, startMs: Long = 0): Long {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var total = 0L
        try {
            extractor.setDataSource(source.absolutePath)
            val index = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString("mime")?.startsWith("audio/") == true
            }
            extractor.selectTrack(index)
            if (startMs > 0) extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val format = extractor.getTrackFormat(index)
            if (priorityHints) {
                format.setInteger(android.media.MediaFormat.KEY_PRIORITY, 0)
                format.setInteger(android.media.MediaFormat.KEY_OPERATING_RATE, Short.MAX_VALUE.toInt())
            }
            val decoder = if (codecName != null) MediaCodec.createByCodecName(codecName)
            else MediaCodec.createDecoderByType(requireNotNull(format.getString("mime")))
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            var inputDone = false
            var outputDone = false
            val info = MediaCodec.BufferInfo()
            while (!outputDone) {
                var queued = false
                while (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(0)
                    if (inIndex < 0) break
                    val input = requireNotNull(decoder.getInputBuffer(inIndex))
                    val size = extractor.readSampleData(input, 0)
                    if (size < 0 || (limitMs != null && extractor.sampleTime > (startMs + limitMs) * 1000)) {
                        decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        queued = true
                        decoder.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
                var timeout = if (queued) 0L else 1000L
                while (!outputDone) {
                    val outIndex = decoder.dequeueOutputBuffer(info, timeout)
                    if (outIndex >= 0) {
                        total += info.size
                        outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        decoder.releaseOutputBuffer(outIndex, false)
                        timeout = 0L
                    } else break
                }
            }
        } finally {
            codec?.release()
            extractor.release()
        }
        return total
    }

    /** Splits the file across [workers] decoders running on separate threads. */
    private fun parallelRawDecode(source: File, workers: Int, durationMs: Long) {
        val failures = java.util.Collections.synchronizedList(ArrayList<Throwable>())
        val threads = (0 until workers).map { i ->
            val start = durationMs * i / workers
            val end = durationMs * (i + 1) / workers
            Thread {
                try { rawDecode(source, startMs = start, limitMs = end - start) }
                catch (t: Throwable) { failures.add(t) }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        if (failures.isNotEmpty()) throw AssertionError(failures.first())
    }

    /**
     * MediaCodec and the in-process MP3 decoder, each on one worker and on four, on the same
     * file. Every run is compared with the first: identical fingerprints (hash and time),
     * identical hashes at any time, and envelope bins within one level.
     */
    @Test
    fun benchmarkParallelAccuracy() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val source = File(dir, "bench.mp3")
        assumeTrue("Push a long episode to ${source.absolutePath} first", source.isFile)

        fun run(label: String, native: Boolean, workers: Int): DecodedAudioAnalysis {
            lateinit var result: DecodedAudioAnalysis
            timed(label) {
                result = runBlocking { decodeAudioForAnalysis(source, 8000, 16, true, workers = workers, nativeMp3 = native) }
            }
            return result
        }
        fun compare(label: String, reference: DecodedAudioAnalysis, other: DecodedAudioAnalysis) {
            val exact = reference.fingerprints.toHashSet()
            val hashes = reference.fingerprints.map { it ushr 32 }.toHashSet()
            val bins = minOf(reference.envelope.size, other.envelope.size)
            var close = 0
            for (i in 0 until bins) if (kotlin.math.abs(reference.envelope[i] - other.envelope[i]) <= 1) close++
            val line = "$label: fingerprints ${other.fingerprints.size} of ${reference.fingerprints.size}, " +
                "identical ${other.fingerprints.count { it in exact }}, same hash ${other.fingerprints.count { (it ushr 32) in hashes }}, " +
                "envelope within 1: $close/$bins"
            Log.i(tag, line)
            sink.appendLine(line)
        }

        val codecSerial = run("MediaCodec, 1 worker", native = false, workers = 1)
        val codecParallel = run("MediaCodec, 4 workers", native = false, workers = 4)
        val nativeSerial = run("in-process MP3, 1 worker", native = true, workers = 1)
        val nativeParallel = run("in-process MP3, 4 workers", native = true, workers = 4)
        compare("MediaCodec 4 workers vs 1", codecSerial, codecParallel)
        compare("in-process 4 workers vs 1", nativeSerial, nativeParallel)
        compare("in-process vs MediaCodec", codecSerial, nativeSerial)
        File(context.filesDir, "benchmark-accuracy.txt").writeText(sink.toString())
    }

    @Test
    fun benchmarkStages() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val source = File(dir, "bench.mp3")
        assumeTrue("Push a long episode to ${source.absolutePath} first", source.isFile)

        sink.appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}, abi: ${Build.SUPPORTED_ABIS.firstOrNull()}")
        sink.appendLine("file: ${source.length()} bytes")

        var durationMs = 0L
        timed("probe duration") { durationMs = probeAudioDurationMs(source) ?: 0L }
        sink.appendLine("duration: $durationMs ms")

        val mime = run {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(source.absolutePath)
                (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
                    .first { it.getString("mime")?.startsWith("audio/") == true }.getString("mime")
            } finally { extractor.release() }
        }
        val decoders = android.media.MediaCodecList(android.media.MediaCodecList.ALL_CODECS).codecInfos
            .filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, true) } }
        sink.appendLine("decoders for $mime: ${decoders.joinToString { it.name }}")
        for (info in decoders) {
            timed("raw decode 5 min [${info.name}]") { rawDecode(source, info.name, limitMs = 300_000) }
        }
        timed("raw decode 5 min [default decoder, priority hints]") { rawDecode(source, priorityHints = true, limitMs = 300_000) }
        timed("raw decode 5 min [default decoder]") { rawDecode(source, limitMs = 300_000) }

        repeat(2) { run ->
            val bytes = timed("raw MediaCodec decode #$run") { rawDecode(source) }
            sink.appendLine("raw decoded bytes: $bytes")
        }

        if (durationMs > 0) {
            repeat(2) { run -> timed("parallel raw decode x2 #$run") { parallelRawDecode(source, 2, durationMs) } }
            repeat(2) { run -> timed("parallel raw decode x4 #$run") { parallelRawDecode(source, 4, durationMs) } }
        }

        val pcm = File(dir, "bench.pcm")
        repeat(2) { run ->
            timed("decode to PCM file (MediaCodec + Kotlin resample + disk) #$run") {
                decodeAudio(source, pcm, targetRate = 8000)
            }
        }
        sink.appendLine("pcm bytes: ${pcm.length()}")

        // Native analysis alone, on the already-decoded 8 kHz PCM.
        val pcmBytes = pcm.readBytes()
        repeat(2) { run ->
            timed("native analysis only (8 kHz PCM) #$run") {
                val handle = NativeFingerprint.createAnalyzer(8000, 1, 8000, 16, true)
                try {
                    var off = 0
                    while (off < pcmBytes.size) {
                        val n = minOf(65536, pcmBytes.size - off)
                        NativeFingerprint.feedPcmBytes(handle, pcmBytes, off, n)
                        off += n
                    }
                    NativeFingerprint.finishAnalyzer(handle)
                    NativeFingerprint.analyzerEnvelope(handle)
                } finally {
                    NativeFingerprint.destroyAnalyzer(handle)
                }
            }
        }
        pcm.delete()

        lateinit var analysis: DecodedAudioAnalysis
        repeat(2) { run ->
            timed("decode + native analysis (serial) #$run") {
                analysis = runBlocking { decodeAudioForAnalysis(source, targetRate = 8000, envelopeRate = 16, fingerprint = true, workers = 1, nativeMp3 = false) }
            }
        }
        sink.appendLine("serial fingerprints: ${analysis.fingerprints.size}, envelope: ${analysis.envelope.size}")

        lateinit var parallel: DecodedAudioAnalysis
        timed("decode + native analysis (4 workers)") {
            parallel = runBlocking { decodeAudioForAnalysis(source, targetRate = 8000, envelopeRate = 16, fingerprint = true, workers = 4, nativeMp3 = false) }
        }
        for (workers in intArrayOf(1, 2, 4)) {
            repeat(2) { run ->
                timed("in-process MP3 decode + analysis ($workers workers) #$run") {
                    runBlocking { decodeAudioForAnalysis(source, targetRate = 8000, envelopeRate = 16, fingerprint = true, workers = workers) }
                }
            }
        }
        timed("mp3 frame index scan") { scanMp3(source) }
        val serialSet = analysis.fingerprints.toHashSet()
        val shared = parallel.fingerprints.count { it in serialSet }
        val bins = minOf(analysis.envelope.size, parallel.envelope.size)
        var closeBins = 0
        var diffSum = 0L
        for (i in 0 until bins) {
            val d = kotlin.math.abs(analysis.envelope[i] - parallel.envelope[i])
            diffSum += d
            if (d <= 1) closeBins++
        }
        val serialHashes = analysis.fingerprints.map { it ushr 32 }.toHashSet()
        val hashShared = parallel.fingerprints.count { (it ushr 32) in serialHashes }
        fun span(values: LongArray) = if (values.isEmpty()) "empty" else "${values.minOf { it and 0xffffffffL }}..${values.maxOf { it and 0xffffffffL }}"
        val comparison = "parallel fingerprints: ${parallel.fingerprints.size} (shared $shared of ${serialSet.size}, hashShared $hashShared), " +
            "span serial ${span(analysis.fingerprints)} parallel ${span(parallel.fingerprints)}, " +
            "envelope bins: ${parallel.envelope.size} vs ${analysis.envelope.size}, " +
            "within 1: $closeBins/$bins, mean diff ${if (bins > 0) diffSum.toDouble() / bins else 0.0}"
        File(dir, "serial.fp").writeText(analysis.fingerprints.joinToString("\n"))
        File(dir, "parallel.fp").writeText(parallel.fingerprints.joinToString("\n"))
        File(dir, "serial.env").writeText(analysis.envelope.joinToString("\n"))
        File(dir, "parallel.env").writeText(parallel.envelope.joinToString("\n"))
        Log.i(tag, comparison)
        sink.appendLine(comparison)

        val packed = analysis.fingerprints
        timed("build fingerprint index") { PackedHashIndex(packed) }
        timed("intra-episode repeat match") { MatchFinder.intraEpisodePacked(packed) }
        val index = PackedHashIndex(packed)
        timed("cross-episode match x40") {
            repeat(40) { MatchFinder.crossEpisodeBidirectional(index, packed) }
        }

        timed("mp3 splice scan") { Mp3SpliceDetector.detect(source) }

        // Marker alignment on a synthetic clean/downloaded pair with six 30 s breaks.
        val rate = 16
        val clean = ArrayList<Int>()
        val downloaded = ArrayList<Int>()
        val envelope = analysis.envelope
        val markers = ArrayList<Long>()
        var cursor = 0
        for (i in 0 until 6) {
            val adStart = (300 + i * 400) * rate
            while (cursor < adStart && cursor < envelope.size) {
                val v = envelope[cursor]
                clean.add(v); downloaded.add(v); cursor++
            }
            markers.add(cursor * 1000L / rate)
            cursor += 30 * rate
            repeat(30 * rate) { downloaded.add(8000) }
        }
        while (cursor < envelope.size) {
            val v = envelope[cursor]
            clean.add(v); downloaded.add(v); cursor++
        }
        if (clean.size > 120 * rate) {
            timed("marker align (6 breaks)") {
                alignAdBreaks(markers, clean.toIntArray(), downloaded.toIntArray(), rate)
            }
        }

        File(context.filesDir, "benchmark.txt").writeText(sink.toString())
        Log.i(tag, "done")
    }
}
