/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chaosenze.fluidtrack.R
import com.chaosenze.fluidtrack.data.EntryType
import com.chaosenze.fluidtrack.data.FluidDatabase
import com.chaosenze.fluidtrack.data.FluidEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
// needed for printing
import com.chaosenze.fluidtrack.print.DayReport
import com.chaosenze.fluidtrack.print.EntryRow
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = FluidDatabase.getInstance(app).fluidDao()
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    // Aktuell angezeigtes Datum
    val selectedDate = MutableStateFlow(LocalDate.now().format(fmt))

    // Einträge für das gewählte Datum
    val entries = selectedDate
        .flatMapLatest { date -> dao.getEntriesForDate(date) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    data class FluidSummary(
        val intake: Int,
        val output: Int,
        val balance: Int,
        val excretionCount: Int
    )

    val summary = entries.map { list ->
        val intake = list.filter { it.type == EntryType.INTAKE }.sumOf { it.amountMl }
        val output = list.filter { it.type == EntryType.EXCRETION }.sumOf { it.amountMl }
        val excretionCount = list.count { it.type == EntryType.EXCRETION }
        FluidSummary(intake, output, intake - output, excretionCount)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FluidSummary(0, 0, 0, 0))

    fun changeDay(delta: Int) {
        val current = LocalDate.parse(selectedDate.value, fmt)
        selectedDate.value = current.plusDays(delta.toLong()).format(fmt)
    }

    fun setDate(dateString: String) {
        selectedDate.value = dateString
    }

    fun addEntry(type: EntryType, amountMl: Int, description: String, time: String) {
        viewModelScope.launch {
            dao.insert(
                FluidEntry(
                    date = selectedDate.value,
                    time = time,
                    type = type,
                    amountMl = amountMl,
                    description = description
                )
            )
        }
    }

    fun deleteEntry(id: Long) {
        viewModelScope.launch { dao.deleteById(id) }
    }
    // ── Druckbericht ──────────────────────────────────────────────────────────

    /**
     * Sammelt für jeden Tag im Zeitraum [startDate]..[endDate] einen DayReport.
     * Tage ohne Einträge werden übersprungen.
     * Wird als suspend-Funktion aus einem lifecycleScope.launch{} aufgerufen.
     */
    suspend fun getDayReportsForRange(
        startDate: LocalDate,
        endDate: LocalDate
    ): List<DayReport> = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val intakeLabel = app.getString(R.string.intake)
        val excretionLabel = app.getString(R.string.excretion)
        val dateDisplayFmt = DateTimeFormatter.ofPattern("EE, dd.MM.yyyy", Locale.GERMAN)

        val byDate = dao.getEntriesInRange(startDate.format(fmt), endDate.format(fmt))
            .groupBy { it.date }

        byDate.entries
            .sortedBy { it.key }
            .map { (dateStr, entries) ->
                val intakeMl = entries
                    .filter { it.type == EntryType.INTAKE }
                    .sumOf { it.amountMl }
                val outputMl = entries
                    .filter { it.type == EntryType.EXCRETION }
                    .sumOf { it.amountMl }
                val excretionCount = entries.count { it.type == EntryType.EXCRETION }

                val entryRows = entries.map { e ->
                    EntryRow(
                        time     = e.time,
                        type     = if (e.type == EntryType.INTAKE) intakeLabel else excretionLabel,
                        desc     = e.description,
                        amount   = e.amountMl,
                        isIntake = e.type == EntryType.INTAKE
                    )
                }

                DayReport(
                    displayDate    = LocalDate.parse(dateStr, fmt).format(dateDisplayFmt),
                    intakeMl       = intakeMl,
                    outputMl       = outputMl,
                    balance        = intakeMl - outputMl,
                    excretionCount = excretionCount,
                    entries        = entryRows
                )
            }
    }
}