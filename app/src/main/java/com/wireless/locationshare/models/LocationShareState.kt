package com.wireless.locationshare.models

import androidx.room.Entity
import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.Date

/**
 * 位置共享状态模型
 * Location sharing state for a user in a specific room
 */
@Entity(
    tableName = "location_share_states",
    primaryKeys = ["userId", "roomId"]
)
@Parcelize
data class LocationShareState(
    val userId: String,               // 用户ID
    val roomId: String,               // 房间ID
    val isSharing: Boolean,           // 是否正在共享位置
    val lastUpdateTime: Date,         // 最后更新时间
    val updateInterval: Long = 5000L  // 更新间隔（毫秒）
) : Parcelable

