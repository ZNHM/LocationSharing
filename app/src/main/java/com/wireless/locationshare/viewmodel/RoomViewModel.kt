package com.wireless.locationshare.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import android.util.Log
import com.wireless.locationshare.crypto.CryptoManager
import com.wireless.locationshare.data.AppDatabase
import com.wireless.locationshare.models.*
import com.wireless.locationshare.repository.LocationRepository
import com.wireless.locationshare.repository.RoomRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 房间界面ViewModel
 * Room activity ViewModel
 */
class RoomViewModel(application: Application) : AndroidViewModel(application) {
    
    private val TAG = "RoomViewModel"
    
    private val database = AppDatabase.getDatabase(application)
    private val cryptoManager = CryptoManager(application)
    
    private val roomRepository = RoomRepository(
        database.roomDao(),
        database.roomMemberDao(),
        cryptoManager
    )
    
    private val locationRepository = LocationRepository(
        database.encryptedLocationDao(),
        database.locationShareStateDao(),
        cryptoManager
    )
    
    private val userRepository = com.wireless.locationshare.repository.UserRepository(
        database.userDao(),
        cryptoManager
    )
    
    private val _currentRoom = MutableLiveData<ChatRoom?>()
    val currentRoom: LiveData<ChatRoom?> = _currentRoom
    
    private val _decryptedLocations = MutableLiveData<List<DecryptedLocation>>()
    val decryptedLocations: LiveData<List<DecryptedLocation>> = _decryptedLocations
    
    private val _locationsWithUserInfo = MutableLiveData<List<LocationWithUserInfo>>()
    val locationsWithUserInfo: LiveData<List<LocationWithUserInfo>> = _locationsWithUserInfo
    
    private val _members = MutableLiveData<List<RoomMember>>()
    val members: LiveData<List<RoomMember>> = _members
    
    // 从网络获取的成员数（直接来自 MockAPI）
    private val _memberCountFromNetwork = MutableLiveData<Int>()
    val memberCountFromNetwork: LiveData<Int> = _memberCountFromNetwork
    
    private var roomKey: String? = null
    
    // 保存 LiveData 和观察者，避免重复订阅和内存泄漏
    private var membersLiveData: LiveData<List<RoomMember>>? = null
    private var membersObserver: Observer<List<RoomMember>>? = null
    
    private var locationsLiveData: LiveData<List<EncryptedLocation>>? = null
    private var locationsObserver: Observer<List<EncryptedLocation>>? = null
    
    // 成员同步定时任务
    private var memberSyncJob: Job? = null
    private val MEMBER_SYNC_INTERVAL = 10000L // 10秒同步一次
    
    /**
     * 加载房间信息
     * Load room information
     */
    fun loadRoom(roomId: String) {
        viewModelScope.launch {
            val room = roomRepository.getRoomById(roomId)
            _currentRoom.value = room
            
            room?.let {
                roomKey = roomRepository.getRoomKey(it)
                loadMembers(roomId)
                loadLocations(roomId)
                
                // 立即从网络获取成员数并同步成员列表
                syncMembersFromNetwork(roomId)
                
                // 开始定期同步成员列表（每10秒更新网络成员数）
                startMemberSync(roomId)
            }
        }
    }
    
    /**
     * 确保用户在房间中（如果不在则自动加入）
     * Ensure user is in the room (auto join if not)
     */
    fun ensureUserInRoom(roomId: String, userId: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                // 尝试加入房间（如果已经在房间中会直接返回 true）
                val success = roomRepository.joinRoom(roomId, userId)
                Log.d(TAG, "Ensure user in room result: $success")
                
                // 立即同步成员数（从网络获取最新值）
                if (success) {
                    syncMembersFromNetwork(roomId)
                }
                
                onResult(success)
            } catch (e: Exception) {
                Log.e(TAG, "Error ensuring user in room", e)
                onResult(false)
            }
        }
    }
    
    /**
     * 从网络同步成员列表并获取最新成员数
     * Sync members from network and get latest member count
     */
    private suspend fun syncMembersFromNetwork(roomId: String) {
        try {
            // 1. 同步成员到本地
            val success = roomRepository.syncRoomMembersFromNetwork(roomId)
            if (success) {
                Log.d(TAG, "Successfully synced members from network")
            } else {
                Log.w(TAG, "Failed to sync members from network")
            }
            
            // 2. 直接从网络获取最新成员数
            val networkMemberCount = roomRepository.getMemberCountFromNetwork(roomId)
            if (networkMemberCount >= 0) {
                Log.d(TAG, "Network member count: $networkMemberCount")
                _memberCountFromNetwork.postValue(networkMemberCount)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing members", e)
        }
    }
    
    /**
     * 开始定期同步成员列表
     * Start periodic member sync
     */
    private fun startMemberSync(roomId: String) {
        // 取消之前的同步任务
        memberSyncJob?.cancel()
        
        // 创建新的同步任务
        memberSyncJob = viewModelScope.launch {
            while (isActive) {
                delay(MEMBER_SYNC_INTERVAL)
                syncMembersFromNetwork(roomId)
            }
        }
    }
    
    /**
     * 停止成员同步
     * Stop member sync
     */
    fun stopMemberSync() {
        memberSyncJob?.cancel()
        memberSyncJob = null
    }
    
    /**
     * 加载房间成员
     * Load room members
     */
    private fun loadMembers(roomId: String) {
        Log.d(TAG, "loadMembers called for roomId: $roomId")
        
        // 移除旧的观察者
        membersLiveData?.let { oldLiveData ->
            membersObserver?.let { observer ->
                oldLiveData.removeObserver(observer)
            }
        }
        
        // 创建新的观察者
        membersObserver = Observer { members ->
            Log.d(TAG, "Members LiveData updated: ${members.size} members")
            members.forEach { member ->
                Log.d(TAG, "  - Member in ViewModel: userId=${member.userId}")
            }
            _members.postValue(members)
        }
        
        // 观察新的 LiveData
        membersLiveData = roomRepository.getMembersInRoom(roomId)
        membersLiveData?.observeForever(membersObserver!!)
    }
    
    /**
     * 加载并解密位置数据
     * Load and decrypt location data
     */
    private fun loadLocations(roomId: String) {
        Log.d(TAG, "loadLocations called for roomId: $roomId")
        
        // 移除旧的观察者
        locationsLiveData?.let { oldLiveData ->
            locationsObserver?.let { observer ->
                oldLiveData.removeObserver(observer)
            }
        }
        
        // 创建新的观察者
        locationsObserver = Observer { encryptedLocations ->
            Log.d(TAG, "Locations LiveData updated: ${encryptedLocations.size} encrypted locations")
            viewModelScope.launch {
                val key = roomKey ?: return@launch
                val decrypted = encryptedLocations.mapNotNull { encrypted ->
                    try {
                        locationRepository.decryptLocation(encrypted, key)
                    } catch (e: Exception) {
                        null // 解密失败时跳过
                    }
                }
                Log.d(TAG, "Decrypted ${decrypted.size} locations successfully")
                _decryptedLocations.postValue(decrypted)
                
                // 加载带用户信息的位置列表
                loadLocationsWithUserInfo(decrypted)
            }
        }
        
        // 观察新的 LiveData
        locationsLiveData = locationRepository.getLocationsInRoom(roomId)
        locationsLiveData?.observeForever(locationsObserver!!)
    }
    
    /**
     * 加载带用户信息的位置列表
     * Load locations with user information
     */
    private suspend fun loadLocationsWithUserInfo(locations: List<DecryptedLocation>) {
        // 按用户ID分组，每个用户只保留最新的位置
        val latestLocationsByUser = locations
            .groupBy { it.userId }
            .mapValues { (_, userLocations) ->
                // 每个用户的位置列表，按时间戳降序排序，取第一个（最新的）
                userLocations.maxByOrNull { it.timestamp.time }
            }
            .values
            .filterNotNull()
        
        val locationsWithInfo = latestLocationsByUser.mapNotNull { location ->
            try {
                val user = userRepository.getUserById(location.userId)
                if (user != null) {
                    LocationWithUserInfo(
                        userId = location.userId,
                        userName = user.userName,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        altitude = location.altitude,
                        accuracy = location.accuracy,
                        timestamp = location.timestamp
                    )
                } else {
                    // 如果找不到用户，使用 userId 作为用户名
                    LocationWithUserInfo(
                        userId = location.userId,
                        userName = "用户 ${location.userId.take(6)}",
                        latitude = location.latitude,
                        longitude = location.longitude,
                        altitude = location.altitude,
                        accuracy = location.accuracy,
                        timestamp = location.timestamp
                    )
                }
            } catch (e: Exception) {
                null
            }
        }
        _locationsWithUserInfo.postValue(locationsWithInfo)
    }
    
    /**
     * 获取房间成员数量
     * Get member count
     */
    fun getMemberCount(roomId: String, onResult: (Int) -> Unit) {
        viewModelScope.launch {
            val count = roomRepository.getMemberCount(roomId)
            onResult(count)
        }
    }
    
    /**
     * 离开房间
     * Leave room
     */
    fun leaveRoom(roomId: String, userId: String, onComplete: () -> Unit) {
        viewModelScope.launch {
            roomRepository.leaveRoom(roomId, userId)
            
            // 离开房间后，立即同步成员数（让其他用户看到最新的成员数）
            // 注意：当前用户已经离开，所以这里不会影响自己的界面
            syncMembersFromNetwork(roomId)
            
            onComplete()
        }
    }
    
    /**
     * 更新位置共享状态
     * Update location sharing status
     */
    fun updateLocationSharingStatus(roomId: String, userId: String, enabled: Boolean) {
        viewModelScope.launch {
            roomRepository.updateLocationSharingStatus(roomId, userId, enabled)
            locationRepository.setLocationSharing(userId, roomId, enabled)
        }
    }
    
    /**
     * 获取特定用户的最新位置
     * Get latest location for a specific user
     */
    fun getLatestLocationForUser(roomId: String, userId: String, onResult: (DecryptedLocation?) -> Unit) {
        viewModelScope.launch {
            val encrypted = locationRepository.getLatestLocationForUser(roomId, userId)
            if (encrypted != null && roomKey != null) {
                try {
                    val decrypted = locationRepository.decryptLocation(encrypted, roomKey!!)
                    onResult(decrypted)
                } catch (e: Exception) {
                    onResult(null)
                }
            } else {
                onResult(null)
            }
        }
    }
    
    /**
     * 删除房间（只有创建者可以删除）
     * Delete room (only creator can delete)
     */
    fun deleteRoom(roomId: String, onComplete: () -> Unit) {
        viewModelScope.launch {
            roomRepository.deactivateRoom(roomId)
            onComplete()
        }
    }
    
    /**
     * 清理资源，移除观察者
     * Clean up resources and remove observers
     */
    override fun onCleared() {
        super.onCleared()
        
        // 停止成员同步
        stopMemberSync()
        
        // 移除成员 LiveData 观察者
        membersLiveData?.let { liveData ->
            membersObserver?.let { observer ->
                liveData.removeObserver(observer)
            }
        }
        
        // 移除位置 LiveData 观察者
        locationsLiveData?.let { liveData ->
            locationsObserver?.let { observer ->
                liveData.removeObserver(observer)
            }
        }
    }
}

