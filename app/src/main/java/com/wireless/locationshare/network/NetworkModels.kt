package com.wireless.locationshare.network

/**
 * 网络层数据模型
 * Network layer data models for API requests/responses
 */

/**
 * 用户网络模型（用于API传输）
 */
data class UserNetwork(
    val id: String? = null,  // MockAPI自动生成的ID
    val userId: String,
    val userName: String,
    val passwordHash: String,
    val publicKey: String,
    val privateKey: String? = null,  // 可选，通常不传输
    val createdAt: String
)

/**
 * 房间网络模型（用于API传输）
 * 使用 memberIds 字段存储成员ID列表（逗号分隔）
 */
data class RoomNetwork(
    val id: String? = null,  // MockAPI自动生成的ID
    val roomId: String,
    val roomName: String,
    val creatorUserId: String,
    val encryptedKey: String,
    val createdAt: String,
    val isActive: Boolean = true,
    val maxMembers: Int = 10,
    val memberIds: String = ""  // 成员ID列表，逗号分隔，例如: "123456,789012,345678"
)

