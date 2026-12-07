package com.unsplice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpmlTest {
    @Test fun exportIsValidOpmlAndRoundTrips() {
        val podcasts = listOf(
            Podcast("p1", "Tech & Talk", "https://example.com/tech.xml"),
            Podcast("p2", "Deep Work", "https://example.com/deep.xml")
        )
        val opml = buildOpml(podcasts)
        assertTrue(opml.startsWith("<?xml"))
        assertTrue(opml.contains("Tech &amp; Talk"))
        assertEquals(
            listOf(
                OpmlSubscription("Tech & Talk", "https://example.com/tech.xml"),
                OpmlSubscription("Deep Work", "https://example.com/deep.xml")
            ),
            parseOpml(opml)
        )
    }

    @Test fun exportDeduplicatesAndSkipsBlankFeeds() {
        val opml = buildOpml(
            listOf(
                Podcast("p1", "Show", "https://example.com/feed.xml"),
                Podcast("p2", "Duplicate", "https://example.com/feed.xml"),
                Podcast("p3", "No feed", "   ")
            )
        )
        assertEquals(1, parseOpml(opml).size)
    }

    @Test fun importReadsNestedOutlinesAndFallsBackToTextAttribute() {
        val xml = """
            <?xml version="1.0"?>
            <opml version="2.0"><body>
              <outline text="Group">
                <outline text="Nested Show" xmlUrl="https://example.com/nested.xml" />
                <outline title="Titled Show" xmlUrl="https://example.com/titled.xml" />
                <outline text="No feed" />
                <outline text="Bad scheme" xmlUrl="ftp://example.com/feed.xml" />
                <outline text="Duplicate" xmlUrl="https://example.com/nested.xml" />
              </outline>
            </body></opml>
        """.trimIndent()
        assertEquals(
            listOf(
                OpmlSubscription("Nested Show", "https://example.com/nested.xml"),
                OpmlSubscription("Titled Show", "https://example.com/titled.xml")
            ),
            parseOpml(xml)
        )
    }

    @Test fun importRejectsMalformedXmlAndDoctypes() {
        assertEquals(emptyList<OpmlSubscription>(), parseOpml(""))
        assertEquals(emptyList<OpmlSubscription>(), parseOpml("<opml><body>"))
        val xxe = """
            <?xml version="1.0"?>
            <!DOCTYPE opml [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <opml><body><outline text="&xxe;" xmlUrl="https://example.com/feed.xml" /></body></opml>
        """.trimIndent()
        assertEquals(emptyList<OpmlSubscription>(), parseOpml(xxe))
    }

    @Test fun titlesAreEscapedOnExport() {
        val opml = buildOpml(listOf(Podcast("p1", "Quotes \" and 'apostrophes' <tags>", "https://example.com/a.xml?x=1&y=2")))
        val parsed = parseOpml(opml).single()
        assertEquals("Quotes \" and 'apostrophes' <tags>", parsed.title)
        assertEquals("https://example.com/a.xml?x=1&y=2", parsed.feedUrl)
    }
}
