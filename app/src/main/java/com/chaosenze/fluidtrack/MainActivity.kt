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

class MainActivity: AppCompatActivity() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var dataList: ArrayList<DataClass>
    lateinit var timeList:Array<String>
    lateinit var typList:Array<String>
    lateinit var descList:Array<String>
    lateinit var amountList:Array<Int>
    //private lateinit var myAdapter: AdapterClass
    //private lateinit var searchView: SearchView
    //private lateinit var searchList: ArrayList<DataClass>
    private lateinit var tvDate: TextView
    lateinit var fab_add: FloatingActionButton


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // TextView initialisieren
        tvDate = findViewById(R.id.tv_date)

        // Aktuelles Datum setzen
        val sdf = SimpleDateFormat("E, dd.MM.yyyy", Locale.getDefault())
        tvDate.text = sdf.format(Date())


//test recycler view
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
        //searchList = ArrayList<DataClass>()
        getData()
    }

    private fun getData(){
        for (i in typList.indices){
            val dataClass = DataClass(timeList[i], typList[i], descList[i], "${amountList[i]} ml")
            dataList.add(dataClass)
        }
        //searchList.addAll(dataList)
        //recyclerView.adapter = AdapterClass(searchList)
        recyclerView.adapter = AdapterClass(dataList)
    }
}