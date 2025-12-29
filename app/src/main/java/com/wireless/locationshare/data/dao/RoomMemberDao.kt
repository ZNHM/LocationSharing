package com.wireless.locationshare.data.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.wireless.locationshare.models.RoomMember

/**
 * 房间成员数据访问对象
 * Data Access Object for RoomMember entity
 */
@Dao
interface RoomMemberDao {
    
    @Query("SELECT * FROM room_members WHERE roomId = :roomId")
    fun getMembersInRoom(roomId: String): LiveData<List<RoomMember>>
    
    @Query("SELECT * FROM room_members WHERE roomId = :roomId")
    suspend fun getMembersInRoomSync(roomId: String): List<RoomMember>
    
    @Query("SELECT * FROM room_members WHERE userId = :userId")
    fun getRoomsForUser(userId: String): LiveData<List<RoomMember>>
    
    @Query("SELECT * FROM room_members WHERE roomId = :roomId AND userId = :userId")
    suspend fun getMembership(roomId: String, userId: String): RoomMember?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMember(member: RoomMember): Long
    
    @Delete
    suspend fun deleteMember(member: RoomMember): Int
    
    @Query("DELETE FROM room_members WHERE roomId = :roomId AND userId = :userId")
    suspend fun removeMember(roomId: String, userId: String): Int
    
    @Query("SELECT COUNT(*) FROM room_members WHERE roomId = :roomId")
    suspend fun getMemberCount(roomId: String): Int
    
    @Query("UPDATE room_members SET isLocationSharingEnabled = :enabled WHERE roomId = :roomId AND userId = :userId")
    suspend fun updateLocationSharingStatus(roomId: String, userId: String, enabled: Boolean): Int
}

