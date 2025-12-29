package com.wireless.locationshare.data.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.wireless.locationshare.models.LocationShareState

/**
 * 位置共享状态数据访问对象
 * Data Access Object for LocationShareState entity
 */
@Dao
interface LocationShareStateDao {
    
    @Query("SELECT * FROM location_share_states WHERE userId = :userId AND roomId = :roomId")
    suspend fun getState(userId: String, roomId: String): LocationShareState?
    
    @Query("SELECT * FROM location_share_states WHERE userId = :userId AND roomId = :roomId")
    fun getStateLive(userId: String, roomId: String): LiveData<LocationShareState?>
    
    @Query("SELECT * FROM location_share_states WHERE roomId = :roomId")
    fun getStatesInRoom(roomId: String): LiveData<List<LocationShareState>>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertState(state: LocationShareState): Long
    
    @Update
    suspend fun updateState(state: LocationShareState): Int
    
    @Delete
    suspend fun deleteState(state: LocationShareState): Int
    
    @Query("DELETE FROM location_share_states WHERE roomId = :roomId")
    suspend fun deleteStatesInRoom(roomId: String): Int
    
    @Query("UPDATE location_share_states SET isSharing = :isSharing WHERE userId = :userId AND roomId = :roomId")
    suspend fun updateSharingStatus(userId: String, roomId: String, isSharing: Boolean): Int
}

