package com.unsplice

import java.io.File
import org.json.JSONObject

data class TranscriptWord(val startMs: Long, val endMs: Long, val text: String)

data class TranscriptAdResult(val words: List<TranscriptWord>, val segments: List<Pair<Segment, Float>>)

fun writeTranscript(file: File, words: List<TranscriptWord>) {
    file.parentFile?.mkdirs()
    file.bufferedWriter().use { out -> for (w in words) out.write("${w.startMs}\t${w.endMs}\t${w.text}\n") }
}

fun readTranscript(file: File): List<TranscriptWord> = file.useLines { lines ->
    lines.mapNotNull { line ->
        val parts = line.split('\t', limit = 3)
        if (parts.size < 3) null else TranscriptWord(parts[0].toLong(), parts[1].toLong(), parts[2])
    }.toList()
}

/** A candidate ad segment and the score its wording earned. */
data class ScoredSegment(val segment: Segment, val score: Int)

/**
 * Confidence stored for `transcript` segments. It is below [AUTO_SKIP_CONFIDENCE], so the player only offers a
 * "Skip ad" button unless both boundaries match a splice in the downloaded audio.
 */
const val TRANSCRIPT_CONFIDENCE = 0.45f

/** Clusters scoring at least this much are stored at [TRANSCRIPT_CONFIDENCE]; lower-scoring ones at [TRANSCRIPT_WEAK_CONFIDENCE]. */
const val TRANSCRIPT_STRONG_SCORE = 9
const val TRANSCRIPT_WEAK_CONFIDENCE = 0.3f

/** Minimum cluster score to count as a sponsor read; the cluster must also contain a strong cue. */
private const val MIN_SCORE = 6
private const val STRONG = 3
private const val MEDIUM = 2
private const val WEAK = 1

/** Cues at most this far apart belong to the same read: the announcement and the code at the end can be 80 s apart. */
private const val CLUSTER_GAP_MS = 90_000L
/**
 * An interview-style read ("I'm here with the CTO of Acme" ... "learn more at acme.com") has cues only at its ends,
 * so a cluster that opens a read and a later one that closes it are joined across up to this gap.
 */
private const val BRACKET_GAP_MS = 240_000L
private const val MIN_LENGTH_MS = 10_000L
private const val MAX_LENGTH_MS = 8 * 60_000L
/** A silence between words at least this long is treated as a sentence boundary. */
private const val PAUSE_MS = 350L
private const val LOOK_BEFORE_MS = 8_000L
private const val LOOK_AFTER_MS = 10_000L
private const val MERGE_GAP_MS = 5_000L

private val domain = """[a-z0-9][a-z0-9-]*(?:\.[a-z0-9-]+)*\.(?:com|co|net|org|io|fm|tv|app|ai|shop|me|us|uk|ca)"""
private val spokenDomain = """[a-z0-9-]+ dot (?:com|co|net|org|io|fm|tv|app|ai|shop|me)"""

private enum class Kind { OPEN, CLOSE, ANY }

private data class Cue(val pattern: Regex, val weight: Int, val kind: Kind)

private fun cue(weight: Int, pattern: String, kind: Kind = Kind.ANY) = Cue(Regex("""\b(?:$pattern)\b"""), weight, kind)

private val cues = listOf(
    // Sponsorship announcements open a read
    cue(STRONG, "brought to you by", Kind.OPEN),
    cue(STRONG, "sponsored (?:today |this week |this episode )?by", Kind.OPEN),
    cue(STRONG, "(?:this|today's|the) (?:episode|show|podcast) is (?:sponsored|brought|supported|presented)", Kind.OPEN),
    cue(STRONG, "support for (?:this|the|today's) (?:show|podcast|episode|program) comes from", Kind.OPEN),
    cue(STRONG, "(?:our|today's|this week's|this episode's) (?:sponsors?|partners?)", Kind.OPEN),
    cue(STRONG, "thanks? to (?:our|today's) (?:sponsors?|partners?)", Kind.OPEN),
    cue(STRONG, "(?:a |another )?(?:word|message) from our (?:sponsors?|partners?)", Kind.OPEN),
    cue(STRONG, "(?:our|the) friends (?:at|over at) (?:$domain|$spokenDomain|[a-z0-9-]+)", Kind.OPEN),
    cue(STRONG, "(?:the )?sponsors? of (?:this|the|today's) (?:show|episode|podcast)", Kind.OPEN),
    cue(STRONG, "thank you to (?:our|the|today's) (?:sponsors?|partners?|friends)", Kind.OPEN),
    cue(STRONG, "i'm (?:here|back) with (?:a good friend|the (?:ceo|cto|founder|co-founder|head|vp))", Kind.OPEN),
    cue(STRONG, "paid (?:partnership|promotion|advertisement)", Kind.OPEN),
    cue(STRONG, "(?:in partnership|partnered) with", Kind.OPEN),
    cue(WEAK, "well friends", Kind.OPEN),
    // Calls to action close a read
    cue(STRONG, "(?:promo|offer|coupon|discount|referral) code", Kind.CLOSE),
    cue(STRONG, "use (?:the |my |our )?code", Kind.CLOSE),
    cue(STRONG, "code \\w+ at checkout", Kind.CLOSE),
    cue(STRONG, "(?:$domain|$spokenDomain) ?(?:/|slash) ?[a-z0-9-]+", Kind.CLOSE),
    cue(MEDIUM, "at checkout", Kind.CLOSE),
    cue(MEDIUM, "(?:go|head|head over|get over) (?:on over )?to (?:$domain|$spokenDomain|[a-z0-9-]+ dot)", Kind.CLOSE),
    cue(MEDIUM, "visit (?:$domain|$spokenDomain)", Kind.CLOSE),
    cue(MEDIUM, "learn more at (?:$domain|$spokenDomain)", Kind.CLOSE),
    cue(MEDIUM, "$domain|$spokenDomain"),
    cue(MEDIUM, "(?:\\d+ ?%|\\d+ percent|\\w+ percent) off", Kind.CLOSE),
    cue(MEDIUM, "(?:\\d+|\\w+) (?:dollars|bucks) off", Kind.CLOSE),
    cue(MEDIUM, "free (?:trial|shipping|month|sample|gift|returns)", Kind.CLOSE),
    cue(MEDIUM, "(?:\\d+|\\w+) (?:months?|weeks?|days?|years?) free", Kind.CLOSE),
    cue(MEDIUM, "free for (?:\\d+|\\w+) (?:months?|weeks?|days?)", Kind.CLOSE),
    cue(MEDIUM, "(?:first|your first) (?:month|order|purchase|box|visit)", Kind.CLOSE),
    cue(MEDIUM, "terms (?:and conditions )?apply", Kind.CLOSE),
    cue(MEDIUM, "money[- ]back guarantee", Kind.CLOSE),
    cue(MEDIUM, "risk[- ]free", Kind.CLOSE),
    cue(MEDIUM, "limited time", Kind.CLOSE),
    cue(MEDIUM, "new customers", Kind.CLOSE),
    cue(MEDIUM, "listeners (?:of this (?:show|podcast) )?(?:get|can get|receive|save)", Kind.CLOSE),
    cue(MEDIUM, "(?:exclusive|special) (?:offer|deal|discount)", Kind.CLOSE),
    cue(MEDIUM, "(?:link|links) in the (?:show notes|description|episode notes)", Kind.CLOSE),
    cue(WEAK, "sign up|signing up", Kind.CLOSE),
    cue(WEAK, "discount"),
    cue(WEAK, "download the app", Kind.CLOSE),
    cue(WEAK, "cancel (?:any ?time|whenever)", Kind.CLOSE),
    cue(WEAK, "(?:start|get started) today", Kind.CLOSE),
    cue(WEAK, "that's [a-z0-9-]+(?:\\.| dot )", Kind.CLOSE),
)

private data class Hit(val firstWord: Int, val lastWord: Int, val weight: Int, val kind: Kind, val text: String)

/**
 * Finds sponsor reads from how they are worded: a cluster of cues (sponsor announcements, promo codes, "go to
 * example.com/show", discounts) close together in time. Boundaries are widened to the nearest pause before the first
 * cue and after the last one, since the cues sit inside the read rather than at its edges.
 */
fun sponsorReads(words: List<TranscriptWord>): List<ScoredSegment> {
    if (words.isEmpty()) return emptyList()
    val tokens = words.map { normalise(it.text) }
    val offsets = IntArray(tokens.size)
    val text = StringBuilder()
    for ((i, token) in tokens.withIndex()) {
        offsets[i] = text.length
        text.append(token).append(' ')
    }
    val joined = text.toString()
    val hits = cues.flatMap { cue ->
        cue.pattern.findAll(joined).map { match -> Hit(wordAt(offsets, match.range.first), wordAt(offsets, match.range.last), cue.weight, cue.kind, match.value) }
    }.sortedBy { it.firstWord }

    val clusters = mutableListOf<MutableList<Hit>>()
    for (hit in hits) {
        val current = clusters.lastOrNull()
        if (current != null && words[hit.firstWord].startMs - words[current.last().lastWord].endMs <= CLUSTER_GAP_MS) current.add(hit)
        else clusters.add(mutableListOf(hit))
    }
    var i = 0
    while (i < clusters.size - 1) {
        val a = clusters[i]
        val b = clusters[i + 1]
        val gap = words[b.first().firstWord].startMs - words[a.last().lastWord].endMs
        if (gap <= BRACKET_GAP_MS && a.any { it.kind == Kind.OPEN } && b.any { it.kind == Kind.CLOSE } && b.none { it.kind == Kind.OPEN }) {
            a.addAll(b)
            clusters.removeAt(i + 1)
        } else i++
    }

    val found = clusters.mapNotNull { cluster ->
        // The same wording repeated ("acme.com ... acme.com") counts once, so a product discussed at length does not pile up points.
        val score = cluster.sumOf { it.weight }
        if (score < MIN_SCORE || cluster.none { it.weight == STRONG }) return@mapNotNull null
        val first = cluster.minOf { it.firstWord }
        val last = cluster.maxOf { it.lastWord }
        val start = pauseBefore(words, first) ?: (words[first].startMs - 1000).coerceAtLeast(0)
        val end = pauseAfter(words, last) ?: (words[last].endMs + 1000)
        val length = end - start
        if (length < MIN_LENGTH_MS || length > MAX_LENGTH_MS) null else ScoredSegment(Segment(start, end), score)
    }
    return merge(found)
}

/** Confidence to store for a cluster with [score]. */
fun transcriptConfidence(score: Int) = if (score >= TRANSCRIPT_STRONG_SCORE) TRANSCRIPT_CONFIDENCE else TRANSCRIPT_WEAK_CONFIDENCE

/**
 * Moves each edge of [segment] to the longest pause within [windowMs] of it. A pause is at least 300 ms
 * and two samples quieter than a tenth of the median loudness around the edge. The start moves to the end
 * of its pause, and the end moves to the start of its pause. [envelope] holds [rateHz] samples per second.
 */
fun refineEdges(segment: Segment, envelope: IntArray, rateHz: Int = 10, windowMs: Long = 6_000): Segment {
    if (envelope.isEmpty() || rateHz <= 0) return segment
    val minPauseFrames = maxOf(2, (300 * rateHz + 999) / 1000)
    fun snap(edgeMs: Long, isStart: Boolean): Long {
        val centre = (edgeMs * rateHz / 1000L).toInt()
        val radius = (windowMs * rateHz / 1000L).toInt()
        val from = (centre - radius).coerceAtLeast(0)
        val to = (centre + radius).coerceAtMost(envelope.size - 1)
        if (from > to) return edgeMs
        val sorted = envelope.copyOfRange(from, to + 1)
        sorted.sort()
        val threshold = sorted[sorted.size / 2] * 0.1f
        var bestFrom = -1
        var bestLength = 0
        var bestDistance = Int.MAX_VALUE
        var i = from
        while (i <= to) {
            if (envelope[i] >= threshold) { i++; continue }
            val runFrom = i
            while (i <= to && envelope[i] < threshold) i++
            val length = i - runFrom
            val distance = minOf(Math.abs(runFrom - centre), Math.abs(i - 1 - centre))
            if (length > bestLength || (length == bestLength && distance < bestDistance)) {
                bestFrom = runFrom; bestLength = length; bestDistance = distance
            }
        }
        if (bestLength < minPauseFrames) return edgeMs
        return (if (isStart) bestFrom + bestLength else bestFrom) * 1000L / rateHz
    }
    val start = snap(segment.startMs, true)
    val end = snap(segment.endMs, false)
    return if (end > start) Segment(start, end) else segment
}

/** Applies [refineEdges] to every segment in a batch. */
fun refineSegments(segments: List<Segment>, envelope: IntArray, rateHz: Int = 10): List<Segment> =
    if (envelope.isEmpty() || rateHz <= 0) segments else segments.map { refineEdges(it, envelope, rateHz) }

private fun normalise(word: String): String {
    val lower = word.trim().lowercase()
    val kept = lower.filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '/' || it == '\'' || it == '%' }
    return kept.trim('.', '-', '/', '\'')
}

private fun wordAt(offsets: IntArray, charIndex: Int): Int {
    var low = 0
    var high = offsets.size - 1
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (offsets[mid] <= charIndex) low = mid else high = mid - 1
    }
    return low
}

private fun pauseBefore(words: List<TranscriptWord>, index: Int): Long? {
    val limit = words[index].startMs - LOOK_BEFORE_MS
    var i = index
    while (i > 0 && words[i].startMs >= limit) {
        if (words[i].startMs - words[i - 1].endMs >= PAUSE_MS) return words[i].startMs
        i--
    }
    return if (i == 0 && words[0].startMs >= limit) 0 else null
}

private fun pauseAfter(words: List<TranscriptWord>, index: Int): Long? {
    val limit = words[index].endMs + LOOK_AFTER_MS
    var i = index
    while (i < words.size - 1 && words[i].endMs <= limit) {
        if (words[i + 1].startMs - words[i].endMs >= PAUSE_MS) return words[i].endMs
        i++
    }
    return if (i == words.size - 1 && words[i].endMs <= limit) words[i].endMs else null
}

private fun merge(segments: List<ScoredSegment>): List<ScoredSegment> {
    val result = mutableListOf<ScoredSegment>()
    for (s in segments.sortedBy { it.segment.startMs }) {
        val last = result.lastOrNull()
        if (last != null && s.segment.startMs - last.segment.endMs <= MERGE_GAP_MS) {
            result[result.size - 1] = ScoredSegment(Segment(last.segment.startMs, maxOf(last.segment.endMs, s.segment.endMs)), last.score + s.score)
        } else result.add(s)
    }
    return result
}

private val cueTimingRegex = Regex("""((?:\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{1,3})""")
private val inlineTagRegex = Regex("""<[^>]+>""")
private val whitespaceRegex = Regex("""\s+""")

private fun parseCueTimeMs(raw: String): Long? {
    val norm = raw.trim().replace(',', '.')
    val parts = norm.split(':')
    if (parts.size !in 2..3) return null
    return try {
        when (parts.size) {
            2 -> ((parts[0].toLong() * 60 + parts[1].toDouble()) * 1000.0).toLong()
            else -> ((parts[0].toLong() * 3600 + parts[1].toLong() * 60 + parts[2].toDouble()) * 1000.0).toLong()
        }
    } catch (_: Exception) {
        null
    }
}

private fun splitCueIntoWords(startMs: Long, endMs: Long, rawText: String, out: MutableList<TranscriptWord>) {
    val cleaned = inlineTagRegex.replace(rawText, " ").trim()
    if (cleaned.isEmpty()) return
    val tokens = cleaned.split(whitespaceRegex).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return
    val safeEnd = maxOf(endMs, startMs + tokens.size * 50L)
    val span = safeEnd - startMs
    val totalChars = tokens.sumOf { it.length }.coerceAtLeast(1)
    var cursor = startMs
    var accChars = 0
    for (i in tokens.indices) {
        val wStart = cursor
        accChars += tokens[i].length
        val wEnd = if (i == tokens.lastIndex) safeEnd else startMs + (span * accChars) / totalChars
        out.add(TranscriptWord(wStart, maxOf(wStart, wEnd), tokens[i]))
        cursor = maxOf(wStart, wEnd)
    }
}

fun parseJsonTranscript(json: String): List<TranscriptWord> {
    if (json.isBlank()) return emptyList()
    val segments = JSONObject(json).optJSONArray("segments") ?: return emptyList()
    val out = ArrayList<TranscriptWord>()
    for (i in 0 until segments.length()) {
        val seg = segments.optJSONObject(i) ?: continue
        val words = seg.optJSONArray("words")
        if (words != null && words.length() > 0) {
            for (j in 0 until words.length()) {
                val w = words.optJSONObject(j) ?: continue
                val text = w.optString("word").ifBlank { w.optString("text") }.trim()
                if (text.isEmpty()) continue
                val startSec = if (w.has("startTime")) w.optDouble("startTime", -1.0) else w.optDouble("start", -1.0)
                if (startSec < 0.0) continue
                val endSec = if (w.has("endTime")) w.optDouble("endTime", startSec) else w.optDouble("end", startSec)
                val startMs = (startSec * 1000.0).toLong()
                val endMs = maxOf(startMs, (endSec * 1000.0).toLong())
                out.add(TranscriptWord(startMs, endMs, text))
            }
            continue
        }
        val body = seg.optString("body").ifBlank { seg.optString("text") }
        if (body.isBlank()) continue
        val startSec = if (seg.has("startTime")) seg.optDouble("startTime", -1.0) else seg.optDouble("start", -1.0)
        if (startSec < 0.0) continue
        val nextStart = segments.optJSONObject(i + 1)?.let { next ->
            if (next.has("startTime")) next.optDouble("startTime", -1.0) else next.optDouble("start", -1.0)
        }?.takeIf { it > startSec }
        val endSec = when {
            seg.has("endTime") -> seg.optDouble("endTime", startSec)
            seg.has("end") -> seg.optDouble("end", startSec)
            nextStart != null -> nextStart
            else -> startSec + 2.0
        }
        splitCueIntoWords((startSec * 1000.0).toLong(), (endSec * 1000.0).toLong(), body, out)
    }
    return out
}

fun parseVttTranscript(vtt: String): List<TranscriptWord> = parseCueTranscript(vtt)

fun parseSrtTranscript(srt: String): List<TranscriptWord> = parseCueTranscript(srt)

private fun parseCueTranscript(raw: String): List<TranscriptWord> {
    if (raw.isBlank()) return emptyList()
    val lines = raw.removePrefix("\uFEFF").lineSequence().toList()
    val out = ArrayList<TranscriptWord>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i].trim()
        if (line.startsWith("NOTE") || line.startsWith("STYLE") || line.startsWith("REGION")) {
            i++
            while (i < lines.size && lines[i].isNotBlank()) i++
            i++
            continue
        }
        val match = cueTimingRegex.find(line)
        if (match != null) {
            val startMs = parseCueTimeMs(match.groupValues[1])
            val endMs = parseCueTimeMs(match.groupValues[2])
            i++
            val body = StringBuilder()
            while (i < lines.size && lines[i].isNotBlank()) {
                if (body.isNotEmpty()) body.append(' ')
                body.append(lines[i].trim())
                i++
            }
            if (startMs != null && endMs != null && body.isNotEmpty()) {
                splitCueIntoWords(startMs, endMs, body.toString(), out)
            }
        }
        i++
    }
    return out
}

fun parseTranscript(content: String, type: String? = null): List<TranscriptWord> {
    if (content.isBlank()) return emptyList()
    val mime = type?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    return when {
        mime.contains("json") -> parseJsonTranscript(content)
        mime.contains("vtt") -> parseVttTranscript(content)
        mime.contains("subrip") || mime.contains("srt") -> parseSrtTranscript(content)
        content.trimStart().startsWith("{") -> parseJsonTranscript(content)
        content.trimStart().startsWith("WEBVTT") || content.contains("-->") -> parseCueTranscript(content)
        else -> emptyList()
    }
}

fun detectTranscriptAds(
    transcriptContent: String,
    type: String?,
    actualDurationMs: Long?,
    rssDurationMs: Long?,
    filesDir: File? = null,
    episodeId: String? = null
): TranscriptAdResult {
    val words = parseTranscript(transcriptContent, type)
    if (words.isEmpty()) return TranscriptAdResult(emptyList(), emptyList())
    if (filesDir != null && !episodeId.isNullOrBlank()) {
        writeTranscript(File(filesDir, "episodes/$episodeId/transcript.tsv"), words)
    }
    val daiShifted = actualDurationMs != null && rssDurationMs != null &&
        actualDurationMs > 0L && rssDurationMs > 0L &&
        kotlin.math.abs(actualDurationMs - rssDurationMs) > 5_000L
    val segments = sponsorReads(words).map { scored ->
        val conf = if (daiShifted) minOf(transcriptConfidence(scored.score), TRANSCRIPT_WEAK_CONFIDENCE)
        else transcriptConfidence(scored.score)
        scored.segment to conf
    }
    return TranscriptAdResult(words, segments)
}
