/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(entities = [FluidEntry::class], version = 1, exportSchema = false)
@TypeConverters(FluidConverters::class)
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
