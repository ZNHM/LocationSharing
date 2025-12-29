package com.wireless.locationshare.data.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.wireless.locationshare.models.User

/**
 * 用户数据访问对象
 * Data Access Object for User entity
 */
@Dao
interface UserDao {
    
    @Query("SELECT * FROM users WHERE userId = :userId")
    suspend fun getUserById(userId: String): User?
    
    @Query("SELECT * FROM users WHERE userId = :userId")
    fun getUserByIdLive(userId: String): LiveData<User?>
    
    @Query("SELECT * FROM users WHERE userName = :userName")
    suspend fun getUserByName(userName: String): User?
    
    @Query("SELECT * FROM users")
    suspend fun getAllUsersSync(): List<User>
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: User): Long
    
    @Update
    suspend fun updateUser(user: User): Int
    
    @Delete
    suspend fun deleteUser(user: User): Int
    
    @Query("SELECT * FROM users")
    fun getAllUsers(): LiveData<List<User>>
}

