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
import java.util.Calendar

class MainActivity: AppCompatActivity() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var dataList: ArrayList<DataClass>
    lateinit var timeList:Array<String>
    lateinit var typList:Array<String>
    lateinit var descList:Array<String>
    lateinit var amountList:Array<Int>
    private lateinit var tvDate: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // TextView initialisieren
        tvDate = findViewById(R.id.tv_date)
        // Aktuelles Datum setzen
        val selectedDate = SimpleDateFormat("E, dd.MM.yyyy", Locale.getDefault())
        tvDate.text = selectedDate.format(Date())

        // FloatingActionButton add
        val fab = findViewById<FloatingActionButton>(R.id.fab_add)
        fab.setOnClickListener {
            showAddDialog()
        }

        // test recycler view
        timeList = arrayOf(
            "12:00",
            "14:00",
            "16:00",
            "18:00"
        )

        typList = arrayOf(
            "Einnahme",
            "Einnahme",
            "Einnahme",
            "Ausscheidung"
        )

        val test = typList.indices.toString()
        descList = arrayOf(
            test,
            "Wasser",
            "Bier",
            ""
        )

        amountList = arrayOf(
            100,
            200,
            300,
            700
        )

        recyclerView = findViewById(R.id.rv_tableView)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.setHasFixedSize(true)

        dataList = arrayListOf<DataClass>()
        getData()
    }

    private fun getData(){
        for (i in typList.indices){
            val dataClass = DataClass(timeList[i], typList[i], descList[i], "${amountList[i]} ml")
            dataList.add(dataClass)
        }
        recyclerView.adapter = AdapterClass(dataList)
    }

    // neue Funktion:
    private fun showAddDialog() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_add_entry)

        // Felder initialisieren
        val etTime = dialog.findViewById<TextInputEditText>(R.id.et_time)
        val etAmount = dialog.findViewById<TextInputEditText>(R.id.et_amount)
        val etDesc = dialog.findViewById<TextInputEditText>(R.id.et_desc)
        val btnClose = dialog.findViewById<ImageButton>(R.id.btn_close)
        val btnIntake = dialog.findViewById<Button>(R.id.btn_save_intake)
        val btnExcretion = dialog.findViewById<Button>(R.id.btn_save_excretion)

        // aktuelle Zeit vorausfüllen
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        etTime.setText(sdf.format(Date()))
        // Zeit-Feld antippen öffnet Uhr
        etTime.isFocusable = false
        etTime.setOnClickListener {
            val calendar = Calendar.getInstance()
            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            val minute = calendar.get(Calendar.MINUTE)

            TimePickerDialog(this, { _, selectedHour, selectedMinute ->
                etTime.setText(String.format(Locale.getDefault(), "%02d:%02d", selectedHour, selectedMinute))
            }, hour, minute, true).show() // true = 24h-Format
        }

        // Schließen
        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        // Speichern
        fun saveEntry(typ: String) {
            val time = etTime.text.toString()
            val desc = etDesc.text.toString()
            val amountText = etAmount.text.toString()

            if (amountText.isEmpty()) {
                etAmount.error = "@string/addDialog_amountError"
                return
            }

            val amount = amountText.toInt()
            // hier deinen Eintrag speichern
            // z.B: addEntry(time, typ, amount, desc)

            dialog.dismiss()
        }
        btnIntake.setOnClickListener { saveEntry("intake") }
        btnExcretion.setOnClickListener { saveEntry("extraction") }

        dialog.show()
    }
}
