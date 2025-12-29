package com.wireless.locationshare.models

import androidx.room.Entity
import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.Date

/**
 * 房间成员关联表
 * Junction entity for room and user relationship
 */
@Entity(
    tableName = "room_members",
    primaryKeys = ["roomId", "userId"]
)
@Parcelize
data class RoomMember(
    val roomId: String,               // 房间ID
    val userId: String,               // 用户ID
    val joinedAt: Date,               // 加入时间
    val isLocationSharingEnabled: Boolean = true  // 是否启用位置共享
) : Parcelable

