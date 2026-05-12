/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import androidx.recyclerview.widget.LinearLayoutManager
import java.util.Locale
import android.app.Dialog
import android.content.Intent
import android.widget.Button
import android.widget.ImageButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.util.Calendar
import com.chaosenze.fluidtrack.backup.BackupHelper
import com.chaosenze.fluidtrack.ui.MainViewModel
import com.chaosenze.fluidtrack.data.EntryType
import com.chaosenze.fluidtrack.ui.FluidEntryAdapter
import com.chaosenze.fluidtrack.databinding.ActivityMainBinding
import com.chaosenze.fluidtrack.print.PrintHelper
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class MainActivity : AppCompatActivity() {

    private lateinit var bindingMain: ActivityMainBinding

    private val vm: MainViewModel by viewModels()
    private lateinit var adapter: FluidEntryAdapter

    private val dateFmt        = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val dateDisplayFmt = DateTimeFormatter.ofPattern("EE, dd.MM.yyyy")
    private val timeFmt        = DateTimeFormatter.ofPattern("HH:mm")

    // ── SAF-Launcher: Backup speichern ────────────────────────────────────────
    private val createBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                BackupHelper.createBackup(this@MainActivity, uri)
            }
            result
                .onSuccess { count ->
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.backup_created, count),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .onFailure { e ->
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.backup_failed, e.message.orEmpty()),
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    // ── SAF-Launcher: Backup öffnen ───────────────────────────────────────────
    private val openBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@registerForActivityResult
        // Sicherheitsabfrage vor dem Überschreiben
        AlertDialog.Builder(this)
            .setTitle(R.string.restore_confirm_title)
            .setMessage(R.string.restore_confirm_message)
            .setPositiveButton(R.string.restore_action) { _, _ ->
                lifecycleScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        BackupHelper.restoreBackup(this@MainActivity, uri)
                    }
                    result
                        .onSuccess {
                            Toast.makeText(
                                this@MainActivity,
                                R.string.restore_success,
                                Toast.LENGTH_SHORT
                            ).show()
                            // App neu starten damit Room die wiederhergestellte DB öffnet
                            restartApp()
                        }
                        .onFailure { e ->
                            Toast.makeText(
                                this@MainActivity,
                                getString(R.string.restore_failed, e.message.orEmpty()),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ── onCreate ──────────────────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        bindingMain = ActivityMainBinding.inflate(layoutInflater)
        setContentView(bindingMain.root)

        // Toolbar-Menü
        bindingMain.materialToolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_print_today -> { printSelectedDay();    true }
                R.id.action_print       -> { showPrintRangePicker(); true }
                R.id.action_backup      -> { startBackup();          true }
                R.id.action_restore     -> { startRestore();         true }
                else -> false
            }
        }

        // FAB
        findViewById<FloatingActionButton>(R.id.fab_add).setOnClickListener {
            showAddDialog()
        }

        // RecyclerView
        adapter = FluidEntryAdapter { id -> vm.deleteEntry(id) }
        bindingMain.rvTableView.layoutManager = LinearLayoutManager(this)
        bindingMain.rvTableView.adapter = adapter

        setupObservers()
        setupClickListeners()
    }

    // ── Backup ────────────────────────────────────────────────────────────────

    private fun startBackup() {
        createBackupLauncher.launch(BackupHelper.suggestedFileName())
    }

    private fun startRestore() {
        openBackupLauncher.launch(arrayOf("application/zip", "*/*"))
    }

    private fun restartApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)!!
            .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK) }
        startActivity(intent)
        Runtime.getRuntime().exit(0)
    }

    // ── Drucken ───────────────────────────────────────────────────────────────

    private fun printSelectedDay() {
        val date = LocalDate.parse(vm.selectedDate.value, dateFmt)
        lifecycleScope.launch {
            val reports = vm.getDayReportsForRange(date, date)
            if (reports.isEmpty()) {
                Toast.makeText(
                    this@MainActivity,
                    R.string.no_entries_in_range,
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                PrintHelper.print(this@MainActivity, reports)
            }
        }
    }

    private fun showPrintRangePicker() {
        val picker = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText(getString(R.string.print_range_title))
            .build()

        picker.addOnPositiveButtonClickListener { selection ->
            val startMs = selection.first  ?: return@addOnPositiveButtonClickListener
            val endMs   = selection.second ?: return@addOnPositiveButtonClickListener

            val startDate = Instant.ofEpochMilli(startMs).atZone(ZoneOffset.UTC).toLocalDate()
            val endDate   = Instant.ofEpochMilli(endMs).atZone(ZoneOffset.UTC).toLocalDate()

            lifecycleScope.launch {
                val reports = vm.getDayReportsForRange(startDate, endDate)
                if (reports.isEmpty()) {
                    Toast.makeText(
                        this@MainActivity,
                        R.string.no_entries_in_range,
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    PrintHelper.print(this@MainActivity, reports)
                }
            }
        }

        picker.show(supportFragmentManager, "printRangePicker")
    }

    // ── Eintrag hinzufügen ────────────────────────────────────────────────────

    private fun showAddDialog() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_add_entry)

        val etTime       = dialog.findViewById<TextInputEditText>(R.id.et_time)
        val etAmount     = dialog.findViewById<TextInputEditText>(R.id.et_amount)
        val etDesc       = dialog.findViewById<TextInputEditText>(R.id.et_desc)
        val btnClose     = dialog.findViewById<ImageButton>(R.id.btn_close)
        val btnIntake    = dialog.findViewById<Button>(R.id.btn_save_intake)
        val btnExcretion = dialog.findViewById<Button>(R.id.btn_save_excretion)

        etTime.setText(LocalTime.now().format(timeFmt))
        etTime.isFocusable = false
        etTime.setOnClickListener {
            val cal = Calendar.getInstance()
            TimePickerDialog(this, { _, h, m ->
                etTime.setText(String.format(Locale.getDefault(), "%02d:%02d", h, m))
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }

        btnClose.setOnClickListener { dialog.dismiss() }

        fun addEntry(type: EntryType) {
            val amount = etAmount.text.toString().toIntOrNull()
            if (amount == null || amount <= 0) {
                Toast.makeText(this, R.string.invalid_amount, Toast.LENGTH_SHORT).show()
                return
            }
            val time = etTime.text.toString().ifBlank { LocalTime.now().format(timeFmt) }
            val desc = etDesc.text.toString().ifBlank { "" }
            vm.addEntry(type, amount, desc, time)
            etAmount.text?.clear()
            etDesc.text?.clear()
            etTime.setText(LocalTime.now().format(timeFmt))
            val msgRes = if (type == EntryType.INTAKE) R.string.intake_logged else R.string.excretion_logged
            Toast.makeText(this, msgRes, Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        btnIntake.setOnClickListener    { addEntry(EntryType.INTAKE)    }
        btnExcretion.setOnClickListener { addEntry(EntryType.EXCRETION) }

        dialog.show()
    }

    // ── Observers ─────────────────────────────────────────────────────────────

    private fun setupObservers() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    vm.selectedDate.collect { dateStr ->
                        val date = LocalDate.parse(dateStr, dateFmt)
                        bindingMain.tvDate.text = date.format(dateDisplayFmt)
                    }
                }
                launch {
                    vm.entries.collect { entries ->
                        adapter.submitList(entries)
                        bindingMain.tvEmptyState.visibility =
                            if (entries.isEmpty()) android.view.View.VISIBLE
                            else android.view.View.GONE
                    }
                }
                launch {
                    vm.summary.collect { (intake, output, balance, excretionCount) ->
                        bindingMain.tvIntake.text = getString(R.string.value_ml, intake)
                        bindingMain.tvOutput.text = getString(R.string.value_ml, output)
                        bindingMain.tvBalance.text = getString(R.string.balance_ml, if (balance >= 0) "+" else "", balance)
                        bindingMain.tvBalance.setTextColor(
                            if (balance >= 0) getColor(R.color.intake_color)
                            else             getColor(R.color.output_color)
                        )
                        bindingMain.tvExcretionCount.text = getString(R.string.excretion_count, excretionCount)
                    }
                }
            }
        }
    }

    private fun setupClickListeners() {
        bindingMain.btPrevDay.setOnClickListener { vm.changeDay(-1) }
        bindingMain.btNextDay.setOnClickListener { vm.changeDay(1)  }
        bindingMain.tvDate.setOnClickListener { vm.setDate(LocalDate.now().format(dateFmt)) }
    }
}