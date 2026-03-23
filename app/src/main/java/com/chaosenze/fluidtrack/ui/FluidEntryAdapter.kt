/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.chaosenze.fluidtrack.R
import com.chaosenze.fluidtrack.data.EntryType
import com.chaosenze.fluidtrack.data.FluidEntry
import com.chaosenze.fluidtrack.databinding.RvTableItemLayoutBinding

class FluidEntryAdapter(
    private val onDelete: (Long) -> Unit
) : ListAdapter<FluidEntry, FluidEntryAdapter.ViewHolder>(DiffCallback()) {

    inner class ViewHolder(
        private val binding: RvTableItemLayoutBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: FluidEntry) {
            binding.rvTime.text = entry.time
            binding.rvDesc.text = entry.description
            binding.rvAmount.text = "${entry.amountMl} ml"

            if (entry.type == EntryType.INTAKE) {
                binding.rvTyp.setText(R.string.intake)
                binding.rvTyp.setTextColor(binding.root.context.getColor(R.color.intake_color))
                binding.rvAmount.setTextColor(binding.root.context.getColor(R.color.intake_color))
                //binding.viewIndicator.setBackgroundColor(
                //    binding.root.context.getColor(R.color.intake_color)
                //)
            } else {
                binding.rvTyp.setText(R.string.excretion)
                binding.rvTyp.setTextColor(binding.root.context.getColor(R.color.output_color))
                binding.rvAmount.setTextColor(binding.root.context.getColor(R.color.output_color))
                //binding.viewIndicator.setBackgroundColor(
                //    binding.root.context.getColor(R.color.output_color)
                //)
            }

            binding.btnDelete.setOnClickListener { onDelete(entry.id) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = RvTableItemLayoutBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class DiffCallback : DiffUtil.ItemCallback<FluidEntry>() {
        override fun areItemsTheSame(oldItem: FluidEntry, newItem: FluidEntry): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: FluidEntry, newItem: FluidEntry): Boolean =
            oldItem == newItem
    }
}
