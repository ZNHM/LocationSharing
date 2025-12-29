package com.wireless.locationshare.utils

import android.content.Context
import android.content.SharedPreferences
import com.wireless.locationshare.privacy.PrivacyLevel
import java.security.MessageDigest

/**
 * 用户偏好设置管理
 * User preferences manager for persistent storage
 */
class UserPreferences(context: Context) {
    
    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME, 
        Context.MODE_PRIVATE
    )
    
    companion object {
        private const val PREFS_NAME = "location_share_prefs"
        private const val KEY_CURRENT_USER_ID = "current_user_id"
        private const val KEY_CURRENT_USER_NAME = "current_user_name"
        private const val KEY_CURRENT_PASSWORD_HASH = "current_password_hash"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_PRIVACY_LEVEL = "privacy_level"
    }
    
    /**
     * 获取差分隐私级别
     * Get differential privacy level
     */
    fun getPrivacyLevel(): PrivacyLevel {
        val levelName = prefs.getString(KEY_PRIVACY_LEVEL, PrivacyLevel.BALANCED.name)
        return try {
            PrivacyLevel.valueOf(levelName ?: PrivacyLevel.BALANCED.name)
        } catch (e: Exception) {
            PrivacyLevel.BALANCED
        }
    }
    
    /**
     * 设置差分隐私级别
     * Set differential privacy level
     */
    fun setPrivacyLevel(level: PrivacyLevel) {
        prefs.edit().putString(KEY_PRIVACY_LEVEL, level.name).apply()
    }
    
    /**
     * 检查用户是否已登录
     * Check if user is logged in
     */
    fun isUserLoggedIn(): Boolean {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false)
    }
    
    /**
     * 保存登录用户信息
     * Save logged in user information
     */
    fun saveLoginUser(userId: String, userName: String, passwordHash: String? = null) {
        prefs.edit().apply {
            putString(KEY_CURRENT_USER_ID, userId)
            putString(KEY_CURRENT_USER_NAME, userName)
            if (passwordHash != null) {
                putString(KEY_CURRENT_PASSWORD_HASH, passwordHash)
            }
            putBoolean(KEY_IS_LOGGED_IN, true)
            apply()
        }
    }
    
    /**
     * 获取当前登录用户ID
     * Get current logged in user ID
     */
    fun getCurrentUserId(): String? {
        return prefs.getString(KEY_CURRENT_USER_ID, null)
    }
    
    /**
     * 获取当前登录用户名
     * Get current logged in user name
     */
    fun getCurrentUserName(): String? {
        return prefs.getString(KEY_CURRENT_USER_NAME, null)
    }
    
    /**
     * 退出登录
     * Logout
     */
    fun logout() {
        prefs.edit().apply {
            remove(KEY_CURRENT_USER_ID)
            remove(KEY_CURRENT_USER_NAME)
            remove(KEY_CURRENT_PASSWORD_HASH)
            putBoolean(KEY_IS_LOGGED_IN, false)
            apply()
        }
    }
    
    /**
     * 保存用户密码（哈希后）
     * Save user password (hashed)
     */
    fun saveUserPassword(userId: String, password: String) {
        val hashedPassword = hashPassword(password)
        prefs.edit().putString("password_$userId", hashedPassword).apply()
    }
    
    /**
     * 验证用户密码
     * Verify user password
     */
    fun verifyPassword(userId: String, password: String): Boolean {
        val savedHash = prefs.getString("password_$userId", null) ?: return false
        val inputHash = hashPassword(password)
        return savedHash == inputHash
    }
    
    /**
     * 密码哈希（公开方法）
     * Hash password using SHA-256
     */
    fun hashPassword(password: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(password.toByteArray())
        return hash.joinToString("") { "%02x".format(it) }
    }
}

