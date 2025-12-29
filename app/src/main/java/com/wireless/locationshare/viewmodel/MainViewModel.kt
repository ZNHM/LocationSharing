package com.wireless.locationshare.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.viewModelScope
import com.wireless.locationshare.crypto.CryptoManager
import com.wireless.locationshare.data.AppDatabase
import com.wireless.locationshare.models.ChatRoom
import com.wireless.locationshare.models.RoomMember
import com.wireless.locationshare.models.User
import com.wireless.locationshare.repository.RoomRepository
import com.wireless.locationshare.repository.UserRepository
import com.wireless.locationshare.utils.UserPreferences
import kotlinx.coroutines.launch

/**
 * 主界面ViewModel
 * Main activity ViewModel
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    
    private val TAG = "MainViewModel"
    
    private val database = AppDatabase.getDatabase(application)
    private val cryptoManager = CryptoManager(application)
    private val userPreferences = UserPreferences(application)
    
    private val userRepository = UserRepository(database.userDao(), cryptoManager)
    private val roomRepository = RoomRepository(
        database.roomDao(),
        database.roomMemberDao(),
        cryptoManager
    )
    
    private var currentUser: User? = null
    private val _myRooms = MediatorLiveData<List<ChatRoom>>()
    val myRooms: LiveData<List<ChatRoom>> = _myRooms
    
    private var createdRooms: LiveData<List<ChatRoom>>? = null
    private var joinedRooms: LiveData<List<ChatRoom>>? = null
    
    /**
     * 检查用户是否已登录
     * Check if user is logged in
     */
    fun isUserLoggedIn(): Boolean {
        return userPreferences.isUserLoggedIn()
    }
    
    /**
     * 自动登录（从持久化存储加载）
     * Auto login from persistent storage
     */
    fun autoLogin(onComplete: (User) -> Unit) {
        viewModelScope.launch {
            val userId = userPreferences.getCurrentUserId()
            val userName = userPreferences.getCurrentUserName()
            
            if (userId != null && userName != null) {
                // 从数据库加载用户
                var user = userRepository.getUserById(userId)
                if (user == null) {
                    // 数据库中没有，重新创建
                    user = userRepository.createUserWithId(userId, userName)
                }
                currentUser = user
                onComplete(user)
            }
        }
    }
    
    /**
     * 加载当前用户的所有房间（创建的+加入的）
     * Load all rooms for current user (created + joined)
     */
    fun loadMyRooms() {
        val user = currentUser ?: return
        
        // 获取创建的房间
        createdRooms = roomRepository.getRoomsCreatedByUser(user.userId)
        _myRooms.addSource(createdRooms!!) { created ->
            mergeRooms(created, joinedRooms?.value)
        }
        
        // 获取加入的房间
        joinedRooms = roomRepository.getRoomsJoinedByUser(user.userId)
        _myRooms.addSource(joinedRooms!!) { joined ->
            mergeRooms(createdRooms?.value, joined)
        }
    }
    
    /**
     * 合并创建的房间和加入的房间，去重并排序
     * Merge created and joined rooms, deduplicate and sort
     */
    private fun mergeRooms(created: List<ChatRoom>?, joined: List<ChatRoom>?) {
        val allRooms = mutableSetOf<ChatRoom>()
        created?.let { allRooms.addAll(it) }
        joined?.let { allRooms.addAll(it) }
        
        // 按创建时间倒序排列
        val sortedRooms = allRooms.sortedByDescending { it.createdAt }
        _myRooms.value = sortedRooms
    }
    
    /**
     * 注册新用户
     * Register a new user
     */
    fun registerUser(userName: String, password: String, onSuccess: (User) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                Log.d(TAG, "开始注册用户: $userName")
                
                // 检查用户名是否已存在（会查询网络+本地）
                Log.d(TAG, "检查用户名是否存在...")
                if (userRepository.isUserNameExists(userName)) {
                    Log.w(TAG, "用户名已存在: $userName")
                    onError("用户名已存在，请换一个")
                    return@launch
                }
                
                // 计算密码哈希
                Log.d(TAG, "计算密码哈希...")
                val passwordHash = userPreferences.hashPassword(password)
                Log.d(TAG, "密码哈希完成")
                
                // 使用网络同步注册（会同时保存到网络和本地）
                Log.d(TAG, "开始网络注册...")
                val result = userRepository.registerUserWithNetwork(userName, passwordHash)
                
                if (result.isSuccess) {
                    val user = result.getOrThrow()
                    currentUser = user
                    
                    Log.d(TAG, "注册成功，用户ID: ${user.userId}")
                    
                    // 保存登录状态
                    userPreferences.saveLoginUser(user.userId, user.userName, passwordHash)
                    
                    // 额外保存密码哈希（用于登录验证）
                    userPreferences.saveUserPassword(user.userId, password)
                    
                    onSuccess(user)
                } else {
                    val error = result.exceptionOrNull()
                    Log.e(TAG, "注册失败", error)
                    onError(error?.message ?: "注册失败")
                }
            } catch (e: Exception) {
                Log.e(TAG, "注册过程发生异常", e)
                onError("注册失败: ${e.message}")
            }
        }
    }
    
    /**
     * 用户登录
     * User login
     */
    fun login(userNameOrId: String, password: String, onSuccess: (User) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                // 尝试按ID查找
                var user = userRepository.getUserById(userNameOrId)
                
                // 如果按ID没找到，尝试按用户名查找
                if (user == null) {
                    user = userRepository.getUserByName(userNameOrId)
                }
                
                if (user == null) {
                    onError("用户不存在")
                    return@launch
                }
                
                // 验证密码
                if (!userPreferences.verifyPassword(user.userId, password)) {
                    onError("密码错误")
                    return@launch
                }
                
                // 登录成功
                currentUser = user
                
                // 保存登录状态
                val passwordHash = userPreferences.hashPassword(password)
                userPreferences.saveLoginUser(user.userId, user.userName, passwordHash)
                
                // 确保密码哈希被保存（用于下次登录验证）
                userPreferences.saveUserPassword(user.userId, password)
                
                onSuccess(user)
            } catch (e: Exception) {
                onError(e.message ?: "登录失败")
            }
        }
    }
    
    /**
     * 退出登录
     * Logout
     */
    fun logout() {
        userPreferences.logout()
        currentUser = null
    }
    
    /**
     * 获取当前用户
     * Get current user
     */
    fun getCurrentUser(): User? = currentUser
    
    /**
     * 创建房间
     * Create a new room
     */
    fun createRoom(roomName: String, maxMembers: Int = 10, onSuccess: (ChatRoom) -> Unit, onError: (String) -> Unit) {
        val user = currentUser
        if (user == null) {
            onError("用户未初始化")
            return
        }
        
        viewModelScope.launch {
            try {
                val room = roomRepository.createRoom(roomName, user.userId, maxMembers)
                onSuccess(room)
            } catch (e: Exception) {
                onError(e.message ?: "创建房间失败")
            }
        }
    }
    
    /**
     * 加入房间
     * Join a room
     */
    fun joinRoom(roomId: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val user = currentUser
        if (user == null) {
            onError("用户未初始化")
            return
        }
        
        viewModelScope.launch {
            try {
                val success = roomRepository.joinRoom(roomId, user.userId)
                if (success) {
                    onSuccess()
                } else {
                    onError("加入房间失败：房间不存在或已满")
                }
            } catch (e: Exception) {
                onError(e.message ?: "加入房间失败")
            }
        }
    }
    
    /**
     * 获取用户的房间成员关系列表
     * Get room memberships for current user
     */
    fun getUserRoomMemberships(): LiveData<List<RoomMember>>? {
        return currentUser?.let { roomRepository.getRoomMembershipsForUser(it.userId) }
    }
    
    /**
     * 删除房间（只有创建者可以删除）
     * Delete room (only creator can delete)
     */
    fun deleteRoom(roomId: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val user = currentUser
        if (user == null) {
            onError("用户未初始化")
            return
        }
        
        viewModelScope.launch {
            try {
                // 检查是否是创建者
                val room = roomRepository.getRoomById(roomId)
                if (room?.creatorUserId != user.userId) {
                    onError("只有创建者才能删除房间")
                    return@launch
                }
                
                // 停用房间
                roomRepository.deactivateRoom(roomId)
                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "删除房间失败")
            }
        }
    }
}

