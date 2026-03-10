package com.chaosenze.fluidtrack

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import androidx.appcompat.widget.SearchView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.*
import kotlin.collections.ArrayList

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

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
            val dataClass = DataClass(timeList[i], typList[i], descList[i], amountList[i])
            dataList.add(dataClass)
        }
        //searchList.addAll(dataList)
        //recyclerView.adapter = AdapterClass(searchList)
        recyclerView.adapter = AdapterClass(dataList)
    }
}