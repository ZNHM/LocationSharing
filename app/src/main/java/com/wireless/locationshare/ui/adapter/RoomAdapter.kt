package com.wireless.locationshare.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.wireless.locationshare.databinding.ItemRoomBinding
import com.wireless.locationshare.models.ChatRoom
import java.text.SimpleDateFormat
import java.util.*

/**
 * 房间列表适配器
 * Room list adapter
 */
class RoomAdapter(
    private val onRoomClick: (ChatRoom) -> Unit,
    private val onRoomLongClick: (ChatRoom) -> Unit
) : ListAdapter<ChatRoom, RoomAdapter.RoomViewHolder>(RoomDiffCallback()) {
    
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RoomViewHolder {
        val binding = ItemRoomBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RoomViewHolder(binding)
    }
    
    override fun onBindViewHolder(holder: RoomViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
    
    inner class RoomViewHolder(
        private val binding: ItemRoomBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        
        fun bind(room: ChatRoom) {
            binding.apply {
                textViewRoomName.text = room.roomName
                // 如果房间ID比较短（<=8位），显示完整ID，否则截断
                textViewRoomId.text = if (room.roomId.length <= 8) {
                    "房间号: ${room.roomId}"
                } else {
                    "ID: ${room.roomId.take(8)}..."
                }
                
                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                textViewCreatedAt.text = "创建于: ${dateFormat.format(room.createdAt)}"
                
                // 点击进入房间
                root.setOnClickListener {
                    onRoomClick(room)
                }
                
                // 长按显示删除选项
                root.setOnLongClickListener {
                    onRoomLongClick(room)
                    true // 返回true表示消费了长按事件
                }
            }
        }
    }
    
    class RoomDiffCallback : DiffUtil.ItemCallback<ChatRoom>() {
        override fun areItemsTheSame(oldItem: ChatRoom, newItem: ChatRoom): Boolean {
            return oldItem.roomId == newItem.roomId
        }
        
        override fun areContentsTheSame(oldItem: ChatRoom, newItem: ChatRoom): Boolean {
            return oldItem == newItem
        }
    }
}

