package com.paperpig.maimaidata.ui.maimaidxprober

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.paperpig.maimaidata.databinding.ItemAccountBinding

class AccountAdapter(
    private val accounts: List<String>,
    private val onItemClick: (String) -> Unit,
) : RecyclerView.Adapter<AccountAdapter.ViewHolder>() {

    var deleteMode: Boolean = false
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    inner class ViewHolder(val binding: ItemAccountBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            binding.root.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    onItemClick(accounts[pos])
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(
            ItemAccountBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun getItemCount(): Int = accounts.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.binding.accountName.text = accounts[position]
        holder.binding.deleteIndicator.visibility = if (deleteMode) View.VISIBLE else View.GONE
    }
}
