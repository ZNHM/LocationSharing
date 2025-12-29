package com.wireless.locationshare.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.Date

/**
 * 房间数据模型
 * ChatRoom entity representing a location sharing room
 */
@Entity(tableName = "rooms")
@Parcelize
data class ChatRoom(
    @PrimaryKey
    val roomId: String,              // 房间ID
    val roomName: String,             // 房间名称
    val creatorUserId: String,        // 创建者用户ID
    val encryptedKey: String,         // 加密的房间密钥（用于位置数据加密）
    val createdAt: Date,              // 创建时间
    val isActive: Boolean = true,     // 房间是否激活
    val maxMembers: Int = 10          // 最大成员数
) : Parcelable

