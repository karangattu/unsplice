package com.unsplice

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLong

/**
 * MP3 episodes are decoded in-process by the native library instead of MediaCodec: no
 * codec process, no per-buffer IPC, and any number of ranges side by side. Because the
 * decoder takes bytes as they come, the same code analyses a download while it arrives.
 */

/**
 * The MP3 decoder delay. MediaCodec drops these samples, plus the encoder delay the file's
 * header declares, from the start of a stream; the native decoder does the same so both
 * produce the same fingerprints and episodes analysed by either still match.
 */
internal const val MP3_LEADING_SKIP = 529

/** Envelope rate used while the publisher's waveform rate is not known yet; every common rate divides it. */
internal const val FOLLOW_ENVELOPE_RATE = 400

/** A finished download with more than this left to decode is handed to the parallel workers. */
private const val FOLLOW_HANDOVER_BYTES = 2L * 1024 * 1024
private const val MIN_FOLLOW_HEAD_MS = 30_000L
private const val MP3_OVERLAP_MS = 5_000L
private const val MIN_RANGE_MS = 20_000L
private const val READ_BYTES = 32 * 1024

internal fun mp3MsToTicks(ms: Long): Long = ms * (MP3_TICKS_PER_SECOND / 1000)
internal fun mp3TicksToMs(ticks: Long): Long = ticks / (MP3_TICKS_PER_SECOND / 1000)

/** Frames a decode can start from, as flat (ticks, byteOffset) pairs in stream order. */
internal class Mp3SeekIndex(private val points: LongArray, val endTicks: Long) {
    /** The last indexed frame at or before [ticks] as (ticks, byteOffset); the first one when none is. */
    fun at(ticks: Long): Pair<Long, Long> {
        if (points.size < 2) return 0L to 0L
        var low = 0
        var high = points.size / 2 - 1
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (points[mid * 2] <= ticks) low = mid else high = mid - 1
        }
        return points[low * 2] to points[low * 2 + 1]
    }
}

/** Max-pools a fine envelope to [rate] values per second, as if it had been taken at that rate. */
internal fun poolEnvelope(fine: IntArray, fineRate: Int, rate: Int): IntArray {
    if (rate == fineRate || rate <= 0 || fineRate <= 0) return fine
    val out = IntArray((fine.size.toLong() * rate / fineRate).toInt())
    for (j in fine.indices) {
        val k = (j.toLong() * rate / fineRate).toInt()
        if (k < out.size && fine[j] > out[k]) out[k] = fine[j]
    }
    return out
}

/** The native decoder's length is trusted only when it roughly agrees with the platform's. */
internal fun mp3DurationPlausible(nativeMs: Long, probedMs: Long?): Boolean {
    if (nativeMs <= 0L) return false
    if (probedMs == null || probedMs <= 0L) return true
    return kotlin.math.abs(nativeMs - probedMs) <= 2_000L + probedMs / 50
}

/** Walks the frame headers from [fromOffset] without decoding. Null when the file is not MP3. */
internal fun scanMp3(file: File, fromOffset: Long = 0, fromTicks: Long = 0, shouldStop: () -> Boolean = { false }): Mp3SeekIndex? {
    val handle = NativeFingerprint.createMp3(8000, 0, false, fromTicks, fromOffset, true, MP3_LEADING_SKIP)
    try {
        val buffer = ByteArray(READ_BYTES * 2)
        var end = fromTicks
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(fromOffset)
            while (true) {
                if (shouldStop()) throw CancellationException("MP3 scan stopped")
                val read = raf.read(buffer)
                end = NativeFingerprint.feedMp3(handle, buffer, read.coerceAtLeast(0), read < 0)
                if (end == MP3_NOT_MP3) return null
                if (read < 0) break
            }
        }
        return Mp3SeekIndex(NativeFingerprint.mp3SeekPoints(handle), end)
    } finally {
        NativeFingerprint.destroyMp3(handle)
    }
}

/** Decodes from the indexed frame before [rangeStartMs] until [rangeEndMs] and keeps [keepStartMs, keepEndMs). */
private fun decodeMp3Range(
    file: File,
    index: Mp3SeekIndex,
    rangeStartMs: Long,
    rangeEndMs: Long?,
    keepStartMs: Long,
    keepEndMs: Long,
    envelopeRate: Int,
    fingerprint: Boolean,
    shouldStop: () -> Boolean,
    onPosition: (Long) -> Unit
): SegmentAnalysis {
    val (startTicks, startOffset) = if (rangeStartMs <= 0L) 0L to 0L else index.at(mp3MsToTicks(rangeStartMs))
    val untilTicks = rangeEndMs?.let(::mp3MsToTicks) ?: Long.MAX_VALUE
    val handle = NativeFingerprint.createMp3(8000, envelopeRate, fingerprint, startTicks, startOffset, false, MP3_LEADING_SKIP)
    try {
        val buffer = ByteArray(READ_BYTES)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(startOffset)
            while (true) {
                if (shouldStop()) throw CancellationException("MP3 decode stopped")
                val read = raf.read(buffer)
                val position = NativeFingerprint.feedMp3(handle, buffer, read.coerceAtLeast(0), read < 0)
                check(position != MP3_NOT_MP3) { "MP3 decoder lost the stream" }
                onPosition(position)
                if (read < 0 || position >= untilTicks) break
            }
        }
        val fingerprints = NativeFingerprint.finishMp3(handle)
        return keptSegment(
            fingerprints,
            NativeFingerprint.mp3Envelope(handle),
            NativeFingerprint.mp3EnvelopeStartBin(handle),
            keepStartMs, keepEndMs, envelopeRate
        )
    } finally {
        NativeFingerprint.destroyMp3(handle)
    }
}

/** Decodes [fromMs, endMs) on up to [workers] threads; each range starts early so its kept part is seamless. */
private suspend fun decodeMp3Ranges(
    file: File,
    index: Mp3SeekIndex,
    fromMs: Long,
    endMs: Long,
    workers: Int,
    envelopeRate: Int,
    fingerprint: Boolean,
    onProgress: (Long, Long) -> Unit
): List<SegmentAnalysis> = coroutineScope {
    val span = (endMs - fromMs).coerceAtLeast(0L)
    val count = minOf(workers.coerceAtLeast(1), (span / MIN_RANGE_MS).toInt().coerceAtLeast(1))
    val job = coroutineContext.job
    val done = AtomicLong(fromMs)
    (0 until count).map { i ->
        async(Dispatchers.IO) {
            val keepStart = fromMs + span * i / count
            val keepEnd = if (i == count - 1) endMs else fromMs + span * (i + 1) / count
            var last = -1L
            decodeMp3Range(
                file, index,
                rangeStartMs = (keepStart - MP3_OVERLAP_MS).coerceAtLeast(0L),
                rangeEndMs = if (i == count - 1) null else keepEnd + MP3_OVERLAP_MS,
                keepStartMs = keepStart,
                keepEndMs = keepEnd,
                envelopeRate = envelopeRate,
                fingerprint = fingerprint,
                shouldStop = { !job.isActive }
            ) { ticks ->
                val ms = mp3TicksToMs(ticks).coerceIn(keepStart, keepEnd)
                if (last >= 0L && ms > last) onProgress(done.addAndGet(ms - last).coerceAtMost(endMs), endMs)
                last = maxOf(last, ms)
            }
        }
    }.awaitAll()
}

/** Analyses a whole MP3 file. Null when it is not MP3, so the caller can use the platform decoder. */
internal suspend fun analyzeMp3File(
    file: File,
    envelopeRate: Int,
    fingerprint: Boolean,
    workers: Int,
    onProgress: (Long, Long) -> Unit = { _, _ -> }
): DecodedAudioAnalysis? = coroutineScope {
    val job = coroutineContext.job
    val index = scanMp3(file) { !job.isActive } ?: return@coroutineScope null
    val endMs = mp3TicksToMs(index.endTicks)
    if (endMs <= 0L) return@coroutineScope null
    val segments = decodeMp3Ranges(file, index, 0L, endMs, workers, envelopeRate, fingerprint, onProgress)
    onProgress(endMs, endMs)
    val merged = mergeAnalysisSegments(segments, endMs, envelopeRate)
    DecodedAudioAnalysis(endMs, merged.envelope, merged.fingerprints)
}

/** A download in progress: how much of the file is on disk, and whether more is coming. */
internal class GrowingFile {
    @Volatile var written = 0L
    @Volatile var finished = false
}

internal sealed interface Mp3Follow {
    /** The whole file was analysed while it downloaded. */
    class Complete(val analysis: DecodedAudioAnalysis) : Mp3Follow

    /** The download outran the decoder: [head] covers up to [keptUntilMs], the rest starts from the resume frame. */
    class Partial(val head: SegmentAnalysis, val keptUntilMs: Long, val resumeTicks: Long, val resumeOffset: Long) : Mp3Follow

    /** Not MP3, or too little was decoded to be worth keeping. */
    object Unusable : Mp3Follow
}

/**
 * Analyses [file] while it is still being written, reading only what [growth] says is on
 * disk. Runs on one thread and blocks it until the download ends. When the download
 * finishes far ahead of the decoder and [handOver] is set, it stops early and returns the
 * part it has, so the rest can be decoded in parallel by [completeFollowedMp3].
 */
internal fun followMp3(
    file: File,
    growth: GrowingFile,
    envelopeRate: Int,
    handOver: Boolean,
    handOverBytes: Long = FOLLOW_HANDOVER_BYTES,
    minHeadMs: Long = MIN_FOLLOW_HEAD_MS,
    shouldStop: () -> Boolean
): Mp3Follow {
    val handle = NativeFingerprint.createMp3(8000, envelopeRate, true, 0, 0, false, MP3_LEADING_SKIP)
    var raf: RandomAccessFile? = null
    try {
        val buffer = ByteArray(READ_BYTES)
        var consumed = 0L
        var position = 0L
        var partial = false
        while (true) {
            if (shouldStop()) return Mp3Follow.Unusable
            // Read the flag first: once it is set the byte count is final.
            val finished = growth.finished
            val available = growth.written - consumed
            if (available <= 0L) {
                if (finished) break
                Thread.sleep(25)
                continue
            }
            if (finished && handOver && available > handOverBytes) {
                partial = true
                break
            }
            val input = raf ?: RandomAccessFile(file, "r").also { raf = it }
            val read = input.read(buffer, 0, minOf(available, buffer.size.toLong()).toInt())
            if (read <= 0) {
                Thread.sleep(25)
                continue
            }
            consumed += read
            position = NativeFingerprint.feedMp3(handle, buffer, read, false)
            if (position == MP3_NOT_MP3) return Mp3Follow.Unusable
        }
        if (!partial) {
            position = NativeFingerprint.feedMp3(handle, buffer, 0, true)
            if (position == MP3_NOT_MP3) return Mp3Follow.Unusable
            val fingerprints = NativeFingerprint.finishMp3(handle)
            return Mp3Follow.Complete(
                DecodedAudioAnalysis(mp3TicksToMs(position), NativeFingerprint.mp3Envelope(handle), fingerprints)
            )
        }
        // The last seconds decoded have no lookahead yet, so the tail decode redoes them.
        val keptUntilMs = mp3TicksToMs(position) - MP3_OVERLAP_MS
        if (keptUntilMs < minHeadMs) return Mp3Follow.Unusable
        val resume = Mp3SeekIndex(NativeFingerprint.mp3SeekPoints(handle), position)
            .at(mp3MsToTicks(keptUntilMs - MP3_OVERLAP_MS))
        val fingerprints = NativeFingerprint.finishMp3(handle)
        val head = keptSegment(fingerprints, NativeFingerprint.mp3Envelope(handle), 0L, 0L, keptUntilMs, envelopeRate)
        return Mp3Follow.Partial(head, keptUntilMs, resume.first, resume.second)
    } catch (e: java.io.IOException) {
        return Mp3Follow.Unusable
    } finally {
        raf?.close()
        NativeFingerprint.destroyMp3(handle)
    }
}

/** Decodes what [followMp3] left and joins it to the part analysed during the download. */
internal suspend fun completeFollowedMp3(
    file: File,
    partial: Mp3Follow.Partial,
    envelopeRate: Int,
    workers: Int,
    onProgress: (Long, Long) -> Unit = { _, _ -> }
): DecodedAudioAnalysis? = coroutineScope {
    val job = coroutineContext.job
    val index = scanMp3(file, partial.resumeOffset, partial.resumeTicks) { !job.isActive } ?: return@coroutineScope null
    val endMs = mp3TicksToMs(index.endTicks)
    if (endMs <= partial.keptUntilMs) return@coroutineScope null
    val tail = decodeMp3Ranges(file, index, partial.keptUntilMs, endMs, workers, envelopeRate, true, onProgress)
    onProgress(endMs, endMs)
    val merged = mergeAnalysisSegments(listOf(partial.head) + tail, endMs, envelopeRate)
    DecodedAudioAnalysis(endMs, merged.envelope, merged.fingerprints)
}

/**
 * Turns what [followMp3] produced into a finished analysis at [envelopeRate], decoding the
 * remainder if the download outran it. Null when there is nothing usable, so the caller
 * analyses the file from scratch.
 */
internal suspend fun analysisFromFollow(
    follow: Mp3Follow?,
    audio: File,
    envelopeRate: Int,
    workers: Int,
    probedDurationMs: Long?,
    onProgress: (Long, Long) -> Unit = { _, _ -> }
): DecodedAudioAnalysis? {
    val fine = when (follow) {
        is Mp3Follow.Complete -> follow.analysis
        is Mp3Follow.Partial -> completeFollowedMp3(audio, follow, FOLLOW_ENVELOPE_RATE, workers, onProgress)
        else -> null
    } ?: return null
    if (!mp3DurationPlausible(fine.durationMs ?: 0L, probedDurationMs)) return null
    return DecodedAudioAnalysis(
        fine.durationMs,
        poolEnvelope(fine.envelope, FOLLOW_ENVELOPE_RATE, envelopeRate),
        fine.fingerprints
    )
}
