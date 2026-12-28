package com.unsplice

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Segments at or above this confidence are skipped automatically; the rest only get a "Skip ad" button. */
const val AUTO_SKIP_CONFIDENCE = 0.5f

@Entity(tableName = "podcasts")
data class Podcast(
    @PrimaryKey val id: String,
    val title: String,
    val feedUrl: String,
    val autoSkip: Boolean = true,
    val artworkUrl: String? = null,
    @ColumnInfo(defaultValue = "0") val skipIntroSec: Int = 0,
    @ColumnInfo(defaultValue = "0") val skipOutroSec: Int = 0,
    val customSpeed: Float? = null,
    val trimSilence: Boolean? = null,
    val voiceBoost: Boolean? = null,
    @ColumnInfo(defaultValue = "0") val autoDownload: Boolean = false
)

@Entity(tableName = "episodes", indices = [Index("podcastId")], foreignKeys = [ForeignKey(entity = Podcast::class, parentColumns = ["id"], childColumns = ["podcastId"], onDelete = ForeignKey.CASCADE)])
data class Episode(
    @PrimaryKey val id: String,
    val podcastId: String,
    val title: String,
    val audioUrl: String,
    val localPath: String? = null,
    val fingerprintPath: String? = null,
    val status: String = "NOT_DOWNLOADED",
    val error: String? = null,
    val chaptersUrl: String? = null,
    val publishedAt: Long? = null,
    /** Where playback left off, so the episode resumes from here. 0 once finished. */
    @ColumnInfo(defaultValue = "0") val positionMs: Long = 0,
    @ColumnInfo(defaultValue = "0") val finished: Boolean = false,
    val durationMs: Long? = null,
    val description: String? = null,
    @ColumnInfo(defaultValue = "0") val starred: Boolean = false,
    val transcriptUrl: String? = null,
    val transcriptType: String? = null,
    val rssDurationMs: Long? = null,
    val pscChaptersJson: String? = null,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false
)

/** An episode whose audio has been downloaded. */
data class EpisodeFile(val id: String, val localPath: String)

@Entity(tableName = "ad_segments", indices = [Index("episodeId")], foreignKeys = [ForeignKey(entity = Episode::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)])
data class AdSegment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val episodeId: String,
    val startMs: Long,
    val endMs: Long,
    /** How the segment was found: "repeat" (audio fingerprint match) or "chapter" (publisher chapter marker). */
    @ColumnInfo(defaultValue = "'repeat'") val source: String = "repeat",
    @ColumnInfo(defaultValue = "0.6") val confidence: Float = 0.6f
)

/**
 * What the listener decided about a detected segment, kept forever for local calibration:
 * "kept" and "undone" say the detector was too eager, "flagged" says it missed an ad.
 */
@Entity(tableName = "segment_feedback")
data class SegmentFeedback(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val episodeId: String,
    val source: String,
    val startMs: Long,
    val endMs: Long,
    val action: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * An ad the listener confirmed, kept as fingerprints so the same audio is recognized in later
 * episodes even after the source download is deleted.
 */
@Entity(tableName = "learned_ads")
data class LearnedAd(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceEpisodeId: String,
    val startMs: Long,
    val endMs: Long,
    val fingerprints: ByteArray,
    val createdAt: Long = System.currentTimeMillis()
)

/** One row of the per-source feedback tally used to calibrate confidence, scoped to a podcast. */
data class SourceActionCount(val source: String, val action: String, val count: Int, val podcastId: String? = null)

@Dao
interface LibraryDao {
    @Upsert suspend fun savePodcast(podcast: Podcast)
    @Query("UPDATE podcasts SET artworkUrl = :url WHERE id = :id AND artworkUrl IS NULL") suspend fun setArtworkIfMissing(id: String, url: String)
    @Upsert suspend fun saveEpisode(episode: Episode)

    @Transaction
    suspend fun saveProcessedEpisode(episode: Episode) {
        val existing = episode(episode.id) ?: return
        saveEpisode(episode.copy(archived = existing.archived))
    }
    @Insert suspend fun saveSegments(segments: List<AdSegment>)
    @Insert suspend fun saveFeedback(feedback: SegmentFeedback)
    @Insert suspend fun saveLearnedAd(ad: LearnedAd)
    @Query("SELECT * FROM learned_ads ORDER BY id") suspend fun learnedAds(): List<LearnedAd>
    @Query("DELETE FROM learned_ads") suspend fun clearLearnedAds()
    @Query(
        """SELECT sf.source AS source, sf.`action` AS `action`, COUNT(*) AS count, e.podcastId AS podcastId
           FROM segment_feedback sf LEFT JOIN episodes e ON e.id = sf.episodeId
           GROUP BY e.podcastId, sf.source, sf.`action`"""
    ) suspend fun feedbackCounts(): List<SourceActionCount>

    @Transaction
    suspend fun saveNewSegments(episodeId: String, candidates: List<AdSegment>) {
        val existing = segments(episodeId).toMutableList()
        val fresh = ArrayList<AdSegment>(candidates.size)
        // Preserve detector priority within each confidence tier.
        for (candidate in candidates.sortedByDescending { it.confidence >= AUTO_SKIP_CONFIDENCE }) {
            val confirmed = candidate.confidence >= AUTO_SKIP_CONFIDENCE
            fun overlaps(other: AdSegment) = other.startMs < candidate.endMs && candidate.startMs < other.endMs
            if (fresh.any(::overlaps) || existing.any { overlaps(it) && (!confirmed || it.confidence >= AUTO_SKIP_CONFIDENCE) }) {
                continue
            }
            if (confirmed) {
                val iterator = existing.iterator()
                while (iterator.hasNext()) {
                    val other = iterator.next()
                    if (overlaps(other)) {
                        deleteSegment(other.id)
                        iterator.remove()
                    }
                }
            }
            fresh.add(candidate)
        }
        if (fresh.isNotEmpty()) saveSegments(fresh)
    }
    @Query("SELECT * FROM podcasts ORDER BY title") fun observePodcasts(): Flow<List<Podcast>>
    @Query("SELECT * FROM podcasts WHERE id = :id") suspend fun podcast(id: String): Podcast?
    // Newest first. Episodes saved before publish dates were stored fall back to feed order, which is newest first.
    // Large episode lists span several CursorWindows, so read them in a transaction. Otherwise a
    // delete (such as unsubscribing a podcast) that lands between window fills changes the row
    // count mid-read and crashes with "Couldn't read row ... from CursorWindow".
    @Transaction
    @Query("SELECT * FROM episodes WHERE podcastId = :id ORDER BY publishedAt IS NULL, publishedAt DESC, rowid ASC") fun observeEpisodes(id: String): Flow<List<Episode>>
    @Transaction
    @Query("SELECT * FROM episodes ORDER BY publishedAt IS NULL, publishedAt DESC, rowid ASC") fun observeAllEpisodes(): Flow<List<Episode>>
    @Transaction
    @Query("SELECT * FROM episodes WHERE podcastId = :id") suspend fun episodesForPodcast(id: String): List<Episode>
    @Query("SELECT * FROM episodes WHERE fingerprintPath IS NOT NULL") suspend fun episodesWithFingerprints(): List<Episode>
    @Query("SELECT id, localPath FROM episodes WHERE localPath IS NOT NULL") fun observeDownloads(): Flow<List<EpisodeFile>>
    @Query("UPDATE episodes SET positionMs = :positionMs, durationMs = :durationMs, finished = 0 WHERE id = :id") suspend fun savePosition(id: String, positionMs: Long, durationMs: Long?)
    @Query("UPDATE episodes SET positionMs = 0, finished = 1 WHERE id = :id") suspend fun markFinished(id: String)
    @Query("UPDATE episodes SET positionMs = 0, finished = :finished WHERE id = :id") suspend fun setFinished(id: String, finished: Boolean)
    @Query("UPDATE episodes SET starred = :starred WHERE id = :id") suspend fun setStarred(id: String, starred: Boolean)
    @Query("UPDATE episodes SET archived = :archived WHERE id = :id") suspend fun setArchived(id: String, archived: Boolean)
    @Transaction
    suspend fun archivePlayedEpisodes(podcastId: String) {
        for (episode in episodesForPodcast(podcastId)) {
            if (episode.finished) setArchived(episode.id, true)
        }
    }
    @Query("SELECT * FROM episodes WHERE id = :id") suspend fun episode(id: String): Episode?
    @Query("SELECT * FROM ad_segments WHERE episodeId = :id ORDER BY startMs") suspend fun segments(id: String): List<AdSegment>
    @Query("SELECT p.autoSkip FROM podcasts p JOIN episodes e ON e.podcastId = p.id WHERE e.id = :episodeId") fun observeAutoSkip(episodeId: String): Flow<Boolean?>
    @Query("SELECT * FROM ad_segments WHERE episodeId = :id ORDER BY startMs") fun observeSegments(id: String): Flow<List<AdSegment>>
    @Transaction
    @Query("SELECT s.* FROM ad_segments s JOIN episodes e ON e.id = s.episodeId WHERE e.podcastId = :podcastId ORDER BY s.startMs") fun observePodcastSegments(podcastId: String): Flow<List<AdSegment>>
    @Query("DELETE FROM ad_segments WHERE episodeId = :id") suspend fun deleteSegments(id: String)
    @Query("DELETE FROM ad_segments WHERE id = :id") suspend fun deleteSegment(id: Long)
    @Query("DELETE FROM podcasts WHERE id = :id") suspend fun deletePodcast(id: String)
    @Query("DELETE FROM episodes WHERE id = :id") suspend fun deleteEpisode(id: String)
}

@Database(entities = [Podcast::class, Episode::class, AdSegment::class, SegmentFeedback::class, LearnedAd::class], version = 11, exportSchema = true)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ad_segments ADD COLUMN source TEXT NOT NULL DEFAULT 'repeat'")
                db.execSQL("ALTER TABLE ad_segments ADD COLUMN confidence REAL NOT NULL DEFAULT 0.6")
                db.execSQL("ALTER TABLE episodes ADD COLUMN chaptersUrl TEXT")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN publishedAt INTEGER")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE podcasts ADD COLUMN artworkUrl TEXT")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN positionMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE episodes ADD COLUMN finished INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE episodes ADD COLUMN durationMs INTEGER")
            }
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE podcasts ADD COLUMN skipIntroSec INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE podcasts ADD COLUMN skipOutroSec INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE podcasts ADD COLUMN customSpeed REAL")
                db.execSQL("ALTER TABLE podcasts ADD COLUMN trimSilence INTEGER")
                db.execSQL("ALTER TABLE podcasts ADD COLUMN voiceBoost INTEGER")
                db.execSQL("ALTER TABLE podcasts ADD COLUMN autoDownload INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE episodes ADD COLUMN description TEXT")
                db.execSQL("ALTER TABLE episodes ADD COLUMN starred INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN transcriptUrl TEXT")
                db.execSQL("ALTER TABLE episodes ADD COLUMN transcriptType TEXT")
                db.execSQL("ALTER TABLE episodes ADD COLUMN rssDurationMs INTEGER")
                db.execSQL("ALTER TABLE episodes ADD COLUMN pscChaptersJson TEXT")
            }
        }
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Version 7 did not record why a 0.7 chapter or marker was promoted.
                db.execSQL(
                    """UPDATE ad_segments SET confidence = ?
                       WHERE confidence >= 0.5 AND (source IN ('splice', 'acoustic', 'transcript')
                          OR (source IN ('chapter', 'marker') AND confidence = ?))""",
                    arrayOf(0.45f, 0.70f)
                )
            }
        }
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `segment_feedback` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `episodeId` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `startMs` INTEGER NOT NULL,
                        `endMs` INTEGER NOT NULL,
                        `action` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL)"""
                )
            }
        }

        internal fun open(context: Context, name: String): LibraryDatabase =
            Room.databaseBuilder(context.applicationContext, LibraryDatabase::class.java, name)
                .addMigrations(
                    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
                    MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11
                )
                .build()

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS `learned_ads` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sourceEpisodeId` TEXT NOT NULL,
                        `startMs` INTEGER NOT NULL,
                        `endMs` INTEGER NOT NULL,
                        `fingerprints` BLOB NOT NULL,
                        `createdAt` INTEGER NOT NULL)"""
                )
            }
        }
        @Volatile private var instance: LibraryDatabase? = null
        fun get(context: Context): LibraryDatabase = instance ?: synchronized(this) {
            instance ?: open(context, "unsplice.db").also { instance = it }
        }
    }
}
