package com.wireless.locationshare.network

import com.wireless.locationshare.models.ChatRoom
import com.wireless.locationshare.models.EncryptedLocation
import com.wireless.locationshare.models.RoomMember
import retrofit2.Response
import retrofit2.http.*

/**
 * API服务接口 - MockAPI版本
 * API service interface for MockAPI
 */
interface ApiService {
    
    // ==================== 用户管理 API ====================
    
    /**
     * 注册新用户（创建）
     */
    @POST("users")
    suspend fun createUser(@Body user: UserNetwork): Response<UserNetwork>
    
    /**
     * 查询所有用户（MockAPI会返回列表）
     */
    @GET("users")
    suspend fun getAllUsers(): Response<List<UserNetwork>>
    
    /**
     * 通过用户名查找（客户端筛选）
     */
    @GET("users")
    suspend fun searchUsers(@Query("userName") userName: String): Response<List<UserNetwork>>
    
    // ==================== 房间管理 API ====================
    
    /**
     * 创建房间
     */
    @POST("rooms")
    suspend fun createNetworkRoom(@Body room: RoomNetwork): Response<RoomNetwork>
    
    /**
     * 获取所有房间
     */
    @GET("rooms")
    suspend fun getAllRooms(): Response<List<RoomNetwork>>
    
    /**
     * 通过房间ID查找（客户端筛选）
     */
    @GET("rooms")
    suspend fun searchRooms(@Query("roomId") roomId: String): Response<List<RoomNetwork>>
    
    /**
     * 更新房间（用于添加成员等操作）
     */
    @PUT("rooms/{id}")
    suspend fun updateRoom(@Path("id") id: String, @Body room: RoomNetwork): Response<RoomNetwork>
    
    // ==================== 原有位置相关 API（保留，暂不使用） ====================
    
    /**
     * 创建房间
     * Create a room
     */
    @POST("api/rooms")
    suspend fun createRoom(@Body room: ChatRoom): Response<ChatRoom>
    
    /**
     * 获取房间信息
     * Get room information
     */
    @GET("api/rooms/{roomId}")
    suspend fun getRoom(@Path("roomId") roomId: String): Response<ChatRoom>
    
    /**
     * 加入房间
     * Join a room
     */
    @POST("api/rooms/{roomId}/members")
    suspend fun joinRoom(
        @Path("roomId") roomId: String,
        @Body member: RoomMember
    ): Response<RoomMember>
    
    /**
     * 离开房间
     * Leave a room
     */
    @DELETE("api/rooms/{roomId}/members/{userId}")
    suspend fun leaveRoom(
        @Path("roomId") roomId: String,
        @Path("userId") userId: String
    ): Response<Unit>
    
    /**
     * 获取房间成员列表
     * Get room members
     */
    @GET("api/rooms/{roomId}/members")
    suspend fun getRoomMembers(@Path("roomId") roomId: String): Response<List<RoomMember>>
    
    /**
     * 上传加密的位置数据
     * Upload encrypted location
     */
    @POST("api/locations")
    suspend fun uploadLocation(@Body location: EncryptedLocation): Response<EncryptedLocation>
    
    /**
     * 批量上传加密的位置数据
     * Batch upload encrypted locations
     */
    @POST("api/locations/batch")
    suspend fun uploadLocations(@Body locations: List<EncryptedLocation>): Response<List<EncryptedLocation>>
    
    /**
     * 获取房间内的位置数据
     * Get locations in a room
     */
    @GET("api/rooms/{roomId}/locations")
    suspend fun getRoomLocations(
        @Path("roomId") roomId: String,
        @Query("since") since: Long? = null
    ): Response<List<EncryptedLocation>>
    
    /**
     * 获取用户最新位置
     * Get user's latest location
     */
    @GET("api/rooms/{roomId}/locations/{userId}/latest")
    suspend fun getUserLatestLocation(
        @Path("roomId") roomId: String,
        @Path("userId") userId: String
    ): Response<EncryptedLocation>
    
    /**
     * 心跳检测
     * Heartbeat
     */
    @POST("api/heartbeat")
    suspend fun heartbeat(@Body data: Map<String, String>): Response<Unit>
}

