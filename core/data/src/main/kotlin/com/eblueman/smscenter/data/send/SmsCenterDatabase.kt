package com.eblueman.smscenter.data.send

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MultipartSendOperationEntity::class,
        MultipartSendPartEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SmsCenterDatabase : RoomDatabase() {
    abstract fun multipartSendDao(): MultipartSendDao

    companion object {
        const val DATABASE_NAME = "sms-center.db"

        fun open(context: Context): SmsCenterDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                SmsCenterDatabase::class.java,
                DATABASE_NAME
            ).build()
    }
}
