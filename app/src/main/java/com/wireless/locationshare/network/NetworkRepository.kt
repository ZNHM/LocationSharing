package com.wireless.locationshare.network

import android.util.Log
import java.text.SimpleDateFormat
import java.util.*

/**
 * 网络同步Repository
 * Handles all network synchronization with MockAPI
 */
class NetworkSyncRepository(private val apiService: ApiService) {
    
    private val TAG = "NetworkSync"
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    
    // ==================== 用户网络操作 ====================
    
    /**
     * 网络注册用户
     */
    suspend fun registerUserNetwork(
        userId: String,
        userName: String,
        passwordHash: String,
        publicKey: String,
        privateKey: String
    ): Result<UserNetwork> {
        return try {
            Log.d(TAG, "准备网络注册 - userId: $userId, userName: $userName")
            
            val user = UserNetwork(
                userId = userId,
                userName = userName,
                passwordHash = passwordHash,
                publicKey = publicKey,
                privateKey = privateKey,
                createdAt = dateFormat.format(Date())
            )
            
            Log.d(TAG, "发送注册请求到: ${apiService.javaClass.name}")
            val response = apiService.createUser(user)
            
            Log.d(TAG, "收到响应 - Code: ${response.code()}, Success: ${response.isSuccessful}")
            
            if (response.isSuccessful && response.body() != null) {
                Log.d(TAG, "User registered successfully: ${response.body()}")
                Result.success(response.body()!!)
            } else {
                val errorBody = response.errorBody()?.string()
                Log.e(TAG, "Failed to register user: ${response.code()}, Error: $errorBody")
                Result.failure(Exception("注册失败: ${response.code()} - $errorBody"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error during registration: ${e.javaClass.simpleName}", e)
            Log.e(TAG, "Error message: ${e.message}")
            e.printStackTrace()
            Result.failure(e)
        }
    }
    
    /**
     * 通过用户名查找用户
     */
    suspend fun getUserByNameNetwork(userName: String): Result<UserNetwork?> {
        return try {
            val response = apiService.getAllUsers()
            if (response.isSuccessful) {
                val users = response.body() ?: emptyList()
                val user = users.find { it.userName == userName }
                Result.success(user)
            } else {
                Result.failure(Exception("查询失败: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error during user search", e)
            Result.failure(e)
        }
    }
    
    /**
     * 通过用户ID查找用户
     */
    suspend fun getUserByIdNetwork(userId: String): Result<UserNetwork?> {
        return try {
            val response = apiService.getAllUsers()
            if (response.isSuccessful) {
                val users = response.body() ?: emptyList()
                val user = users.find { it.userId == userId }
                Result.success(user)
            } else {
                Result.failure(Exception("查询失败: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error during user search", e)
            Result.failure(e)
        }
    }
    
    // ==================== 房间网络操作 ====================
    
    /**
     * 网络创建房间（创建者自动加入，memberIds包含创建者ID）
     */
    suspend fun createRoomNetwork(
        roomId: String,
        roomName: String,
        creatorUserId: String,
        encryptedKey: String,
        maxMembers: Int
    ): Result<RoomNetwork> {
        return try {
            val room = RoomNetwork(
                roomId = roomId,
                roomName = roomName,
                creatorUserId = creatorUserId,
                encryptedKey = encryptedKey,
                createdAt = dateFormat.format(Date()),
                isActive = true,
                maxMembers = maxMembers,
                memberIds = creatorUserId  // 创建者自动加入
            )
            
            val response = apiService.createNetworkRoom(room)
            if (response.isSuccessful && response.body() != null) {
                Log.d(TAG, "Room created successfully: ${response.body()}")
                Result.success(response.body()!!)
            } else {
                Result.failure(Exception("创建房间失败: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error during room creation", e)
            Result.failure(e)
        }
    }
    
    /**
     * 通过房间ID查找房间
     */
    suspend fun getRoomByIdNetwork(roomId: String): Result<RoomNetwork?> {
        return try {
            val response = apiService.getAllRooms()
            if (response.isSuccessful) {
                val rooms = response.body() ?: emptyList()
                val room = rooms.find { it.roomId == roomId && it.isActive }
                Result.success(room)
            } else {
                Result.failure(Exception("查询失败: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error during room search", e)
            Result.failure(e)
        }
    }
    
    /**
     * 获取用户创建的所有房间
     */
    suspend fun getRoomsCreatedByUserNetwork(userId: String): Result<List<RoomNetwork>> {
        return try {
            val response = apiService.getAllRooms()
            if (response.isSuccessful) {
                val rooms = response.body() ?: emptyList()
                val userRooms = rooms.filter { it.creatorUserId == userId && it.isActive }
                Result.success(userRooms)
            } else {
                Result.failure(Exception("查询失败: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error during rooms search", e)
            Result.failure(e)
        }
    }
    
    // ==================== 房间成员网络操作（使用 memberIds 字段）====================
    
    /**
     * 加入房间（更新房间的 memberIds 字段）
     */
    suspend fun joinRoomNetwork(roomId: String, userId: String): Result<Boolean> {
        return try {
            // 1. 获取所有房间，找到目标房间
            val roomsResponse = apiService.getAllRooms()
            if (!roomsResponse.isSuccessful) {
                return Result.failure(Exception("查询房间失败: ${roomsResponse.code()}"))
            }
            
            val allRooms = roomsResponse.body() ?: emptyList()
            val targetRoom = allRooms.find { it.roomId == roomId }
            
            if (targetRoom == null) {
                return Result.failure(Exception("房间不存在"))
            }
            
            // 2. 检查用户是否已在房间中
            val currentMembers = if (targetRoom.memberIds.isNotEmpty()) {
                targetRoom.memberIds.split(",").map { it.trim() }
            } else {
                emptyList()
            }
            
            if (userId in currentMembers) {
                Log.d(TAG, "User already in room")
                return Result.success(true)
            }
            
            // 3. 添加用户到 memberIds
            val newMemberIds = if (targetRoom.memberIds.isEmpty()) {
                userId
            } else {
                "${targetRoom.memberIds},$userId"
            }
            
            val updatedRoom = targetRoom.copy(memberIds = newMemberIds)
            
            // 4. 更新房间
            val updateResponse = apiService.updateRoom(targetRoom.id ?: "", updatedRoom)
            if (updateResponse.isSuccessful) {
                Log.d(TAG, "User $userId joined room $roomId successfully")
                Result.success(true)
            } else {
                Result.failure(Exception("更新房间失败: ${updateResponse.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error during join room", e)
            Result.failure(e)
        }
    }
    
    /**
     * 离开房间（更新房间的 memberIds 字段）
     */
    suspend fun leaveRoomNetwork(roomId: String, userId: String): Result<Boolean> {
        return try {
            // 1. 获取所有房间，找到目标房间
            val roomsResponse = apiService.getAllRooms()
            if (!roomsResponse.isSuccessful) {
                return Result.failure(Exception("查询房间失败: ${roomsResponse.code()}"))
            }
            
            val allRooms = roomsResponse.body() ?: emptyList()
            val targetRoom = allRooms.find { it.roomId == roomId }
            
            if (targetRoom == null) {
                return Result.failure(Exception("房间不存在"))
            }
            
            // 2. 从 memberIds 中移除用户
            val currentMembers = if (targetRoom.memberIds.isNotEmpty()) {
                targetRoom.memberIds.split(",").map { it.trim() }
            } else {
                emptyList()
            }
            
            if (userId !in currentMembers) {
                Log.d(TAG, "User not in room")
                return Result.success(true)
            }
            
            // 3. 更新 memberIds（移除用户）
            val newMembers = currentMembers.filter { it != userId }
            val newMemberIds = newMembers.joinToString(",")
            
            val updatedRoom = targetRoom.copy(memberIds = newMemberIds)
            
            // 4. 更新房间
            val updateResponse = apiService.updateRoom(targetRoom.id ?: "", updatedRoom)
            if (updateResponse.isSuccessful) {
                Log.d(TAG, "User $userId left room $roomId successfully")
                Result.success(true)
            } else {
                Result.failure(Exception("更新房间失败: ${updateResponse.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error during leave room", e)
            Result.failure(e)
        }
    }
    
    /**
     * 获取用户的所有房间（创建的+加入的，通过 memberIds 判断）
     */
    suspend fun getAllUserRoomsNetwork(userId: String): Result<List<RoomNetwork>> {
        return try {
            // 获取所有活跃房间
            val roomsResponse = apiService.getAllRooms()
            if (!roomsResponse.isSuccessful) {
                return Result.failure(Exception("查询房间失败"))
            }
            val allRooms = roomsResponse.body() ?: emptyList()
            
            // 筛选：用户创建的 或 memberIds 中包含用户ID的房间
            val userRooms = allRooms.filter { room ->
                if (!room.isActive) return@filter false
                
                // 是创建者
                if (room.creatorUserId == userId) return@filter true
                
                // 或在成员列表中
                val members = if (room.memberIds.isNotEmpty()) {
                    room.memberIds.split(",").map { it.trim() }
                } else {
                    emptyList()
                }
                userId in members
            }
            
            Log.d(TAG, "Found ${userRooms.size} rooms for user $userId")
            Result.success(userRooms)
        } catch (e: Exception) {
            Log.e(TAG, "Network error during get user rooms", e)
            Result.failure(e)
        }
    }
}
