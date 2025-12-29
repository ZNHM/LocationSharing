package com.wireless.locationshare.data.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.wireless.locationshare.models.ChatRoom

/**
 * 房间数据访问对象
 * Data Access Object for ChatRoom entity
 */
@Dao
interface RoomDao {
    
    @Query("SELECT * FROM rooms WHERE isActive = 1 ORDER BY createdAt DESC")
    fun getAllActiveRooms(): LiveData<List<ChatRoom>>
    
    @Query("""
        SELECT * FROM rooms 
        WHERE isActive = 1 
        AND creatorUserId = :userId
        ORDER BY createdAt DESC
    """)
    fun getRoomsCreatedByUserLive(userId: String): LiveData<List<ChatRoom>>
    
    @Query("""
        SELECT DISTINCT r.* FROM rooms r
        INNER JOIN room_members rm ON r.roomId = rm.roomId
        WHERE r.isActive = 1 AND rm.userId = :userId
        ORDER BY r.createdAt DESC
    """)
    fun getRoomsJoinedByUser(userId: String): LiveData<List<ChatRoom>>
    
    @Query("SELECT * FROM rooms WHERE roomId = :roomId")
    suspend fun getRoomById(roomId: String): ChatRoom?
    
    @Query("SELECT * FROM rooms WHERE roomId = :roomId")
    fun getRoomByIdLive(roomId: String): LiveData<ChatRoom?>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoom(room: ChatRoom): Long
    
    @Update
    suspend fun updateRoom(room: ChatRoom): Int
    
    @Delete
    suspend fun deleteRoom(room: ChatRoom): Int
    
    @Query("UPDATE rooms SET isActive = 0 WHERE roomId = :roomId")
    suspend fun deactivateRoom(roomId: String): Int
    
    @Query("SELECT * FROM rooms WHERE creatorUserId = :userId AND isActive = 1")
    fun getRoomsCreatedByUser(userId: String): LiveData<List<ChatRoom>>
}

