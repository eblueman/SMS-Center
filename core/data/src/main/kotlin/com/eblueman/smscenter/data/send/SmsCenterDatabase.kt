package com.eblueman.smscenter.data.send

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.eblueman.smscenter.data.inbound.mms.InboundMmsOperationDao
import com.eblueman.smscenter.data.inbound.mms.InboundMmsOperationEntity
import com.eblueman.smscenter.data.send.MultipartSendOperationEntity
import com.eblueman.smscenter.data.send.MultipartSendPartEntity

@Database(
    entities = [
        MultipartSendOperationEntity::class,
        MultipartSendPartEntity::class,
        InboundMmsOperationEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class SmsCenterDatabase : RoomDatabase() {
    abstract fun multipartSendDao(): MultipartSendDao
    abstract fun inboundMmsOperationDao(): InboundMmsOperationDao

    companion object {
        const val DATABASE_NAME = "sms-center.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `inbound_mms_operations` (
                        `operation_id` TEXT NOT NULL,
                        `subscription_id` INTEGER NOT NULL,
                        `transaction_id_digest` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `download_content_uri` TEXT,
                        `provider_message_uri` TEXT,
                        `failure_code` INTEGER,
                        `attempt_count` INTEGER NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `updated_at_epoch_millis` INTEGER NOT NULL,
                        PRIMARY KEY(`operation_id`)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_inbound_mms_operations_subscription_id_transaction_id_digest` " +
                        "ON `inbound_mms_operations` " +
                        "(`subscription_id`, `transaction_id_digest`)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_inbound_mms_operations_status_updated_at_epoch_millis` " +
                        "ON `inbound_mms_operations` " +
                        "(`status`, `updated_at_epoch_millis`)"
                )
            }
        }

        fun open(context: Context): SmsCenterDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                SmsCenterDatabase::class.java,
                DATABASE_NAME
            ).addMigrations(MIGRATION_1_2).build()
    }
}
