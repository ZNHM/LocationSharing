package com.wireless.locationshare.repository

import android.util.Log
import androidx.lifecycle.LiveData
import com.wireless.locationshare.crypto.CryptoManager
import com.wireless.locationshare.data.dao.RoomDao
import com.wireless.locationshare.data.dao.RoomMemberDao
import com.wireless.locationshare.models.ChatRoom
import com.wireless.locationshare.models.RoomMember
import com.wireless.locationshare.network.NetworkSyncRepository
import com.wireless.locationshare.network.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.*

/**
 * 房间数据仓库（支持网络同步）
 * Repository for room management with network sync
 */
class RoomRepository(
    private val roomDao: RoomDao,
    private val roomMemberDao: RoomMemberDao,
    private val cryptoManager: CryptoManager
) {
    private val TAG = "RoomRepository"
    private val networkSync = NetworkSyncRepository(RetrofitClient.apiService)
    
    /**
     * 获取所有活跃的房间
     * Get all active rooms
     */
    fun getAllActiveRooms(): LiveData<List<ChatRoom>> {
        return roomDao.getAllActiveRooms()
    }
    
    /**
     * 获取用户创建的所有活跃房间
     * Get all active rooms created by the user
     */
    fun getRoomsCreatedByUser(userId: String): LiveData<List<ChatRoom>> {
        return roomDao.getRoomsCreatedByUserLive(userId)
    }
    
    /**
     * 获取用户加入的所有活跃房间
     * Get all active rooms that the user has joined
     */
    fun getRoomsJoinedByUser(userId: String): LiveData<List<ChatRoom>> {
        return roomDao.getRoomsJoinedByUser(userId)
    }
    
    /**
     * 根据ID获取房间
     * Get room by ID
     */
    suspend fun getRoomById(roomId: String): ChatRoom? {
        return roomDao.getRoomById(roomId)
    }
    
    /**
     * 获取房间LiveData
     * Get room LiveData
     */
    fun getRoomByIdLive(roomId: String): LiveData<ChatRoom?> {
        return roomDao.getRoomByIdLive(roomId)
    }
    
    /**
     * 生成简短的房间ID（6位数字）
     * Generate a short room ID (6 digits)
     */
    private suspend fun generateShortRoomId(): String {
        var roomId: String
        var attempts = 0
        do {
            // 生成6位数字ID（100000-999999）
            roomId = (100000..999999).random().toString()
            attempts++
            // 如果尝试100次还有冲突，回退到UUID
            if (attempts > 100) {
                roomId = UUID.randomUUID().toString().take(8).uppercase()
                break
            }
        } while (roomDao.getRoomById(roomId) != null) // 确保ID唯一
        return roomId
    }
    
    /**
     * 创建新房间（网络+本地）
     * Create a new room with network sync
     */
    suspend fun createRoom(roomName: String, creatorUserId: String, maxMembers: Int = 10): ChatRoom = withContext(Dispatchers.IO) {
        // 生成简短的房间ID
        val roomId = generateShortRoomId()
        
        // 生成并加密房间密钥
        val roomKey = cryptoManager.generateRoomKey()
        val encryptedKey = cryptoManager.encryptRoomKey(roomKey)
        
        // 创建房间对象
        val room = ChatRoom(
            roomId = roomId,
            roomName = roomName,
            creatorUserId = creatorUserId,
            encryptedKey = encryptedKey,
            createdAt = Date(),
            isActive = true,
            maxMembers = maxMembers
        )
        
        // 1. 先同步到网络
        try {
            val networkResult = networkSync.createRoomNetwork(
                roomId = roomId,
                roomName = roomName,
                creatorUserId = creatorUserId,
                encryptedKey = encryptedKey,
                maxMembers = maxMembers
            )
            
            if (networkResult.isSuccess) {
                Log.d(TAG, "Room created on network: $roomId")
            } else {
                Log.w(TAG, "Network room creation failed, saving locally only")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network error, saving room locally only", e)
        }
        
        // 2. 保存到本地数据库
        roomDao.insertRoom(room)
        
        // 3. 创建者自动加入房间
        val membership = RoomMember(
            roomId = roomId,
            userId = creatorUserId,
            joinedAt = Date(),
            isLocationSharingEnabled = true
        )
        roomMemberDao.insertMember(membership)
        
        // 注意：创建房间时memberIds已包含创建者ID，无需额外同步
        
        return@withContext room
    }
    
    /**
     * 加入房间（网络+本地）
     * Join a room with network sync
     */
    suspend fun joinRoom(roomId: String, userId: String): Boolean = withContext(Dispatchers.IO) {
        // 1. 先尝试从网络查找房间
        var room: ChatRoom? = null
        try {
            val networkResult = networkSync.getRoomByIdNetwork(roomId)
            if (networkResult.isSuccess) {
                val networkRoom = networkResult.getOrNull()
                if (networkRoom != null) {
                    Log.d(TAG, "Found room on network: $roomId")
                    // 同步房间到本地
                    room = ChatRoom(
                        roomId = networkRoom.roomId,
                        roomName = networkRoom.roomName,
                        creatorUserId = networkRoom.creatorUserId,
                        encryptedKey = networkRoom.encryptedKey,
                        createdAt = Date(),
                        isActive = networkRoom.isActive,
                        maxMembers = networkRoom.maxMembers
                    )
                    roomDao.insertRoom(room)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network room search failed", e)
        }
        
        // 2. 如果网络没找到，查本地
        if (room == null) {
            room = roomDao.getRoomById(roomId)
        }
        
        if (room == null || !room.isActive) {
            Log.w(TAG, "Room not found or inactive: $roomId")
            return@withContext false
        }
        
        // 检查房间是否已满
        val memberCount = roomMemberDao.getMemberCount(roomId)
        if (memberCount >= room.maxMembers) {
            Log.w(TAG, "Room is full: $roomId")
            return@withContext false
        }
        
        // 检查用户是否已在房间中（本地数据库）
        val existingMembership = roomMemberDao.getMembership(roomId, userId)
        if (existingMembership != null) {
            Log.d(TAG, "User already in room (local check): roomId=$roomId, userId=$userId")
            return@withContext true // 已经在房间中
        }
        
        // 3. 创建成员关系
        Log.d(TAG, "Adding user to room: roomId=$roomId, userId=$userId")
        val membership = RoomMember(
            roomId = roomId,
            userId = userId,
            joinedAt = Date(),
            isLocationSharingEnabled = true
        )
        val insertResult = roomMemberDao.insertMember(membership)
        Log.d(TAG, "Member inserted with result: $insertResult")
        
        // 4. 同步成员关系到网络（更新 memberIds）
        try {
            val networkResult = networkSync.joinRoomNetwork(roomId, userId)
            if (networkResult.isSuccess) {
                Log.d(TAG, "Membership synced to network (memberIds updated)")
            } else {
                Log.w(TAG, "Failed to sync membership to network")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network error while syncing membership", e)
        }
        
        return@withContext true
    }
    
    /**
     * 离开房间
     * Leave a room (不会删除房间，即使是最后一个成员)
     */
    suspend fun leaveRoom(roomId: String, userId: String) {
        // 1. 从本地删除成员关系
        roomMemberDao.removeMember(roomId, userId)
        
        // 2. 同步到网络（更新 memberIds）
        try {
            val networkResult = networkSync.leaveRoomNetwork(roomId, userId)
            if (networkResult.isSuccess) {
                Log.d(TAG, "Left room synced to network")
            } else {
                Log.w(TAG, "Failed to sync leave room to network")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network error while leaving room", e)
        }
        
        // 注意：房间会保留，即使没有成员。需要创建者手动删除房间。
    }
    
    /**
     * 从网络同步房间成员列表到本地
     * Sync room members from network to local database
     */
    suspend fun syncRoomMembersFromNetwork(roomId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            // 1. 从网络获取房间信息
            val networkResult = networkSync.getRoomByIdNetwork(roomId)
            if (!networkResult.isSuccess) {
                Log.w(TAG, "Failed to fetch room from network for sync")
                return@withContext false
            }
            
            val networkRoom = networkResult.getOrNull()
            if (networkRoom == null || networkRoom.memberIds.isEmpty()) {
                Log.d(TAG, "No members in network room or room not found")
                return@withContext false
            }
            
            // 2. 解析 memberIds
            val memberUserIds = networkRoom.memberIds.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            Log.d(TAG, "Syncing ${memberUserIds.size} members from network: $memberUserIds")
            
            // 3. 获取本地已有的成员
            val existingMembers = roomMemberDao.getMembersInRoomSync(roomId)
            val existingUserIds = existingMembers.map { it.userId }.toSet()
            
            // 4. 添加网络上有但本地没有的成员
            memberUserIds.forEach { userId ->
                if (userId !in existingUserIds) {
                    val newMember = RoomMember(
                        roomId = roomId,
                        userId = userId,
                        joinedAt = Date(),
                        isLocationSharingEnabled = true
                    )
                    roomMemberDao.insertMember(newMember)
                    Log.d(TAG, "Added new member from network: $userId")
                }
            }
            
            // 5. 删除本地有但网络上没有的成员（已离开）
            existingUserIds.forEach { userId ->
                if (userId !in memberUserIds) {
                    roomMemberDao.removeMember(roomId, userId)
                    Log.d(TAG, "Removed member no longer in network: $userId")
                }
            }
            
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing room members from network", e)
            return@withContext false
        }
    }
    
    /**
     * 获取房间成员列表
     * Get members in a room
     */
    fun getMembersInRoom(roomId: String): LiveData<List<RoomMember>> {
        return roomMemberDao.getMembersInRoom(roomId)
    }
    
    /**
     * 获取用户的房间成员关系列表
     * Get room memberships for a user
     */
    fun getRoomMembershipsForUser(userId: String): LiveData<List<RoomMember>> {
        return roomMemberDao.getRoomsForUser(userId)
    }
    
    /**
     * 从网络获取房间成员数量（直接从 MockAPI 的 memberIds）
     * Get member count from network (directly from MockAPI memberIds)
     */
    suspend fun getMemberCountFromNetwork(roomId: String): Int = withContext(Dispatchers.IO) {
        try {
            val networkResult = networkSync.getRoomByIdNetwork(roomId)
            if (!networkResult.isSuccess) {
                Log.w(TAG, "Failed to fetch room from network")
                return@withContext -1
            }
            
            val networkRoom = networkResult.getOrNull()
            if (networkRoom == null) {
                Log.w(TAG, "Room not found on network")
                return@withContext -1
            }
            
            // 解析 memberIds 并计数
            val memberCount = if (networkRoom.memberIds.isEmpty()) {
                0
            } else {
                networkRoom.memberIds.split(",").map { it.trim() }.filter { it.isNotEmpty() }.size
            }
            
            Log.d(TAG, "Network member count for room $roomId: $memberCount (memberIds: ${networkRoom.memberIds})")
            return@withContext memberCount
        } catch (e: Exception) {
            Log.e(TAG, "Error getting member count from network", e)
            return@withContext -1
        }
    }
    
    /**
     * 获取房间成员数量（从本地数据库）
     * Get member count in a room (from local database)
     */
    suspend fun getMemberCount(roomId: String): Int {
        return roomMemberDao.getMemberCount(roomId)
    }
    
    /**
     * 更新位置共享状态
     * Update location sharing status
     */
    suspend fun updateLocationSharingStatus(roomId: String, userId: String, enabled: Boolean) {
        roomMemberDao.updateLocationSharingStatus(roomId, userId, enabled)
    }
    
    /**
     * 解密房间密钥
     * Decrypt room key
     */
    fun getRoomKey(room: ChatRoom): String {
        return cryptoManager.decryptRoomKey(room.encryptedKey)
    }
    
    /**
     * 删除房间
     * Delete a room
     */
    suspend fun deleteRoom(room: ChatRoom) {
        roomDao.deleteRoom(room)
    }
    
    /**
     * 停用房间
     * Deactivate a room
     */
    suspend fun deactivateRoom(roomId: String) {
        roomDao.deactivateRoom(roomId)
    }
}

