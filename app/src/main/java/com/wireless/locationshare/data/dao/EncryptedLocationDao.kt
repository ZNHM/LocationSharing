package com.wireless.locationshare.data.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.wireless.locationshare.models.EncryptedLocation
import java.util.Date

/**
 * 加密位置数据访问对象
 * Data Access Object for EncryptedLocation entity
 */
@Dao
interface EncryptedLocationDao {
    
    @Query("SELECT * FROM encrypted_locations WHERE roomId = :roomId ORDER BY timestamp DESC")
    fun getLocationsInRoom(roomId: String): LiveData<List<EncryptedLocation>>
    
    @Query("SELECT * FROM encrypted_locations WHERE roomId = :roomId AND userId = :userId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestLocationForUser(roomId: String, userId: String): EncryptedLocation?
    
    @Query("SELECT * FROM encrypted_locations WHERE roomId = :roomId ORDER BY timestamp DESC")
    suspend fun getLocationsInRoomSync(roomId: String): List<EncryptedLocation>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocation(location: EncryptedLocation): Long
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocations(locations: List<EncryptedLocation>): List<Long>
    
    @Delete
    suspend fun deleteLocation(location: EncryptedLocation): Int
    
    @Query("DELETE FROM encrypted_locations WHERE roomId = :roomId")
    suspend fun deleteAllLocationsInRoom(roomId: String): Int
    
    @Query("DELETE FROM encrypted_locations WHERE timestamp < :expiryDate")
    suspend fun deleteExpiredLocations(expiryDate: Date): Int
    
    @Query("SELECT * FROM encrypted_locations WHERE isSynced = 0")
    suspend fun getUnsyncedLocations(): List<EncryptedLocation>
    
    @Query("UPDATE encrypted_locations SET isSynced = 1 WHERE id = :id")
    suspend fun markAsSynced(id: Long): Int
}

