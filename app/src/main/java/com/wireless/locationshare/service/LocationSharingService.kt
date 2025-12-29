package com.wireless.locationshare.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.amap.api.location.*
import com.wireless.locationshare.R
import com.wireless.locationshare.data.AppDatabase
import com.wireless.locationshare.crypto.CryptoManager
import com.wireless.locationshare.repository.LocationRepository
import com.wireless.locationshare.repository.RoomRepository
import com.wireless.locationshare.utils.UserPreferences
import kotlinx.coroutines.*

/**
 * 位置共享服务
 * Location sharing foreground service
 */
class LocationSharingService : Service() {
    
    companion object {
        const val CHANNEL_ID = "LocationSharingChannel"
        const val NOTIFICATION_ID = 1
        const val ACTION_START_SHARING = "com.wireless.locationshare.START_SHARING"
        const val ACTION_STOP_SHARING = "com.wireless.locationshare.STOP_SHARING"
        const val EXTRA_ROOM_ID = "room_id"
        const val EXTRA_USER_ID = "user_id"
        private const val LOCATION_UPDATE_INTERVAL = 5000L // 5秒
        private const val LOCATION_FASTEST_INTERVAL = 3000L // 3秒
    }
    
    private val binder = LocalBinder()
    private var amapLocationClient: AMapLocationClient? = null
    private lateinit var locationRepository: LocationRepository
    private lateinit var roomRepository: RoomRepository
    private lateinit var userPreferences: UserPreferences
    
    private var currentRoomId: String? = null
    private var currentUserId: String? = null
    private var isSharing = false
    
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    inner class LocalBinder : Binder() {
        fun getService(): LocationSharingService = this@LocationSharingService
    }
    
    override fun onCreate() {
        super.onCreate()
        
        // 初始化高德定位
        try {
            AMapLocationClient.updatePrivacyShow(this, true, true)
            AMapLocationClient.updatePrivacyAgree(this, true)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        // 初始化仓库和偏好设置
        val database = AppDatabase.getDatabase(this)
        val cryptoManager = CryptoManager(this)
        locationRepository = LocationRepository(
            database.encryptedLocationDao(),
            database.locationShareStateDao(),
            cryptoManager
        )
        roomRepository = RoomRepository(
            database.roomDao(),
            database.roomMemberDao(),
            cryptoManager
        )
        userPreferences = UserPreferences(this)
        
        // 创建通知渠道
        createNotificationChannel()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SHARING -> {
                val roomId = intent.getStringExtra(EXTRA_ROOM_ID)
                val userId = intent.getStringExtra(EXTRA_USER_ID)
                if (roomId != null && userId != null) {
                    startLocationSharing(roomId, userId)
                }
            }
            ACTION_STOP_SHARING -> {
                stopLocationSharing()
            }
        }
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder {
        return binder
    }
    
    /**
     * 开始位置共享
     * Start location sharing
     */
    fun startLocationSharing(roomId: String, userId: String) {
        if (isSharing && currentRoomId == roomId && currentUserId == userId) {
            return // 已经在共享中
        }
        
        currentRoomId = roomId
        currentUserId = userId
        isSharing = true
        
        // 启动前台服务
        startForeground(NOTIFICATION_ID, createNotification())
        
        // 更新共享状态
        serviceScope.launch {
            locationRepository.setLocationSharing(userId, roomId, true)
        }
        
        // 开始请求位置更新
        startLocationUpdates()
    }
    
    /**
     * 停止位置共享
     * Stop location sharing
     */
    fun stopLocationSharing() {
        if (!isSharing) return
        
        isSharing = false
        
        // 停止位置更新
        amapLocationClient?.stopLocation()
        amapLocationClient?.onDestroy()
        amapLocationClient = null
        
        // 更新共享状态
        currentRoomId?.let { roomId ->
            currentUserId?.let { userId ->
                serviceScope.launch {
                    locationRepository.setLocationSharing(userId, roomId, false)
                }
            }
        }
        
        currentRoomId = null
        currentUserId = null
        
        // 停止前台服务
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    
    /**
     * 开始请求位置更新
     * Start requesting location updates
     */
    private fun startLocationUpdates() {
        // 检查位置权限
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        
        // 初始化高德定位客户端
        amapLocationClient = AMapLocationClient(this)
        
        // 配置定位参数
        val option = AMapLocationClientOption().apply {
            locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
            interval = LOCATION_UPDATE_INTERVAL
            isNeedAddress = false
            isOnceLocation = false
            isMockEnable = false
            httpTimeOut = 30000
        }
        
        amapLocationClient?.setLocationOption(option)
        
        // 设置定位监听
        val listener = AMapLocationListener { aMapLocation ->
            if (aMapLocation != null && aMapLocation.errorCode == 0) {
                // 定位成功，转换为Android Location对象
                val location = Location("amap").apply {
                    latitude = aMapLocation.latitude
                    longitude = aMapLocation.longitude
                    altitude = aMapLocation.altitude
                    accuracy = aMapLocation.accuracy
                    bearing = aMapLocation.bearing
                    speed = aMapLocation.speed
                    time = aMapLocation.time
                }
                onLocationUpdate(location)
            }
        }
        
        amapLocationClient?.setLocationListener(listener)
        amapLocationClient?.startLocation()
    }
    
    /**
     * 处理位置更新
     * Handle location update
     */
    private fun onLocationUpdate(location: Location) {
        val roomId = currentRoomId ?: return
        val userId = currentUserId ?: return
        
        serviceScope.launch {
            try {
                // 获取房间信息和密钥
                val room = roomRepository.getRoomById(roomId) ?: return@launch
                val roomKey = roomRepository.getRoomKey(room)
                
                // 获取用户的隐私级别设置
                val privacyLevel = userPreferences.getPrivacyLevel()
                
                // 保存加密的位置数据（带差分隐私保护）
                locationRepository.saveEncryptedLocation(
                    userId = userId,
                    roomId = roomId,
                    latitude = location.latitude,
                    longitude = location.longitude,
                    altitude = if (location.hasAltitude()) location.altitude else null,
                    accuracy = if (location.hasAccuracy()) location.accuracy else null,
                    roomKey = roomKey,
                    privacyLevel = privacyLevel
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    /**
     * 创建通知渠道
     * Create notification channel
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "位置共享服务",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "正在共享您的位置"
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    /**
     * 创建通知
     * Create notification
     */
    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("位置共享中")
            .setContentText("正在房间中共享您的位置")
            .setSmallIcon(R.drawable.ic_location)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        amapLocationClient?.stopLocation()
        amapLocationClient?.onDestroy()
    }
}

