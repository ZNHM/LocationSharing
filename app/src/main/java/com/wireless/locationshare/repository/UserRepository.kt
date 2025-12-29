package com.wireless.locationshare.repository

import android.util.Log
import androidx.lifecycle.LiveData
import com.wireless.locationshare.crypto.CryptoManager
import com.wireless.locationshare.data.dao.UserDao
import com.wireless.locationshare.models.User
import com.wireless.locationshare.network.NetworkSyncRepository
import com.wireless.locationshare.network.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.*

/**
 * 用户数据仓库（支持网络同步）
 * Repository for user management with network sync
 */
class UserRepository(
    private val userDao: UserDao,
    private val cryptoManager: CryptoManager
) {
    private val TAG = "UserRepository"
    private val networkSync = NetworkSyncRepository(RetrofitClient.apiService)
    
    /**
     * 获取用户信息
     * Get user by ID
     */
    suspend fun getUserById(userId: String): User? {
        return userDao.getUserById(userId)
    }
    
    /**
     * 获取用户LiveData
     * Get user LiveData
     */
    fun getUserByIdLive(userId: String): LiveData<User?> {
        return userDao.getUserByIdLive(userId)
    }
    
    /**
     * 生成简短的用户ID（6位数字）
     * Generate a short user ID (6 digits)
     */
    private suspend fun generateShortUserId(): String {
        var userId: String
        var attempts = 0
        do {
            // 生成6位数字ID（100000-999999）
            userId = (100000..999999).random().toString()
            attempts++
            // 如果尝试100次还有冲突，使用时间戳
            if (attempts > 100) {
                userId = (System.currentTimeMillis() % 1000000).toString().padStart(6, '0')
                break
            }
        } while (userDao.getUserById(userId) != null) // 确保ID唯一
        return userId
    }
    
    /**
     * 检查用户名是否已存在（网络+本地）
     * Check if username exists (network + local)
     */
    suspend fun isUserNameExists(userName: String): Boolean = withContext(Dispatchers.IO) {
        // 优先检查网络
        try {
            val networkResult = networkSync.getUserByNameNetwork(userName)
            if (networkResult.isSuccess && networkResult.getOrNull() != null) {
                Log.d(TAG, "User exists on network: $userName")
                return@withContext true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network check failed, falling back to local", e)
        }
        
        // 网络检查失败或不存在，检查本地
        return@withContext userDao.getUserByName(userName) != null
    }
    
    /**
     * 创建新用户（使用6位数字ID）
     * Create a new user with 6-digit ID
     */
    suspend fun createUser(userName: String): User {
        val userId = generateShortUserId()
        val keyPair = cryptoManager.generateKeyPair()
        
        val user = User(
            userId = userId,
            userName = userName,
            publicKey = keyPair.publicKey,
            privateKey = keyPair.privateKey,
            createdAt = Date(),
            lastActive = Date()
        )
        
        userDao.insertUser(user)
        return user
    }
    
    /**
     * 使用指定ID创建用户（用于恢复用户）
     * Create user with specified ID (for user restoration)
     */
    suspend fun createUserWithId(userId: String, userName: String): User {
        val keyPair = cryptoManager.generateKeyPair()
        
        val user = User(
            userId = userId,
            userName = userName,
            publicKey = keyPair.publicKey,
            privateKey = keyPair.privateKey,
            createdAt = Date(),
            lastActive = Date()
        )
        
        userDao.insertUser(user)
        return user
    }
    
    /**
     * 注册新用户（网络+本地）
     * Register new user with network sync
     */
    suspend fun registerUserWithNetwork(
        userName: String,
        passwordHash: String
    ): Result<User> = withContext(Dispatchers.IO) {
        try {
            // 1. 生成用户ID和密钥对
            val userId = generateShortUserId()
            val keyPair = cryptoManager.generateKeyPair()
            
            // 2. 创建本地用户对象
            val user = User(
                userId = userId,
                userName = userName,
                passwordHash = passwordHash,
                publicKey = keyPair.publicKey,
                privateKey = keyPair.privateKey,
                createdAt = Date(),
                lastActive = Date()
            )
            
            // 3. 先保存到网络
            try {
                val networkResult = networkSync.registerUserNetwork(
                    userId = userId,
                    userName = userName,
                    passwordHash = passwordHash,
                    publicKey = keyPair.publicKey,
                    privateKey = keyPair.privateKey
                )
                
                if (networkResult.isFailure) {
                    Log.e(TAG, "Network registration failed", networkResult.exceptionOrNull())
                    return@withContext Result.failure(
                        networkResult.exceptionOrNull() ?: Exception("网络注册失败")
                    )
                }
                
                Log.d(TAG, "User registered on network successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Network registration error", e)
                return@withContext Result.failure(Exception("网络注册失败: ${e.message}"))
            }
            
            // 4. 网络注册成功后，保存到本地数据库
            userDao.insertUser(user)
            Log.d(TAG, "User saved to local database")
            
            return@withContext Result.success(user)
        } catch (e: Exception) {
            Log.e(TAG, "Registration failed", e)
            return@withContext Result.failure(e)
        }
    }
    
    /**
     * 通过用户名查找用户（网络+本地）
     * Find user by username (network + local)
     */
    suspend fun getUserByName(userName: String): User? = withContext(Dispatchers.IO) {
        // 优先查询网络
        try {
            val networkResult = networkSync.getUserByNameNetwork(userName)
            if (networkResult.isSuccess) {
                val networkUser = networkResult.getOrNull()
                if (networkUser != null) {
                    Log.d(TAG, "Found user on network: $userName")
                    // 将网络用户同步到本地
                    val localUser = User(
                        userId = networkUser.userId,
                        userName = networkUser.userName,
                        passwordHash = networkUser.passwordHash,
                        publicKey = networkUser.publicKey,
                        privateKey = networkUser.privateKey ?: "",
                        createdAt = Date(),
                        lastActive = Date()
                    )
                    userDao.insertUser(localUser)
                    return@withContext localUser
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Network search failed, trying local", e)
        }
        
        // 网络查询失败，查询本地
        return@withContext userDao.getUserByName(userName)
    }
    
    /**
     * 更新用户信息
     * Update user
     */
    suspend fun updateUser(user: User) {
        userDao.updateUser(user)
    }
    
    /**
     * 更新最后活跃时间
     * Update last active time
     */
    suspend fun updateLastActive(userId: String) {
        val user = userDao.getUserById(userId)
        user?.let {
            val updatedUser = it.copy(lastActive = Date())
            userDao.updateUser(updatedUser)
        }
    }
    
    /**
     * 获取所有用户
     * Get all users
     */
    fun getAllUsers(): LiveData<List<User>> {
        return userDao.getAllUsers()
    }
    
    /**
     * 删除用户
     * Delete user
     */
    suspend fun deleteUser(user: User) {
        userDao.deleteUser(user)
    }
}

