/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface FluidDao {

    @Query("SELECT * FROM fluid_entries WHERE date = :date ORDER BY time ASC")
    fun getEntriesForDate(date: String): Flow<List<FluidEntry>>

    @Query("SELECT * FROM fluid_entries WHERE date BETWEEN :start AND :end ORDER BY date ASC, time ASC")
    suspend fun getEntriesInRange(start: String, end: String): List<FluidEntry>

    @Query("SELECT DISTINCT date FROM fluid_entries ORDER BY date DESC")
    fun getAllDates(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: FluidEntry): Long

    @Delete
    suspend fun delete(entry: FluidEntry): Int

    @Query("DELETE FROM fluid_entries WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
