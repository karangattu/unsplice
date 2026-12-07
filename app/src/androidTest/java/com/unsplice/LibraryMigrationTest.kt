package com.unsplice

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs every committed Room migration against the schema that was current before it.
 * The schema JSON files live in app/schemas and are exported by KSP on each build.
 */
@RunWith(AndroidJUnit4::class)
class LibraryMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LibraryDatabase::class.java)

    @Test
    fun migrate9To10CreatesFeedbackTable() {
        helper.createDatabase(TEST_DB, 9).close()
        helper.runMigrationsAndValidate(TEST_DB, 10, true, LibraryDatabase.MIGRATION_9_10).use { db ->
            db.execSQL(
                "INSERT INTO segment_feedback (episodeId, source, startMs, endMs, action, createdAt) " +
                    "VALUES ('episode', 'repeat', 0, 1000, 'kept', 0)"
            )
            db.query("SELECT COUNT(*) FROM segment_feedback").use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun migrate10To11CreatesLearnedAdsTable() {
        helper.createDatabase(TEST_DB_10_11, 10).close()
        helper.runMigrationsAndValidate(TEST_DB_10_11, 11, true, LibraryDatabase.MIGRATION_10_11).use { db ->
            db.execSQL(
                "INSERT INTO learned_ads (sourceEpisodeId, startMs, endMs, fingerprints, createdAt) " +
                    "VALUES ('episode', 0, 1000, x'0000000000000000', 0)"
            )
            db.query("SELECT COUNT(*) FROM learned_ads").use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    private companion object {
        const val TEST_DB = "migration-test"
        const val TEST_DB_10_11 = "migration-test-10-11"
    }
}
