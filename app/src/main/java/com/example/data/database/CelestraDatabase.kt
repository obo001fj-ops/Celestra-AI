package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.dao.MemoryDao
import com.example.data.model.MemoryEntity

@Database(entities = [MemoryEntity::class], version = 1, exportSchema = false)
abstract class CelestraDatabase : RoomDatabase() {
    abstract fun memoryDao(): MemoryDao

    companion object {
        @Volatile
        private var INSTANCE: CelestraDatabase? = null

        fun getDatabase(context: Context): CelestraDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CelestraDatabase::class.java,
                    "celestra_database"
                ).fallbackToDestructiveMigration(true).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
