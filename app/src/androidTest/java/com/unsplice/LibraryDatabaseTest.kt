package com.unsplice

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryDatabaseTest {
    @Test fun updatingMakesPreviouslyUnverifiedDetectionsManual() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "detector-migration-test.db"
        context.deleteDatabase(name)
        try {
            val legacy = listOf("splice" to 0.75f, "acoustic" to 0.55f, "transcript" to 0.7f,
                "marker" to 0.7f, "chapter" to 0.7f, "marker" to 0.9f, "chapter" to 0.85f, "repeat" to 0.6f)
            // Version 8 changes the saved data only; version 7 has the same schema.
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
                createVersionEightSchema(db)
                db.execSQL("INSERT INTO podcasts (id, title, feedUrl, autoSkip) VALUES ('p', 'Show', 'https://example.com/feed', 1)")
                db.execSQL("INSERT INTO episodes (id, podcastId, title, audioUrl, status, positionMs) VALUES ('e', 'p', 'One', 'https://example.com/one.mp3', 'NOT_DOWNLOADED', 90000)")
                legacy.forEachIndexed { index, (source, confidence) ->
                    val start = index * 30_000L
                    db.execSQL(
                        "INSERT INTO ad_segments (episodeId, startMs, endMs, source, confidence) VALUES ('e', ?, ?, ?, ?)",
                        arrayOf<Any>(start, start + 25_000L, source, confidence)
                    )
                }
                db.version = 7
            }
            val db = LibraryDatabase.open(context, name)
            try {
                val dao = db.library()
                val segments = dao.segments("e")
                assertEquals(legacy.map { it.first }, segments.map { it.source })
                assertTrue(segments.take(5).all { it.confidence < AUTO_SKIP_CONFIDENCE })
                assertEquals(legacy.drop(5).map { it.second }, segments.drop(5).map { it.confidence })
                assertEquals(90_000L, dao.episode("e")?.positionMs)
            } finally { db.close() }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun persistsEpisodesAndSegmentsForTheirPodcast() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, LibraryDatabase::class.java).build()
        try {
            val dao = db.library()
            dao.savePodcast(Podcast("p", "Show", "https://example.com/feed", false))
            dao.saveEpisode(Episode("e", "p", "One", "https://example.com/one.mp3"))
            dao.saveSegments(listOf(AdSegment(episodeId = "e", startMs = 200000, endMs = 220000)))
            assertEquals("One", dao.episode("e")?.title)
            assertEquals(220000L, dao.segments("e").single().endMs)
            assertEquals(220000L, dao.observePodcastSegments("p").first().single().endMs)
            assertTrue(dao.episodesForPodcast("other").isEmpty())
            dao.deleteEpisode("e")
            assertNull(dao.episode("e"))
            assertTrue(dao.segments("e").isEmpty())
            dao.deletePodcast("p")
            assertNull(dao.podcast("p"))
        } finally { db.close() }
    }

    @Test fun playbackCleanupDoesNotRestoreAnEpisodeFromADeletedPodcast() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val filesDir = kotlin.io.path.createTempDirectory(context.cacheDir.toPath()).toFile()
        val db = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build()
        try {
            val dao = db.library()
            val episode = Episode("e", "p", "One", "https://example.com/one.mp3")
            dao.savePodcast(Podcast("p", "Show", "https://example.com/feed"))
            dao.saveEpisode(episode)
            dao.deletePodcast("p")

            finishEpisodeAndCleanup(dao, filesDir, episode, autoDeleteEnabled = true)

            assertNull(dao.episode(episode.id))
        } finally {
            db.close()
            filesDir.deleteRecursively()
        }
    }

    @Test fun listsEpisodesNewestFirst() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, LibraryDatabase::class.java).build()
        try {
            val dao = db.library()
            dao.savePodcast(Podcast("p", "Show", "https://example.com/feed"))
            // Saved in feed order (newest first); the two undated ones come from before dates were stored.
            dao.saveEpisode(Episode("undated-new", "p", "Undated new", "https://example.com/a.mp3"))
            dao.saveEpisode(Episode("undated-old", "p", "Undated old", "https://example.com/b.mp3"))
            dao.saveEpisode(Episode("old", "p", "Old", "https://example.com/c.mp3", publishedAt = 1_000))
            dao.saveEpisode(Episode("new", "p", "New", "https://example.com/d.mp3", publishedAt = 2_000))
            assertEquals(listOf("new", "old", "undated-new", "undated-old"), dao.observeEpisodes("p").first().map { it.id })
        } finally { db.close() }
    }
    @Test fun largeEpisodeQuerySurvivesDeletesDuringCollection() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "large-library-test.db"
        context.deleteDatabase(name)
        val db = LibraryDatabase.open(context, name)
        try {
            val dao = db.library()
            val description = "x".repeat(5_000)
            db.openHelper.writableDatabase.apply {
                beginTransaction()
                try {
                    execSQL("INSERT INTO podcasts (id, title, feedUrl, autoSkip) VALUES ('p', 'Show', 'https://example.com/feed', 1)")
                    repeat(800) { index ->
                        execSQL(
                            "INSERT INTO episodes (id, podcastId, title, audioUrl, status, description, publishedAt) VALUES (?, 'p', ?, ?, 'NOT_DOWNLOADED', ?, ?)",
                            arrayOf<Any>("e-$index", "Episode $index", "https://example.com/$index.mp3", description, index.toLong())
                        )
                    }
                    setTransactionSuccessful()
                } finally {
                    endTransaction()
                }
            }
            val failure = AtomicReference<Throwable?>()
            val collector = launch(Dispatchers.IO) {
                try {
                    dao.observeAllEpisodes().collect { }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    failure.set(t)
                }
            }
            try {
                repeat(40) { index ->
                    dao.deleteEpisode("e-$index")
                    delay(1)
                }
            } finally {
                collector.cancelAndJoin()
            }
            assertNull("Large episode query failed during deletes: ${failure.get()}", failure.get())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun archivesAndRestoresPlayedEpisodes() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, LibraryDatabase::class.java).build()
        try {
            val dao = db.library()
            dao.savePodcast(Podcast("p", "Show", "https://example.com/feed"))
            dao.saveEpisode(Episode("e", "p", "Played", "https://example.com/e.mp3", finished = true))
            dao.setArchived("e", true)
            val archived = dao.episode("e")!!
            assertTrue(archived.archived)
            assertTrue(archived.finished)
            dao.setArchived("e", false)
            assertFalse(dao.episode("e")!!.archived)
            assertTrue(dao.episode("e")!!.finished)
            dao.saveEpisode(Episode("played", "p", "Played too", "https://example.com/played.mp3", finished = true))
            dao.archivePlayedEpisodes("p")
            assertTrue(dao.episode("played")!!.archived)
        } finally { db.close() }
    }

    @Test fun migratesVersionEightDatabaseWithUnarchivedEpisodes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "archive-migration-test.db"
        context.deleteDatabase(name)
        try {
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
                createVersionEightSchema(db)
                db.execSQL("INSERT INTO podcasts (id, title, feedUrl, autoSkip) VALUES ('p', 'Show', 'https://example.com/feed', 1)")
                db.execSQL("INSERT INTO episodes (id, podcastId, title, audioUrl, status) VALUES ('e', 'p', 'One', 'https://example.com/one.mp3', 'NOT_DOWNLOADED')")
                db.version = 8
            }
            val db = LibraryDatabase.open(context, name)
            try {
                val episode = db.library().episode("e")!!
                assertFalse(episode.archived)
                assertEquals("One", episode.title)
            } finally { db.close() }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun migratesVersionNineDatabaseAddingSegmentFeedback() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-9-10.db"
        context.deleteDatabase(name)
        try {
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
                db.execSQL("CREATE TABLE `podcasts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `feedUrl` TEXT NOT NULL, `autoSkip` INTEGER NOT NULL, `artworkUrl` TEXT, `skipIntroSec` INTEGER NOT NULL DEFAULT 0, `skipOutroSec` INTEGER NOT NULL DEFAULT 0, `customSpeed` REAL, `trimSilence` INTEGER, `voiceBoost` INTEGER, `autoDownload` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE `episodes` (`id` TEXT NOT NULL, `podcastId` TEXT NOT NULL, `title` TEXT NOT NULL, `audioUrl` TEXT NOT NULL, `localPath` TEXT, `fingerprintPath` TEXT, `status` TEXT NOT NULL, `error` TEXT, `chaptersUrl` TEXT, `publishedAt` INTEGER, `positionMs` INTEGER NOT NULL DEFAULT 0, `finished` INTEGER NOT NULL DEFAULT 0, `durationMs` INTEGER, `description` TEXT, `starred` INTEGER NOT NULL DEFAULT 0, `transcriptUrl` TEXT, `transcriptType` TEXT, `rssDurationMs` INTEGER, `pscChaptersJson` TEXT, `archived` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`), FOREIGN KEY(`podcastId`) REFERENCES `podcasts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX `index_episodes_podcastId` ON `episodes` (`podcastId`)")
                db.execSQL("CREATE TABLE `ad_segments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `episodeId` TEXT NOT NULL, `startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, `source` TEXT NOT NULL DEFAULT 'repeat', `confidence` REAL NOT NULL DEFAULT 0.6, FOREIGN KEY(`episodeId`) REFERENCES `episodes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX `index_ad_segments_episodeId` ON `ad_segments` (`episodeId`)")
                db.version = 9
            }
            val db = LibraryDatabase.open(context, name)
            try {
                db.library().saveFeedback(SegmentFeedback(episodeId = "e", source = "repeat", startMs = 1, endMs = 2, action = "kept"))
                db.library().saveFeedback(SegmentFeedback(episodeId = "e", source = "repeat", startMs = 3, endMs = 4, action = "flagged"))
                val rows = db.library().feedbackCounts().associate { (it.source + "/" + it.action) to it.count }
                assertEquals(1, rows["repeat/kept"])
                assertEquals(1, rows["repeat/flagged"])
            } finally { db.close() }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun migratesVersionOneDatabaseKeepingSegments() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-test.db"
        context.deleteDatabase(name)
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            db.execSQL("CREATE TABLE `podcasts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `feedUrl` TEXT NOT NULL, `autoSkip` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE `episodes` (`id` TEXT NOT NULL, `podcastId` TEXT NOT NULL, `title` TEXT NOT NULL, `audioUrl` TEXT NOT NULL, `localPath` TEXT, `fingerprintPath` TEXT, `status` TEXT NOT NULL, `error` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`podcastId`) REFERENCES `podcasts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE INDEX `index_episodes_podcastId` ON `episodes` (`podcastId`)")
            db.execSQL("CREATE TABLE `ad_segments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `episodeId` TEXT NOT NULL, `startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, FOREIGN KEY(`episodeId`) REFERENCES `episodes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE INDEX `index_ad_segments_episodeId` ON `ad_segments` (`episodeId`)")
            db.execSQL("INSERT INTO podcasts VALUES ('p', 'Show', 'https://example.com/feed', 1)")
            db.execSQL("INSERT INTO episodes VALUES ('e', 'p', 'One', 'https://example.com/one.mp3', NULL, NULL, 'READY', NULL)")
            db.execSQL("INSERT INTO ad_segments (episodeId, startMs, endMs) VALUES ('e', 200000, 220000)")
            db.version = 1
        }
        val db = LibraryDatabase.open(context, name)
        try {
            val segment = db.library().segments("e").single()
            assertEquals("repeat", segment.source)
            assertEquals(0.6f, segment.confidence, 0.0001f)
            assertNull(db.library().episode("e")?.chaptersUrl)
            assertNull(db.library().episode("e")?.publishedAt)
            assertNull(db.library().episode("e")?.transcriptUrl)
            assertNull(db.library().episode("e")?.transcriptType)
            assertNull(db.library().episode("e")?.rssDurationMs)
            assertNull(db.library().episode("e")?.pscChaptersJson)
            assertNull(db.library().podcast("p")?.artworkUrl)
            assertEquals(0L, db.library().episode("e")?.positionMs)
            assertEquals(false, db.library().episode("e")?.finished)
            db.library().savePosition("e", 90_000, 600_000)
            assertEquals(90_000L, db.library().episode("e")?.positionMs)
            db.library().markFinished("e")
            assertEquals(true, db.library().episode("e")?.finished)
            assertEquals(0L, db.library().episode("e")?.positionMs)
            db.library().setStarred("e", true)
            assertEquals(true, db.library().episode("e")?.starred)
        } finally { db.close(); context.deleteDatabase(name) }
    }

    @Test fun migratesVersionThreePodcastWithoutLosingItsSettings() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "artwork-migration-test.db"
        context.deleteDatabase(name)
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            db.execSQL("CREATE TABLE `podcasts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `feedUrl` TEXT NOT NULL, `autoSkip` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE `episodes` (`id` TEXT NOT NULL, `podcastId` TEXT NOT NULL, `title` TEXT NOT NULL, `audioUrl` TEXT NOT NULL, `localPath` TEXT, `fingerprintPath` TEXT, `status` TEXT NOT NULL, `error` TEXT, `chaptersUrl` TEXT, `publishedAt` INTEGER, PRIMARY KEY(`id`), FOREIGN KEY(`podcastId`) REFERENCES `podcasts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE INDEX `index_episodes_podcastId` ON `episodes` (`podcastId`)")
            db.execSQL("CREATE TABLE `ad_segments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `episodeId` TEXT NOT NULL, `startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, `source` TEXT NOT NULL DEFAULT 'repeat', `confidence` REAL NOT NULL DEFAULT 0.6, FOREIGN KEY(`episodeId`) REFERENCES `episodes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE INDEX `index_ad_segments_episodeId` ON `ad_segments` (`episodeId`)")
            db.execSQL("INSERT INTO podcasts VALUES ('p', 'Show', 'https://example.com/feed', 0)")
            db.execSQL("INSERT INTO episodes VALUES ('e', 'p', 'One', 'https://example.com/one.mp3', '/saved.mp3', NULL, 'READY', NULL, NULL, 123)")
            db.version = 3
        }
        val db = LibraryDatabase.open(context, name)
        try {
            assertEquals(false, db.library().podcast("p")?.autoSkip)
            assertNull(db.library().podcast("p")?.artworkUrl)
            assertEquals("/saved.mp3", db.library().episode("e")?.localPath)
            assertNull(db.library().episode("e")?.transcriptUrl)
            assertNull(db.library().episode("e")?.rssDurationMs)
            assertNull(db.library().episode("e")?.pscChaptersJson)
            db.library().setArtworkIfMissing("p", "https://example.com/cover.jpg")
            assertEquals("https://example.com/cover.jpg", db.library().podcast("p")?.artworkUrl)
        } finally { db.close(); context.deleteDatabase(name) }
    }

    private fun createVersionEightSchema(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE `podcasts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `feedUrl` TEXT NOT NULL, `autoSkip` INTEGER NOT NULL, `artworkUrl` TEXT, `skipIntroSec` INTEGER NOT NULL DEFAULT 0, `skipOutroSec` INTEGER NOT NULL DEFAULT 0, `customSpeed` REAL, `trimSilence` INTEGER, `voiceBoost` INTEGER, `autoDownload` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE `episodes` (`id` TEXT NOT NULL, `podcastId` TEXT NOT NULL, `title` TEXT NOT NULL, `audioUrl` TEXT NOT NULL, `localPath` TEXT, `fingerprintPath` TEXT, `status` TEXT NOT NULL, `error` TEXT, `chaptersUrl` TEXT, `publishedAt` INTEGER, `positionMs` INTEGER NOT NULL DEFAULT 0, `finished` INTEGER NOT NULL DEFAULT 0, `durationMs` INTEGER, `description` TEXT, `starred` INTEGER NOT NULL DEFAULT 0, `transcriptUrl` TEXT, `transcriptType` TEXT, `rssDurationMs` INTEGER, `pscChaptersJson` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`podcastId`) REFERENCES `podcasts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX `index_episodes_podcastId` ON `episodes` (`podcastId`)")
        db.execSQL("CREATE TABLE `ad_segments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `episodeId` TEXT NOT NULL, `startMs` INTEGER NOT NULL, `endMs` INTEGER NOT NULL, `source` TEXT NOT NULL DEFAULT 'repeat', `confidence` REAL NOT NULL DEFAULT 0.6, FOREIGN KEY(`episodeId`) REFERENCES `episodes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX `index_ad_segments_episodeId` ON `ad_segments` (`episodeId`)")
    }
}
