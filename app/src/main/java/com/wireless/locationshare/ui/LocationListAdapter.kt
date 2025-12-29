package com.wireless.locationshare.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.wireless.locationshare.R
import com.wireless.locationshare.models.LocationWithUserInfo
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

/**
 * 位置列表适配器
 * Adapter for displaying location list with user info
 */
class LocationListAdapter(
    private val onItemClick: (LocationWithUserInfo) -> Unit
) : ListAdapter<LocationWithUserInfo, LocationListAdapter.LocationViewHolder>(LocationDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LocationViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_location_user, parent, false)
        return LocationViewHolder(view, onItemClick)
    }

    override fun onBindViewHolder(holder: LocationViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class LocationViewHolder(
        itemView: View,
        private val onItemClick: (LocationWithUserInfo) -> Unit
    ) : RecyclerView.ViewHolder(itemView) {
        
        private val textUserName: TextView = itemView.findViewById(R.id.text_user_name)
        private val textCoordinates: TextView = itemView.findViewById(R.id.text_coordinates)
        private val textAccuracy: TextView = itemView.findViewById(R.id.text_accuracy)
        private val textTimestamp: TextView = itemView.findViewById(R.id.text_timestamp)

        fun bind(location: LocationWithUserInfo) {
            textUserName.text = location.userName
            
            textCoordinates.text = String.format(
                "纬度: %.6f, 经度: %.6f",
                location.latitude,
                location.longitude
            )
            
            if (location.accuracy != null) {
                textAccuracy.text = "精度: ${String.format("%.1f", location.accuracy)}米"
                textAccuracy.visibility = View.VISIBLE
            } else {
                textAccuracy.visibility = View.GONE
            }
            
            textTimestamp.text = "更新时间: ${formatTimestamp(location.timestamp)}"
            
            itemView.setOnClickListener {
                onItemClick(location)
            }
        }
        
        private fun formatTimestamp(date: Date): String {
            val now = Date()
            val diffMillis = now.time - date.time
            val diffMinutes = diffMillis / (60 * 1000)
            val diffHours = diffMillis / (60 * 60 * 1000)
            val diffDays = diffMillis / (24 * 60 * 60 * 1000)
            
            return when {
                diffMinutes < 1 -> "刚刚"
                diffMinutes < 60 -> "${diffMinutes}分钟前"
                diffHours < 24 -> "${diffHours}小时前"
                diffDays < 7 -> "${diffDays}天前"
                else -> {
                    val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                    sdf.format(date)
                }
            }
        }
    }

    class LocationDiffCallback : DiffUtil.ItemCallback<LocationWithUserInfo>() {
        override fun areItemsTheSame(
            oldItem: LocationWithUserInfo,
            newItem: LocationWithUserInfo
        ): Boolean {
            return oldItem.userId == newItem.userId
        }

        override fun areContentsTheSame(
            oldItem: LocationWithUserInfo,
            newItem: LocationWithUserInfo
        ): Boolean {
            return oldItem == newItem
        }
    }
}

