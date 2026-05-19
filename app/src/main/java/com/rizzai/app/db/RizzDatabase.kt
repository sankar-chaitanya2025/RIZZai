package com.rizzai.app.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Room database singleton for RizzAI.
 * Contains a single table for conversation profiles.
 */
@Database(entities = [Profile::class], version = 1, exportSchema = false)
abstract class RizzDatabase : RoomDatabase() {

    abstract fun profileDao(): ProfileDao

    companion object {
        @Volatile
        private var INSTANCE: RizzDatabase? = null

        fun getInstance(context: Context): RizzDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RizzDatabase::class.java,
                    "rizzai_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
