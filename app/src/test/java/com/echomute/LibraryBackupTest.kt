package com.echomute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryBackupTest {
    private val podcast = Podcast("p1", "Example Show", "https://example.com/feed.xml")
    private val other = Podcast("p2", "Other Show", "https://example.com/other.xml")

    @Test fun backupRoundTripsOnlyEpisodesWithState() {
        val episodes = listOf(
            Episode("e1", "p1", "Episode One", "https://example.com/1.mp3", positionMs = 42_000L, durationMs = 120_000L),
            Episode("e2", "p1", "Episode Two", "https://example.com/2.mp3", finished = true, starred = true),
            Episode("e3", "p1", "Untouched", "https://example.com/3.mp3"),
            Episode("e4", "p2", "Archived", "https://example.com/4.mp3", archived = true)
        )
        val backup = parseLibraryBackup(buildLibraryBackup(listOf(podcast, other), episodes, exportedAt = 123L))
        assertNotNull(backup)
        assertEquals(123L, backup!!.exportedAt)
        assertEquals(listOf("Example Show", "Other Show"), backup.podcasts.map { it.title })
        assertEquals(listOf("Episode One", "Episode Two", "Archived"), backup.episodes.map { it.title })
        assertEquals(42_000L, backup.episodes[0].positionMs)
        assertEquals(true, backup.episodes[1].finished)
        assertEquals(true, backup.episodes[1].starred)
    }

    @Test fun malformedOrUnknownBackupsAreRejected() {
        assertNull(parseLibraryBackup("not json"))
        assertNull(parseLibraryBackup("""{"version":99,"podcasts":[],"episodes":[]}"""))
        assertNull(parseLibraryBackup("""{"podcasts":[]}"""))
    }

    @Test fun matchingPrefersAudioUrlThenTitleWithinTheSamePodcast() {
        val backup = LibraryBackup(
            exportedAt = 0L,
            podcasts = listOf(BackupPodcast("Example Show", podcast.feedUrl, true, null)),
            episodes = listOf(
                BackupEpisode(podcast.feedUrl, "https://example.com/1-renamed.mp3", "Old title", 10_000L, false, true, false, null),
                BackupEpisode(podcast.feedUrl, "https://example.com/missing.mp3", "Episode Two", 20_000L, false, false, false, 90_000L),
                BackupEpisode("https://example.com/unknown.xml", "https://example.com/3.mp3", "Episode Three", 30_000L, false, false, false, null)
            )
        )
        val current = listOf(
            Episode("e1", "p1", "New title", "https://example.com/1-renamed.mp3"),
            Episode("e2", "p1", "Episode Two", "https://example.com/2-new.mp3"),
            Episode("e3", "p1", "Episode Three", "https://example.com/3.mp3"),
            Episode("e4", "p2", "Episode Two", "https://example.com/other.mp3", positionMs = 1L)
        )
        val restored = matchBackupEpisodes(backup, listOf(podcast, other), current).associateBy { it.id }
        assertEquals(setOf("e1", "e2"), restored.keys)
        assertEquals(10_000L, restored["e1"]!!.positionMs)
        assertEquals(true, restored["e1"]!!.starred)
        assertEquals(20_000L, restored["e2"]!!.positionMs)
        assertEquals(90_000L, restored["e2"]!!.durationMs)
        assertEquals(1L, current.single { it.id == "e4" }.positionMs)
    }
}
