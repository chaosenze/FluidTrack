/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class EntryType {
    INTAKE,   // Einnahme
    EXCRETION    // Ausscheidung
}

@Entity(tableName = "fluid_entries")
data class FluidEntry(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val date: String,           // Format: "YYYY-MM-DD"
    val time: String,           // Format: "HH:mm"
    val type: EntryType,
    val amountMl: Int,
    val description: String
)