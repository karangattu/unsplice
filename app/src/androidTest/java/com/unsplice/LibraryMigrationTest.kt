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

    private companion object {
        const val TEST_DB = "migration-test"
    }
}
