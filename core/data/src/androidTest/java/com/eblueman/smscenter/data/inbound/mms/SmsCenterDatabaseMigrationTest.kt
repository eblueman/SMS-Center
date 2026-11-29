package com.eblueman.smscenter.data.inbound.mms

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.eblueman.smscenter.data.send.SmsCenterDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsCenterDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SmsCenterDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrationOneToTwoAddsJournalAndPreservesMultipartSmsRows() {
        val database = helper.createDatabase(TEST_DATABASE_NAME, 1)
        database.execSQL(
            "INSERT INTO multipart_send_operations " +
                "(operation_id, subscription_id, status, created_at_epoch_millis, updated_at_epoch_millis) " +
                "VALUES ('legacy-send', 4, 'QUEUED', 1000, 1000)"
        )
        database.execSQL(
            "INSERT INTO multipart_send_parts " +
                "(operation_id, part_index, status, failure_code) " +
                "VALUES ('legacy-send', 0, 'PENDING', NULL)"
        )

        SmsCenterDatabase.MIGRATION_1_2.migrate(database)

        database.query(
            "SELECT operation_id, subscription_id, status " +
                "FROM multipart_send_operations WHERE operation_id = 'legacy-send'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("legacy-send", cursor.getString(0))
            assertEquals(4, cursor.getInt(1))
            assertEquals("QUEUED", cursor.getString(2))
        }
        database.query(
            "SELECT operation_id, part_index, status " +
                "FROM multipart_send_parts WHERE operation_id = 'legacy-send'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("legacy-send", cursor.getString(0))
            assertEquals(0, cursor.getInt(1))
            assertEquals("PENDING", cursor.getString(2))
        }
        database.query(
            "SELECT COUNT(*) FROM sqlite_master " +
                "WHERE type = 'table' AND name = 'inbound_mms_operations'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
        database.query(
            "PRAGMA table_info(inbound_mms_operations)"
        ).use { cursor ->
            val columns = mutableSetOf<String>()
            while (cursor.moveToNext()) columns += cursor.getString(1)
            assertTrue("subscription_id" in columns)
            assertTrue("transaction_id_digest" in columns)
            assertTrue("download_content_uri" in columns)
            assertTrue("provider_message_uri" in columns)
        }

        database.close()
    }

    private companion object {
        const val TEST_DATABASE_NAME = "sms-center-migration-1-to-2"
    }
}
