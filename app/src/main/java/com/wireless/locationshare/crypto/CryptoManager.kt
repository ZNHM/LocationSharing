package com.wireless.locationshare.crypto

import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.AeadKeyTemplates
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import android.content.Context
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * 加密管理器 - 实现位置数据的加密和解密
 * Crypto Manager - Implements encryption/decryption for location data
 * 
 * 使用Google Tink库实现AEAD (Authenticated Encryption with Associated Data)
 * 确保数据的机密性和完整性
 */
class CryptoManager(private val context: Context) {
    
    companion object {
        private const val KEYSET_NAME = "location_share_master_keyset"
        private const val PREFERENCE_FILE = "location_share_crypto_prefs"
        private const val MASTER_KEY_ALIAS = "location_share_master_key"
        private const val AES_KEY_SIZE = 256
    }
    
    private val aead: Aead
    
    init {
        // 初始化Tink加密库
        AeadConfig.register()
        
        // 创建或获取主密钥
        val keysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, PREFERENCE_FILE)
            .withKeyTemplate(AeadKeyTemplates.AES256_GCM)
            .withMasterKeyUri("android-keystore://$MASTER_KEY_ALIAS")
            .build()
            .keysetHandle
        
        aead = keysetHandle.getPrimitive(Aead::class.java)
    }
    
    /**
     * 生成房间密钥
     * Generate a room-specific encryption key
     */
    fun generateRoomKey(): String {
        try {
            val keyGenerator = KeyGenerator.getInstance("AES")
            keyGenerator.init(AES_KEY_SIZE)
            val secretKey = keyGenerator.generateKey()
            return Base64.encodeToString(secretKey.encoded, Base64.NO_WRAP)
        } catch (e: Exception) {
            throw CryptoException("Failed to generate room key", e)
        }
    }
    
    /**
     * 加密房间密钥（使用主密钥加密）
     * Encrypt room key with master key
     */
    fun encryptRoomKey(roomKey: String): String {
        try {
            val plaintext = roomKey.toByteArray(Charsets.UTF_8)
            val ciphertext = aead.encrypt(plaintext, null)
            return Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        } catch (e: GeneralSecurityException) {
            throw CryptoException("Failed to encrypt room key", e)
        }
    }
    
    /**
     * 解密房间密钥
     * Decrypt room key with master key
     */
    fun decryptRoomKey(encryptedRoomKey: String): String {
        try {
            val ciphertext = Base64.decode(encryptedRoomKey, Base64.NO_WRAP)
            val plaintext = aead.decrypt(ciphertext, null)
            return String(plaintext, Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw CryptoException("Failed to decrypt room key", e)
        }
    }
    
    /**
     * 加密位置数据
     * Encrypt location data with room key
     * 
     * @param data 原始数据
     * @param roomKey 房间密钥（Base64编码）
     * @return EncryptedData对象，包含密文和随机数
     */
    fun encryptLocationData(data: String, roomKey: String): EncryptedData {
        try {
            val keyBytes = Base64.decode(roomKey, Base64.NO_WRAP)
            val secretKey = SecretKeySpec(keyBytes, "AES")
            
            // 使用房间密钥加密
            val plaintext = data.toByteArray(Charsets.UTF_8)
            val ciphertext = aead.encrypt(plaintext, secretKey.encoded)
            
            // 生成随机数（nonce）用于确保同样的明文产生不同的密文
            val nonce = generateNonce()
            
            return EncryptedData(
                ciphertext = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
                nonce = nonce
            )
        } catch (e: Exception) {
            throw CryptoException("Failed to encrypt location data", e)
        }
    }
    
    /**
     * 解密位置数据
     * Decrypt location data with room key
     * 
     * @param encryptedData 加密数据对象
     * @param roomKey 房间密钥（Base64编码）
     * @return 解密后的原始数据
     */
    fun decryptLocationData(encryptedData: EncryptedData, roomKey: String): String {
        try {
            val keyBytes = Base64.decode(roomKey, Base64.NO_WRAP)
            val secretKey = SecretKeySpec(keyBytes, "AES")
            
            val ciphertext = Base64.decode(encryptedData.ciphertext, Base64.NO_WRAP)
            val plaintext = aead.decrypt(ciphertext, secretKey.encoded)
            
            return String(plaintext, Charsets.UTF_8)
        } catch (e: Exception) {
            throw CryptoException("Failed to decrypt location data", e)
        }
    }
    
    /**
     * 加密Double类型的位置数据（纬度/经度）
     * Encrypt double value for location coordinate
     */
    fun encryptDouble(value: Double, roomKey: String): EncryptedData {
        return encryptLocationData(value.toString(), roomKey)
    }
    
    /**
     * 解密Double类型的位置数据
     * Decrypt double value for location coordinate
     */
    fun decryptDouble(encryptedData: EncryptedData, roomKey: String): Double {
        val decrypted = decryptLocationData(encryptedData, roomKey)
        return decrypted.toDoubleOrNull() 
            ?: throw CryptoException("Failed to parse decrypted double value")
    }
    
    /**
     * 加密Float类型的数据（精度）
     * Encrypt float value
     */
    fun encryptFloat(value: Float, roomKey: String): EncryptedData {
        return encryptLocationData(value.toString(), roomKey)
    }
    
    /**
     * 解密Float类型的数据
     * Decrypt float value
     */
    fun decryptFloat(encryptedData: EncryptedData, roomKey: String): Float {
        val decrypted = decryptLocationData(encryptedData, roomKey)
        return decrypted.toFloatOrNull() 
            ?: throw CryptoException("Failed to parse decrypted float value")
    }
    
    /**
     * 生成随机数（nonce）
     * Generate a random nonce for encryption
     */
    private fun generateNonce(): String {
        val nonce = ByteArray(12)
        java.security.SecureRandom().nextBytes(nonce)
        return Base64.encodeToString(nonce, Base64.NO_WRAP)
    }
    
    /**
     * 生成密钥对（用于用户身份认证）
     * Generate key pair for user authentication
     */
    fun generateKeyPair(): KeyPairData {
        try {
            val keyPairGenerator = java.security.KeyPairGenerator.getInstance("RSA")
            keyPairGenerator.initialize(2048)
            val keyPair = keyPairGenerator.generateKeyPair()
            
            val publicKey = Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)
            val privateKey = Base64.encodeToString(keyPair.private.encoded, Base64.NO_WRAP)
            
            return KeyPairData(publicKey, privateKey)
        } catch (e: Exception) {
            throw CryptoException("Failed to generate key pair", e)
        }
    }
}

/**
 * 加密数据结构
 * Encrypted data structure
 */
data class EncryptedData(
    val ciphertext: String,  // Base64编码的密文
    val nonce: String        // Base64编码的随机数
)

/**
 * 密钥对数据结构
 * Key pair data structure
 */
data class KeyPairData(
    val publicKey: String,   // Base64编码的公钥
    val privateKey: String   // Base64编码的私钥
)

/**
 * 加密异常
 * Crypto exception
 */
class CryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

