package com.echomute

import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

/** One feed entry in an OPML subscription list. */
data class OpmlSubscription(val title: String, val feedUrl: String)

private fun xmlEscape(value: String): String = buildString {
    for (ch in value) {
        when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(ch)
        }
    }
}

/** Writes podcasts as a standard OPML 2.0 subscription list, deduplicated by feed URL. */
fun buildOpml(podcasts: List<Podcast>, title: String = "Unsplice subscriptions"): String {
    val seen = HashSet<String>()
    val outlines = podcasts
        .filter { it.feedUrl.isNotBlank() && seen.add(it.feedUrl.trim()) }
        .joinToString("\n") { podcast ->
            val name = xmlEscape(podcast.title.ifBlank { podcast.feedUrl.trim() })
            val url = xmlEscape(podcast.feedUrl.trim())
            "    <outline text=\"$name\" title=\"$name\" type=\"rss\" xmlUrl=\"$url\" />"
        }
    return buildString {
        appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
        appendLine("<opml version=\"2.0\">")
        appendLine("  <head>")
        appendLine("    <title>" + xmlEscape(title) + "</title>")
        appendLine("  </head>")
        appendLine("  <body>")
        if (outlines.isNotEmpty()) appendLine(outlines)
        appendLine("  </body>")
        appendLine("</opml>")
    }
}

/**
 * Reads feed entries from any OPML nesting. Entries without a usable http(s) xmlUrl are ignored,
 * duplicates keep their first title, and malformed XML (or a DOCTYPE) yields an empty list.
 */
fun parseOpml(xml: String): List<OpmlSubscription> {
    if (xml.isBlank()) return emptyList()
    val document = try {
        val factory = DocumentBuilderFactory.newInstance()
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        factory.isExpandEntityReferences = false
        factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    } catch (e: Exception) {
        AppLog.w(TAG, "Could not parse OPML", e)
        return emptyList()
    }
    val seen = HashSet<String>()
    val subscriptions = ArrayList<OpmlSubscription>()
    val outlines = document.getElementsByTagName("outline")
    for (index in 0 until outlines.length) {
        val element = outlines.item(index) as? Element ?: continue
        val feedUrl = element.getAttribute("xmlUrl").trim()
        if (feedUrl.isEmpty() || !httpUrl(feedUrl) || !seen.add(feedUrl)) continue
        val title = element.getAttribute("title").trim()
            .ifEmpty { element.getAttribute("text").trim() }
            .ifEmpty { feedUrl }
        subscriptions.add(OpmlSubscription(title, feedUrl))
    }
    return subscriptions
}

private const val TAG = "Opml"
