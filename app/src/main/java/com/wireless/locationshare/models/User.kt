package com.wireless.locationshare.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.Date

/**
 * 用户数据模型
 * User entity
 */
@Entity(tableName = "users")
@Parcelize
data class User(
    @PrimaryKey
    val userId: String,               // 用户ID
    val userName: String,             // 用户名称
    val passwordHash: String = "",    // 密码哈希（用于登录验证）
    val publicKey: String,            // 用户公钥（用于密钥交换）
    val privateKey: String,           // 用户私钥（本地存储，加密）
    val createdAt: Date,              // 注册时间
    val lastActive: Date              // 最后活跃时间
) : Parcelable

