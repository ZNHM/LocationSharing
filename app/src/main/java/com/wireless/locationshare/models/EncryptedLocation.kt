package com.wireless.locationshare.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.Date

/**
 * 加密的位置数据模型
 * Encrypted location data entity
 */
@Entity(tableName = "encrypted_locations")
@Parcelize
data class EncryptedLocation(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val userId: String,               // 用户ID
    val roomId: String,               // 房间ID
    val encryptedLatitude: String,    // 加密的纬度
    val encryptedLongitude: String,   // 加密的经度
    val encryptedAltitude: String?,   // 加密的海拔（可选）
    val encryptedAccuracy: String?,   // 加密的精度（可选）
    val nonce: String,                // 加密随机数
    val timestamp: Date,              // 时间戳
    val isSynced: Boolean = false     // 是否已同步到服务器
) : Parcelable

/**
 * 解密后的位置数据模型
 * Decrypted location data for internal use
 */
@Parcelize
data class DecryptedLocation(
    val userId: String,
    val roomId: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double? = null,
    val accuracy: Float? = null,
    val timestamp: Date
) : Parcelable

