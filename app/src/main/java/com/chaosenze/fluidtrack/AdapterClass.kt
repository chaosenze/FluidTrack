/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AdapterClass(private val dataList: ArrayList<DataClass>): RecyclerView.Adapter<AdapterClass.ViewHolderClass>() {
    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolderClass {
        val itemView = LayoutInflater.from(parent.context).inflate(R.layout.rv_table_item_layout, parent, false)
        return ViewHolderClass(itemView)
    }

    override fun onBindViewHolder(
        holder: ViewHolderClass,
        position: Int
    ) {
        val currentItem = dataList[position]
        holder.rvTime.text = currentItem.dataTime
        holder.rvTyp.text = currentItem.dataTyp
        holder.rvDesc.text = currentItem.dataDesc
        holder.rvAmount.text = currentItem.dataValue
    }

    override fun getItemCount(): Int {
        return dataList.size
    }

    //annotation class ViewHolderClass
    class ViewHolderClass(itemView: View): RecyclerView.ViewHolder(itemView){
        val rvTime:TextView = itemView.findViewById(R.id.rv_time)
        val rvTyp:TextView = itemView.findViewById(R.id.rv_typ)
        val rvDesc:TextView = itemView.findViewById(R.id.rv_desc)
        val rvAmount: TextView = itemView.findViewById(R.id.rv_amount)
    }
}