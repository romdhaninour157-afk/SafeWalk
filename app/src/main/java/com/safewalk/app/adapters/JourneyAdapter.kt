package com.safewalk.app.adapters

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.safewalk.app.R
import com.safewalk.app.databinding.ItemJourneyBinding
import com.safewalk.app.models.JourneyStatus
import com.safewalk.app.models.JourneyUiItem

class JourneyAdapter(private val items: List<JourneyUiItem>) :
    RecyclerView.Adapter<JourneyAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemJourneyBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemJourneyBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context
        with(holder.binding) {
            tvDestination.text = item.destination
            tvDateTime.text = item.dateTime
            tvStats.text = context.getString(R.string.journey_stats_format, item.durationMin, item.distanceKm)

            val (labelRes, textColor, bgColor) = when (item.status) {
                JourneyStatus.COMPLETED -> Triple(R.string.status_completed, R.color.safewalk_teal_dark, R.color.safewalk_teal_light)
                JourneyStatus.CANCELLED -> Triple(R.string.status_cancelled, R.color.safewalk_text_secondary, R.color.safewalk_gray_light)
                JourneyStatus.EMERGENCY -> Triple(R.string.status_emergency, R.color.safewalk_red, R.color.safewalk_red_light)
            }
            tvStatus.setText(labelRes)
            tvStatus.setTextColor(ContextCompat.getColor(context, textColor))
            tvStatus.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bgColor))
        }
    }

    override fun getItemCount(): Int = items.size
}