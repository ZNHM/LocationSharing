package com.wireless.locationshare.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.app.ActivityCompat
import com.amap.api.location.AMapLocation
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.location.AMapLocationListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * 高德地图位置管理器
 * AMap Location manager wrapper for location services
 */
class AMapLocationManager(private val context: Context) {
    
    private var locationClient: AMapLocationClient? = null
    
    init {
        // 初始化定位SDK
        try {
            AMapLocationClient.updatePrivacyShow(context, true, true)
            AMapLocationClient.updatePrivacyAgree(context, true)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    /**
     * 检查位置权限
     * Check location permissions
     */
    fun hasLocationPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }
    
    /**
     * 获取最后已知位置
     * Get last known location
     */
    suspend fun getLastLocation(): Location? {
        if (!hasLocationPermission()) {
            return null
        }
        
        // 高德地图获取最后位置需要通过回调
        return null
    }
    
    /**
     * 获取位置更新流
     * Get location updates as Flow
     */
    fun getLocationUpdates(
        updateInterval: Long = 5000L,
        fastestInterval: Long = 3000L
    ): Flow<Location> = callbackFlow {
        if (!hasLocationPermission()) {
            close()
            return@callbackFlow
        }
        
        // 初始化定位客户端
        locationClient = AMapLocationClient(context)
        
        // 配置定位参数
        val option = AMapLocationClientOption().apply {
            // 设置定位模式为高精度模式
            locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
            // 设置定位间隔
            interval = updateInterval
            // 是否返回地址信息（可选）
            isNeedAddress = false
            // 是否单次定位
            isOnceLocation = false
            // 是否允许模拟位置
            isMockEnable = false
            // 设置定位超时时间
            httpTimeOut = 30000
        }
        
        locationClient?.setLocationOption(option)
        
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
                trySend(location)
            } else {
                // 定位失败
                // 可以记录错误：aMapLocation?.errorCode, aMapLocation?.errorInfo
            }
        }
        
        locationClient?.setLocationListener(listener)
        
        // 启动定位
        locationClient?.startLocation()
        
        awaitClose {
            locationClient?.stopLocation()
            locationClient?.onDestroy()
            locationClient = null
        }
    }
    
    /**
     * 计算两点之间的距离（米）
     * Calculate distance between two points in meters
     */
    fun calculateDistance(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Float {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0]
    }
    
    /**
     * 停止定位
     * Stop location updates
     */
    fun stopLocation() {
        locationClient?.stopLocation()
        locationClient?.onDestroy()
        locationClient = null
    }
}

