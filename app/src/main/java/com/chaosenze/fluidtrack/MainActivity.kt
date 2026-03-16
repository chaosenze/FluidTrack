package com.chaosenze.fluidtrack

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.collections.ArrayList
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.app.Dialog
import android.widget.Button
import android.widget.ImageButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import java.util.Calendar
import com.chaosenze.fluidtrack.ui.MainViewModel
import com.chaosenze.fluidtrack.R
import com.chaosenze.fluidtrack.data.EntryType
import com.chaosenze.fluidtrack.ui.FluidEntryAdapter
import com.chaosenze.fluidtrack.databinding.ActivityMainBinding
import com.chaosenze.fluidtrack.databinding.RvTableItemLayoutBinding
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
// ── Print-Imports ─────────────────────────────────────────────────────────────
import com.chaosenze.fluidtrack.print.PrintHelper
import com.google.android.material.datepicker.MaterialDatePicker

class MainActivity : AppCompatActivity() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var dataList: ArrayList<DataClass>
    lateinit var timeList: Array<String>
    lateinit var typList: Array<String>
    lateinit var descList: Array<String>
    lateinit var amountList: Array<Int>
    private lateinit var tvDate: TextView

    private lateinit var bindingMain: ActivityMainBinding
    private lateinit var bindingRv: RvTableItemLayoutBinding

    private val vm: MainViewModel by viewModels()
    private lateinit var adapter: FluidEntryAdapter

    private val dateFmt        = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val dateDisplayFmt = DateTimeFormatter.ofPattern("EE, dd.MM.yyyy")
    private val timeFmt        = DateTimeFormatter.ofPattern("HH:mm")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindingMain = ActivityMainBinding.inflate(layoutInflater)
        setContentView(bindingMain.root)

        // ── Toolbar + Menü ────────────────────────────────────────────────────
        bindingMain.materialToolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_print -> {
                    showPrintRangePicker()
                    true
                }
                else -> false
            }
        }

        // ── FAB ───────────────────────────────────────────────────────────────
        val fab = findViewById<FloatingActionButton>(R.id.fab_add)
        fab.setOnClickListener { showAddDialog() }

        // ── RecyclerView ──────────────────────────────────────────────────────
        adapter = FluidEntryAdapter { id -> vm.deleteEntry(id) }
        bindingMain.rvTableView.layoutManager = LinearLayoutManager(this)
        bindingMain.rvTableView.adapter = adapter

        setupObservers()
        setupClickListeners()
    }

    // ── Drucken: Datumsbereich wählen ─────────────────────────────────────────

    private fun showPrintRangePicker() {
        val picker = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText("Zeitraum für den Druckbericht wählen")
            .build()

        picker.addOnPositiveButtonClickListener { selection ->
            val startMs = selection.first  ?: return@addOnPositiveButtonClickListener
            val endMs   = selection.second ?: return@addOnPositiveButtonClickListener

            // MaterialDatePicker liefert UTC-Mitternacht → in LocalDate umwandeln
            val startDate = Instant.ofEpochMilli(startMs).atZone(ZoneOffset.UTC).toLocalDate()
            val endDate   = Instant.ofEpochMilli(endMs).atZone(ZoneOffset.UTC).toLocalDate()

            lifecycleScope.launch {
                val reports = vm.getDayReportsForRange(startDate, endDate)
                if (reports.isEmpty()) {
                    Toast.makeText(
                        this@MainActivity,
                        "Keine Einträge im gewählten Zeitraum",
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
            val calendar = Calendar.getInstance()
            TimePickerDialog(this, { _, h, m ->
                etTime.setText(String.format(Locale.getDefault(), "%02d:%02d", h, m))
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show()
        }

        btnClose.setOnClickListener { dialog.dismiss() }

        fun addEntry(type: EntryType) {
            val amount = etAmount.text.toString().toIntOrNull()
            if (amount == null || amount <= 0) {
                Toast.makeText(this, "Bitte eine gültige Menge in ml eingeben", Toast.LENGTH_SHORT).show()
                return
            }
            val time = etTime.text.toString().ifBlank { LocalTime.now().format(timeFmt) }
            val desc = etDesc.text.toString().ifBlank { "" }
            vm.addEntry(type, amount, desc, time)
            etAmount.text?.clear()
            etDesc.text?.clear()
            etTime.setText(LocalTime.now().format(timeFmt))

            val msg = if (type == EntryType.INTAKE) "Einnahme eingetragen" else "Ausscheidung eingetragen"
            Toast.makeText(this, "✓ $msg", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        btnIntake.setOnClickListener    { addEntry(EntryType.INTAKE)    }
        btnExcretion.setOnClickListener { addEntry(EntryType.EXCRETION) }

        dialog.show()
    }

    // ── Observers ─────────────────────────────────────────────────────────────

    private fun setupObservers() {
        lifecycleScope.launch {
            vm.selectedDate.collect { dateStr ->
                val date = LocalDate.parse(dateStr, dateFmt)
                bindingMain.tvDate.text = date.format(dateDisplayFmt)
            }
        }
        lifecycleScope.launch {
            vm.entries.collect { entries ->
                adapter.submitList(entries)
                bindingMain.tvEmptyState.visibility =
                    if (entries.isEmpty()) android.view.View.VISIBLE
                    else android.view.View.GONE
            }
        }
        lifecycleScope.launch {
            vm.summary.collect { (intake, output, balance, excretionCount) ->
                bindingMain.tvIntake.text  = "$intake ml"
                bindingMain.tvOutput.text  = "$output ml"
                bindingMain.tvBalance.text = "${if (balance >= 0) "+" else ""}$balance ml"
                bindingMain.tvBalance.setTextColor(
                    if (balance >= 0) getColor(R.color.intake_color)
                    else              getColor(R.color.output_color)
                )
                bindingMain.tvExcretionCount.text = "$excretionCount"
            }
        }
    }

    private fun setupClickListeners() {
        bindingMain.btPrevDay.setOnClickListener { vm.changeDay(-1) }
        bindingMain.btNextDay.setOnClickListener { vm.changeDay(1) }
    }
}