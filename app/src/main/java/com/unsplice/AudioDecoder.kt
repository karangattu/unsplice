package com.unsplice

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import java.io.BufferedOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class DecodedAudioAnalysis(
    val durationMs: Long?,
    val envelope: IntArray,
    val fingerprints: LongArray
)

fun probeAudioDurationMs(source: File): Long? {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(source.absolutePath)
        val index = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        }
        if (index != null) {
            val format = extractor.getTrackFormat(index)
            if (format.containsKey(MediaFormat.KEY_DURATION)) {
                val us = format.getLong(MediaFormat.KEY_DURATION)
                if (us > 0L) return us / 1000L
            }
        }
    } catch (_: Exception) {
    } finally {
        extractor.release()
    }
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(source.absolutePath)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
    } catch (_: Exception) {
        null
    } finally {
        retriever.release()
    }
}

/**
 * Counts the cores worth giving a decode thread: those within 30% of the fastest core's
 * top frequency. That takes the prime and performance cores of a big.LITTLE phone and
 * leaves the efficiency cores out. Zero when the frequencies are unknown.
 */
internal fun performanceCoreCount(maxFrequencies: List<Long>): Int {
    val top = maxFrequencies.maxOrNull() ?: return 0
    if (top <= 0L) return 0
    return maxFrequencies.count { it * 10 >= top * 7 }
}

private val deviceCoreFrequencies: List<Long> by lazy {
    (0 until Runtime.getRuntime().availableProcessors()).mapNotNull { cpu ->
        try {
            File("/sys/devices/system/cpu/cpu$cpu/cpufreq/cpuinfo_max_freq").readText().trim().toLongOrNull()
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Decode workers for one episode. While charging, one per performance core, up to six;
 * four when the core layout cannot be read. On battery two keep the drain and heat down.
 * The floor of one keeps single-core devices serial.
 */
internal fun analysisDecodeWorkers(
    charging: Boolean,
    cores: Int = Runtime.getRuntime().availableProcessors(),
    performanceCores: Int = performanceCoreCount(deviceCoreFrequencies)
): Int {
    val wanted = when {
        !charging -> 2
        performanceCores > 0 -> performanceCores.coerceIn(2, 6)
        else -> 4
    }
    return minOf(wanted, cores.coerceAtLeast(1))
}

/** Ranges decoded in parallel overlap by this much so codec priming and the fingerprint lookahead stay outside the kept part. */
private const val DECODE_OVERLAP_MS = 5_000L

/** Below this a parallel split cannot pay for itself; the file is decoded in one pass. */
private const val MIN_PARALLEL_DURATION_MS = 90_000L
private const val MIN_PARALLEL_SEGMENT_MS = 20_000L

private inline fun pumpDecodedAudio(
    source: File,
    rangeStartMs: Long = 0,
    rangeEndMs: Long? = null,
    shouldStop: () -> Boolean = { Thread.currentThread().isInterrupted },
    onProgress: (Long, Long) -> Unit,
    onStart: (startUs: Long) -> Unit = {},
    onFormat: (sampleRate: Int, channels: Int, durationUs: Long) -> Unit,
    onFormatChanged: (sampleRate: Int, channels: Int) -> Unit,
    onBuffer: (buffer: ByteBuffer, offset: Int, size: Int, presentationTimeUs: Long) -> Unit
) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(source.absolutePath)
        val index = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("No audio track found")
        extractor.selectTrack(index)
        // Walk to the range start instead of seeking: MediaExtractor's timestamps after a
        // seek can be seconds away from the audio it actually returns, which would shift
        // this range's fingerprints against the serial time base.
        while (rangeStartMs > 0L && extractor.sampleTime in 0L until rangeStartMs * 1000L) {
            if (shouldStop()) throw InterruptedException()
            extractor.advance()
        }
        val format = extractor.getTrackFormat(index)
        var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        var channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        onStart(if (extractor.sampleTime >= 0L) extractor.sampleTime else rangeStartMs * 1000L)
        onFormat(sampleRate, channelCount, durationUs)

        val decoder = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()

        var inputDone = false
        var outputDone = false
        var noOutputCount = 0
        var lastProgressUs = -1L
        val info = MediaCodec.BufferInfo()

        while (!outputDone) {
            if (shouldStop()) throw InterruptedException()
            var inputQueued = false

            while (!inputDone) {
                val inputIndex = decoder.dequeueInputBuffer(0)
                if (inputIndex < 0) break
                val input = requireNotNull(decoder.getInputBuffer(inputIndex))
                val size = extractor.readSampleData(input, 0)
                if (size < 0 || (rangeEndMs != null && extractor.sampleTime > rangeEndMs * 1000L)) {
                    decoder.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                    break
                } else {
                    inputQueued = true
                    val sampleTime = extractor.sampleTime
                    decoder.queueInputBuffer(inputIndex, 0, size, sampleTime, 0)
                    if (durationUs > 0 && sampleTime >= 0) {
                        val delta = sampleTime - lastProgressUs
                        if (lastProgressUs < 0 || delta >= 250_000L || delta < 0) {
                            lastProgressUs = sampleTime
                            onProgress(sampleTime.coerceAtMost(durationUs), durationUs)
                        }
                    }
                    extractor.advance()
                }
            }

            var timeoutUs = if (inputQueued) 0L else 1000L
            while (!outputDone) {
                val outIndex = decoder.dequeueOutputBuffer(info, timeoutUs)
                if (outIndex >= 0) {
                    noOutputCount = 0
                    if (info.size > 0) {
                        val buffer = requireNotNull(decoder.getOutputBuffer(outIndex))
                        onBuffer(buffer, info.offset, info.size, info.presentationTimeUs)
                    }
                    outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    decoder.releaseOutputBuffer(outIndex, false)
                    timeoutUs = 0L
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    noOutputCount = 0
                    val decoded = decoder.outputFormat
                    sampleRate = if (decoded.containsKey(MediaFormat.KEY_SAMPLE_RATE)) decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE) else sampleRate
                    channelCount = if (decoded.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else channelCount
                    onFormatChanged(sampleRate, channelCount)
                    timeoutUs = 0L
                } else {
                    if (inputDone) {
                        noOutputCount++
                        if (noOutputCount > 50) break
                    }
                    break
                }
            }
        }
        if (durationUs > 0) {
            onProgress(rangeEndMs?.let { minOf(it * 1000L, durationUs) } ?: durationUs, durationUs)
        }
    } finally {
        codec?.release()
        extractor.release()
    }
}

fun decodeAudio(source: File, destination: File, targetRate: Int = 8000, onProgress: (Long, Long) -> Unit = { _, _ -> }): Int {
    var rate = targetRate
    var currentSampleRate = 44100
    var resampler: PcmResampler? = null
    var sampleBuf = ShortArray(16384)
    var byteBuf = ByteArray(32768)

    BufferedOutputStream(destination.outputStream(), 65536).use { output ->
        pumpDecodedAudio(
            source = source,
            onProgress = onProgress,
            onFormat = { sampleRate, channels, _ ->
                currentSampleRate = sampleRate
                rate = if (sampleRate >= targetRate) targetRate else 8000
                resampler = PcmResampler(sampleRate, channels, rate)
            },
            onFormatChanged = { sampleRate, channels ->
                currentSampleRate = sampleRate
                resampler = PcmResampler(sampleRate, channels, rate)
            },
            onBuffer = { buffer, offset, size, _ ->
                val le = buffer.order(ByteOrder.LITTLE_ENDIAN)
                le.position(offset)
                le.limit(offset + size)
                val numSamples = size / 2
                if (sampleBuf.size < numSamples) sampleBuf = ShortArray(numSamples)
                le.asShortBuffer().get(sampleBuf, 0, numSamples)
                val maxOutBytes = ((numSamples.toLong() * rate / currentSampleRate + 2) * 2).toInt()
                if (byteBuf.size < maxOutBytes) byteBuf = ByteArray(maxOf(byteBuf.size * 2, maxOutBytes))
                val written = resampler!!.convertToBytes(sampleBuf, numSamples, byteBuf, 0)
                if (written > 0) output.write(byteBuf, 0, written)
            }
        )
    }
    return rate
}

private class PcmFallback {
    var bytes = ByteArray(0)
}

private fun feedNative(handle: Long, buffer: ByteBuffer, offset: Int, size: Int, fallback: PcmFallback) {
    if (buffer.isDirect) {
        NativeFingerprint.feedPcmBuffer(handle, buffer, offset, size)
    } else {
        if (fallback.bytes.size < size) fallback.bytes = ByteArray(maxOf(fallback.bytes.size * 2, size))
        buffer.limit(offset + size)
        buffer.position(offset)
        buffer.get(fallback.bytes, 0, size)
        NativeFingerprint.feedPcmBytes(handle, fallback.bytes, 0, size)
    }
}

private fun decodeAudioForAnalysisSerial(
    source: File,
    targetRate: Int,
    envelopeRate: Int,
    fingerprint: Boolean,
    shouldStop: () -> Boolean,
    onProgress: (Long, Long) -> Unit
): DecodedAudioAnalysis {
    var handle = 0L
    var durationMs: Long? = null
    val fallback = PcmFallback()
    try {
        pumpDecodedAudio(
            source = source,
            shouldStop = shouldStop,
            onProgress = onProgress,
            onFormat = { sampleRate, channels, durationUs ->
                durationMs = (durationUs / 1000L).takeIf { it > 0L }
                val rate = if (sampleRate >= targetRate) targetRate else 8000
                handle = NativeFingerprint.createAnalyzer(sampleRate, channels, rate, envelopeRate, fingerprint)
            },
            onFormatChanged = { sampleRate, channels ->
                if (handle != 0L) NativeFingerprint.configureAnalyzer(handle, sampleRate, channels)
            },
            onBuffer = { buffer, offset, size, _ ->
                if (handle == 0L) return@pumpDecodedAudio
                feedNative(handle, buffer, offset, size, fallback)
            }
        )
        val fingerprints = if (handle != 0L && fingerprint) NativeFingerprint.finishAnalyzer(handle) else LongArray(0)
        val envelope = if (handle != 0L && envelopeRate > 0) NativeFingerprint.analyzerEnvelope(handle) else IntArray(0)
        return DecodedAudioAnalysis(durationMs, envelope, fingerprints)
    } finally {
        if (handle != 0L) NativeFingerprint.destroyAnalyzer(handle)
    }
}

/** One decoder's slice: the part of its analysis that is kept. */
private class DecoderPipe(val keepStartMs: Long, val keepEndMs: Long) {
    @Volatile var result: SegmentAnalysis? = null
    @Volatile var error: Throwable? = null
}

/**
 * Decodes one time range with its own extractor and codec, so the ranges really run side
 * by side. A single shared reader cannot do that: the stream is in time order, so it only
 * reaches a later range once the earlier decoder has consumed everything before it.
 */
private fun runDecoder(
    source: File,
    pipe: DecoderPipe,
    rangeStartMs: Long,
    rangeEndMs: Long?,
    targetRate: Int,
    envelopeRate: Int,
    fingerprint: Boolean,
    stop: AtomicBoolean,
    report: (Long) -> Unit
) {
    var handle = 0L
    var firstSampleUs = 0L
    val fallback = PcmFallback()
    try {
        pumpDecodedAudio(
            source = source,
            rangeStartMs = rangeStartMs,
            rangeEndMs = rangeEndMs,
            shouldStop = { stop.get() || Thread.currentThread().isInterrupted },
            onProgress = { doneUs, _ -> report(doneUs) },
            onStart = { startUs -> firstSampleUs = startUs },
            onFormat = { sampleRate, channels, _ ->
                // Tell the analyzer where this range starts so its resampler, envelope bins
                // and fingerprint frames line up with the ones a serial decode would use.
                handle = NativeFingerprint.createAnalyzer(
                    sampleRate, channels,
                    if (sampleRate >= targetRate) targetRate else 8000,
                    envelopeRate, fingerprint, (firstSampleUs * sampleRate + 500_000L) / 1_000_000L
                )
            },
            onFormatChanged = { sampleRate, channels ->
                if (handle != 0L) NativeFingerprint.configureAnalyzer(handle, sampleRate, channels)
            },
            onBuffer = { buffer, offset, size, _ ->
                if (handle == 0L) return@pumpDecodedAudio
                feedNative(handle, buffer, offset, size, fallback)
            }
        )
        check(handle != 0L) { "Decoder produced no format" }

        val fingerprints = if (fingerprint) NativeFingerprint.finishAnalyzer(handle) else LongArray(0)
        val envelope = if (envelopeRate > 0) NativeFingerprint.analyzerEnvelope(handle) else IntArray(0)
        pipe.result = keptSegment(
            fingerprints, envelope, NativeFingerprint.analyzerEnvelopeStartBin(handle),
            pipe.keepStartMs, pipe.keepEndMs, envelopeRate
        )
    } catch (t: Throwable) {
        pipe.error = t
        stop.set(true)
    } finally {
        if (handle != 0L) NativeFingerprint.destroyAnalyzer(handle)
    }
}

/** Returns null when a worker fails (for example a codec instance limit), so the caller can decode serially instead. */
private suspend fun decodeAudioForAnalysisParallel(
    source: File,
    durationMs: Long,
    workers: Int,
    targetRate: Int,
    envelopeRate: Int,
    fingerprint: Boolean,
    onProgress: (Long, Long) -> Unit
): DecodedAudioAnalysis? = coroutineScope {
    val pipes = (0 until workers).map { i ->
        DecoderPipe(
            keepStartMs = durationMs * i / workers,
            keepEndMs = if (i == workers - 1) durationMs else durationMs * (i + 1) / workers
        )
    }
    val stop = AtomicBoolean(false)
    val job = currentCoroutineContext().job
    job.invokeOnCompletion { stop.set(true) }
    val decodedUs = AtomicLong(0)
    val lastUs = LongArray(workers) { -1L }
    val totalUs = durationMs * 1000L
    val reportLock = Any()

    fun report(worker: Int, sampleUs: Long) {
        synchronized(reportLock) {
            val previous = lastUs[worker]
            if (previous < 0L) {
                lastUs[worker] = sampleUs
            } else if (sampleUs > previous) {
                lastUs[worker] = sampleUs
                onProgress(decodedUs.addAndGet(sampleUs - previous).coerceAtMost(totalUs), totalUs)
            }
        }
    }

    pipes.mapIndexed { i, pipe ->
        async(Dispatchers.IO) {
            runDecoder(
                source = source,
                pipe = pipe,
                rangeStartMs = (pipe.keepStartMs - DECODE_OVERLAP_MS).coerceAtLeast(0),
                rangeEndMs = if (i == workers - 1) null else pipe.keepEndMs + DECODE_OVERLAP_MS,
                targetRate = targetRate,
                envelopeRate = envelopeRate,
                fingerprint = fingerprint,
                stop = stop
            ) { report(i, it) }
        }
    }.awaitAll()

    if (pipes.any { it.error != null }) {
        null
    } else {
        onProgress(totalUs, totalUs)
        val merged = mergeAnalysisSegments(pipes.map { requireNotNull(it.result) }, durationMs, envelopeRate)
        DecodedAudioAnalysis(durationMs, merged.envelope, merged.fingerprints)
    }
}

/**
 * Decodes the whole file and feeds it to the native analyzer. Long files are split across
 * [workers] decoders running in parallel; the result is merged on the absolute time grid.
 * MP3 is decoded in-process ([nativeMp3]); anything else, or an MP3 the native decoder
 * cannot make sense of, goes through MediaCodec.
 */
suspend fun decodeAudioForAnalysis(
    source: File,
    targetRate: Int = 8000,
    envelopeRate: Int = 0,
    fingerprint: Boolean = true,
    workers: Int = 0,
    nativeMp3: Boolean = true,
    onProgress: (Long, Long) -> Unit = { _, _ -> }
): DecodedAudioAnalysis {
    val context = currentCoroutineContext()
    val shouldStop = { !context.isActive || Thread.currentThread().isInterrupted }
    val count = if (workers > 0) workers else minOf(4, Runtime.getRuntime().availableProcessors())
    val durationMs = try { probeAudioDurationMs(source) } catch (_: Exception) { null }
    if (nativeMp3 && targetRate == 8000) {
        val native = try {
            analyzeMp3File(source, envelopeRate, fingerprint, count, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("AudioDecoder", "Native MP3 analysis failed, using MediaCodec", e)
            null
        }
        if (native != null && mp3DurationPlausible(native.durationMs ?: 0L, durationMs)) return native
        context.ensureActive()
    }
    if (count < 2 || durationMs == null || durationMs < MIN_PARALLEL_DURATION_MS || durationMs / count < MIN_PARALLEL_SEGMENT_MS) {
        return decodeAudioForAnalysisSerial(source, targetRate, envelopeRate, fingerprint, shouldStop, onProgress)
    }
    val parallel = decodeAudioForAnalysisParallel(source, durationMs, count, targetRate, envelopeRate, fingerprint, onProgress)
    if (parallel != null) return parallel
    context.ensureActive()
    return decodeAudioForAnalysisSerial(source, targetRate, envelopeRate, fingerprint, shouldStop, onProgress)
}
