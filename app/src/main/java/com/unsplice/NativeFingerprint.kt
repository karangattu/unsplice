package com.unsplice

import java.nio.ByteBuffer

fun unpackFingerprint(value: Long) = Fingerprint((value ushr 32).toInt(), value and 0xffffffffL)

fun packFingerprint(hash: Int, timeMs: Long): Long = (hash.toLong() shl 32) or (timeMs and 0xffffffffL)

fun packedHash(packed: Long): Int = (packed ushr 32).toInt()

fun packedTimeMs(packed: Long): Long = packed and 0xffffffffL

const val MP3_TICKS_PER_SECOND = 14_112_000L
const val MP3_NOT_MP3 = Long.MIN_VALUE

object NativeFingerprint {
    init { System.loadLibrary("unsplice") }
    external fun generateFingerprints(pcmFilePath: String): LongArray
    external fun generateFingerprintsFromBytes(bytes: ByteArray, length: Int): LongArray
    /** [startInputSample] is the absolute input-sample position of the first buffer; times and envelope bins come back absolute. */
    external fun createAnalyzer(sampleRate: Int, channels: Int, targetRate: Int, envelopeRate: Int, enableFingerprint: Boolean, startInputSample: Long = 0): Long
    external fun configureAnalyzer(handle: Long, sampleRate: Int, channels: Int)
    external fun feedPcmBuffer(handle: Long, buffer: ByteBuffer, offset: Int, size: Int)
    external fun feedPcmBytes(handle: Long, bytes: ByteArray, offset: Int, size: Int)
    external fun finishAnalyzer(handle: Long): LongArray
    external fun analyzerEnvelope(handle: Long): IntArray
    external fun analyzerEnvelopeStartBin(handle: Long): Long
    external fun destroyAnalyzer(handle: Long)

    // In-process MP3 decoding (see mp3_analyzer.h). Positions are in ticks, MP3_TICKS_PER_SECOND to the second.
    external fun createMp3(targetRate: Int, envelopeRate: Int, enableFingerprint: Boolean, startTicks: Long, baseOffset: Long, scanOnly: Boolean, leadingSkip: Int): Long
    /** Returns the position reached, or [MP3_NOT_MP3] when the bytes are not MP3 audio. */
    external fun feedMp3(handle: Long, bytes: ByteArray, size: Int, last: Boolean): Long
    external fun mp3SeekPoints(handle: Long): LongArray
    external fun finishMp3(handle: Long): LongArray
    external fun mp3Envelope(handle: Long): IntArray
    external fun mp3EnvelopeStartBin(handle: Long): Long
    external fun destroyMp3(handle: Long)
}
