package com.chaosenze.fluidtrack.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class EntryTypeConverter {
    @TypeConverter
    fun toEntryType(value: String): EntryType = EntryType.valueOf(value)

    @TypeConverter
    fun fromEntryType(type: EntryType): String = type.name
}

@Database(entities = [FluidEntry::class], version = 1, exportSchema = false)
@TypeConverters(EntryTypeConverter::class)
abstract class FluidDatabase : RoomDatabase() {

    abstract fun fluidDao(): FluidDao

    companion object {
        @Volatile
        private var INSTANCE: FluidDatabase? = null

        fun getInstance(context: Context): FluidDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    FluidDatabase::class.java,
                    "fluid_track.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
