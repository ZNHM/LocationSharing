package com.wireless.locationshare.repository

import android.util.Log
import androidx.lifecycle.LiveData
import com.wireless.locationshare.crypto.CryptoManager
import com.wireless.locationshare.crypto.EncryptedData
import com.wireless.locationshare.data.dao.EncryptedLocationDao
import com.wireless.locationshare.data.dao.LocationShareStateDao
import com.wireless.locationshare.models.DecryptedLocation
import com.wireless.locationshare.models.EncryptedLocation
import com.wireless.locationshare.models.LocationShareState
import com.wireless.locationshare.privacy.DifferentialPrivacyManager
import com.wireless.locationshare.privacy.PrivacyLevel
import java.util.*

/**
 * 位置数据仓库
 * Repository for location management
 */
class LocationRepository(
    private val encryptedLocationDao: EncryptedLocationDao,
    private val locationShareStateDao: LocationShareStateDao,
    private val cryptoManager: CryptoManager
) {
    
    private val TAG = "LocationRepository"
    private val dpManager = DifferentialPrivacyManager()
    
    /**
     * 保存加密的位置数据（带差分隐私保护）
     * Save encrypted location with differential privacy protection
     */
    suspend fun saveEncryptedLocation(
        userId: String,
        roomId: String,
        latitude: Double,
        longitude: Double,
        altitude: Double? = null,
        accuracy: Float? = null,
        roomKey: String,
        privacyLevel: PrivacyLevel = PrivacyLevel.BALANCED
    ): EncryptedLocation {
        // 1. 添加差分隐私噪声（第一层保护）
        val (noisyLatitude, noisyLongitude) = dpManager.addLocationNoise(
            latitude, longitude, privacyLevel
        )
        
        Log.d(TAG, "DP applied: original=(${latitude}, ${longitude}) -> noisy=(${noisyLatitude}, ${noisyLongitude}), level=${privacyLevel.displayName}")
        
        // 2. 加密带噪声的位置数据（第二层保护）
        val encryptedLat = cryptoManager.encryptDouble(noisyLatitude, roomKey)
        val encryptedLng = cryptoManager.encryptDouble(noisyLongitude, roomKey)
        val encryptedAlt = altitude?.let { cryptoManager.encryptDouble(it, roomKey) }
        val encryptedAcc = accuracy?.let { cryptoManager.encryptFloat(it, roomKey) }
        
        val encryptedLocation = EncryptedLocation(
            userId = userId,
            roomId = roomId,
            encryptedLatitude = encryptedLat.ciphertext,
            encryptedLongitude = encryptedLng.ciphertext,
            encryptedAltitude = encryptedAlt?.ciphertext,
            encryptedAccuracy = encryptedAcc?.ciphertext,
            nonce = encryptedLat.nonce,
            timestamp = Date(),
            isSynced = false
        )
        
        encryptedLocationDao.insertLocation(encryptedLocation)
        return encryptedLocation
    }
    
    /**
     * 解密位置数据
     * Decrypt location
     */
    fun decryptLocation(encryptedLocation: EncryptedLocation, roomKey: String): DecryptedLocation {
        val encryptedLat = EncryptedData(encryptedLocation.encryptedLatitude, encryptedLocation.nonce)
        val encryptedLng = EncryptedData(encryptedLocation.encryptedLongitude, encryptedLocation.nonce)
        
        val latitude = cryptoManager.decryptDouble(encryptedLat, roomKey)
        val longitude = cryptoManager.decryptDouble(encryptedLng, roomKey)
        
        val altitude = encryptedLocation.encryptedAltitude?.let {
            val encryptedAlt = EncryptedData(it, encryptedLocation.nonce)
            cryptoManager.decryptDouble(encryptedAlt, roomKey)
        }
        
        val accuracy = encryptedLocation.encryptedAccuracy?.let {
            val encryptedAcc = EncryptedData(it, encryptedLocation.nonce)
            cryptoManager.decryptFloat(encryptedAcc, roomKey)
        }
        
        return DecryptedLocation(
            userId = encryptedLocation.userId,
            roomId = encryptedLocation.roomId,
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            accuracy = accuracy,
            timestamp = encryptedLocation.timestamp
        )
    }
    
    /**
     * 获取房间内的所有加密位置
     * Get locations in room
     */
    fun getLocationsInRoom(roomId: String): LiveData<List<EncryptedLocation>> {
        return encryptedLocationDao.getLocationsInRoom(roomId)
    }
    
    /**
     * 获取用户最新的位置
     * Get latest location for user
     */
    suspend fun getLatestLocationForUser(roomId: String, userId: String): EncryptedLocation? {
        return encryptedLocationDao.getLatestLocationForUser(roomId, userId)
    }
    
    /**
     * 删除房间内的所有位置数据
     * Delete all locations in room
     */
    suspend fun deleteAllLocationsInRoom(roomId: String) {
        encryptedLocationDao.deleteAllLocationsInRoom(roomId)
    }
    
    /**
     * 删除过期的位置数据
     * Delete expired locations
     */
    suspend fun deleteExpiredLocations(expiryDate: Date) {
        encryptedLocationDao.deleteExpiredLocations(expiryDate)
    }
    
    /**
     * 获取位置共享状态
     * Get location share state
     */
    suspend fun getLocationShareState(userId: String, roomId: String): LocationShareState? {
        return locationShareStateDao.getState(userId, roomId)
    }
    
    /**
     * 获取位置共享状态LiveData
     * Get location share state LiveData
     */
    fun getLocationShareStateLive(userId: String, roomId: String): LiveData<LocationShareState?> {
        return locationShareStateDao.getStateLive(userId, roomId)
    }
    
    /**
     * 更新位置共享状态
     * Update location share state
     */
    suspend fun updateLocationShareState(state: LocationShareState) {
        locationShareStateDao.insertState(state)
    }
    
    /**
     * 启用/停用位置共享
     * Enable/disable location sharing
     */
    suspend fun setLocationSharing(userId: String, roomId: String, isSharing: Boolean) {
        val existingState = locationShareStateDao.getState(userId, roomId)
        
        if (existingState != null) {
            locationShareStateDao.updateSharingStatus(userId, roomId, isSharing)
        } else {
            val newState = LocationShareState(
                userId = userId,
                roomId = roomId,
                isSharing = isSharing,
                lastUpdateTime = Date()
            )
            locationShareStateDao.insertState(newState)
        }
    }
    
    /**
     * 获取房间内所有的位置共享状态
     * Get location share states in room
     */
    fun getStatesInRoom(roomId: String): LiveData<List<LocationShareState>> {
        return locationShareStateDao.getStatesInRoom(roomId)
    }
    
    /**
     * 获取未同步的位置数据
     * Get unsynced locations
     */
    suspend fun getUnsyncedLocations(): List<EncryptedLocation> {
        return encryptedLocationDao.getUnsyncedLocations()
    }
    
    /**
     * 标记位置数据为已同步
     * Mark location as synced
     */
    suspend fun markLocationAsSynced(locationId: Long) {
        encryptedLocationDao.markAsSynced(locationId)
    }
}

