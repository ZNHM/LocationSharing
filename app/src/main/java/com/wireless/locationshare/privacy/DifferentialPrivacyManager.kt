package com.wireless.locationshare.privacy

import android.util.Log
import kotlin.math.*
import kotlin.random.Random

/**
 * 差分隐私管理器
 * Differential Privacy Manager for location data
 * 
 * 实现基于地理不可区分性（Geo-Indistinguishability）的差分隐私保护
 * 参考论文: "Geo-Indistinguishability: Differential Privacy for Location-Based Systems"
 */
class DifferentialPrivacyManager {
    
    private val TAG = "DifferentialPrivacy"
    
    // 地球半径（米）
    private val EARTH_RADIUS_METERS = 6371000.0
    
    /**
     * 对位置添加差分隐私噪声
     * Add differential privacy noise to location
     * 
     * @param latitude 纬度
     * @param longitude 经度
     * @param privacyLevel 隐私级别
     * @return 添加噪声后的位置坐标对 (纬度, 经度)
     */
    fun addLocationNoise(
        latitude: Double,
        longitude: Double,
        privacyLevel: PrivacyLevel
    ): Pair<Double, Double> {
        // 如果是精确模式，不添加噪声
        if (privacyLevel == PrivacyLevel.PRECISE) {
            return Pair(latitude, longitude)
        }
        
        Log.d(TAG, "Adding DP noise: level=${privacyLevel.displayName}, epsilon=${privacyLevel.epsilon}, radius=${privacyLevel.radiusMeters}m")
        
        // 使用地理不可区分性机制添加噪声
        return addGeoIndistinguishableNoise(latitude, longitude, privacyLevel.epsilon)
    }
    
    /**
     * 地理不可区分性噪声（基于极坐标的拉普拉斯机制）
     * Geo-Indistinguishability noise using Polar Laplacian Mechanism
     * 
     * 算法原理：
     * 1. 在极坐标系统中采样距离和角度
     * 2. 距离服从双边指数分布
     * 3. 角度均匀分布
     * 4. 转换回笛卡尔坐标系
     */
    private fun addGeoIndistinguishableNoise(
        latitude: Double,
        longitude: Double,
        epsilon: Double
    ): Pair<Double, Double> {
        // 1. 采样极坐标
        val (radius, theta) = samplePolarLaplacian(epsilon)
        
        // 2. 将距离和角度转换为位移（米）
        val deltaLatMeters = radius * cos(theta)
        val deltaLngMeters = radius * sin(theta)
        
        // 3. 将米转换为经纬度偏移
        val deltaLat = metersToLatitudeDegrees(deltaLatMeters)
        val deltaLng = metersToLongitudeDegrees(deltaLngMeters, latitude)
        
        // 4. 应用偏移
        val noisyLatitude = latitude + deltaLat
        val noisyLongitude = longitude + deltaLng
        
        // 5. 确保经纬度在有效范围内
        val clampedLat = noisyLatitude.coerceIn(-90.0, 90.0)
        val clampedLng = normalizeLongitude(noisyLongitude)
        
        Log.d(TAG, "Original: ($latitude, $longitude) -> Noisy: ($clampedLat, $clampedLng), noise: ${radius}m")
        
        return Pair(clampedLat, clampedLng)
    }
    
    /**
     * 采样极坐标拉普拉斯分布
     * Sample from Polar Laplacian distribution
     * 
     * @param epsilon 隐私预算（越小越私密）
     * @return (半径米, 角度弧度)
     */
    private fun samplePolarLaplacian(epsilon: Double): Pair<Double, Double> {
        // 1. 采样半径：使用双边指数分布（拉普拉斯分布的极坐标形式）
        // r ~ Gamma(2, 1/epsilon)
        val u1 = Random.nextDouble()
        val u2 = Random.nextDouble()
        val radius = -(1.0 / epsilon) * (ln(u1) + ln(u2))
        
        // 2. 采样角度：均匀分布 [0, 2π)
        val theta = Random.nextDouble() * 2 * PI
        
        return Pair(radius, theta)
    }
    
    /**
     * 标准拉普拉斯噪声（用于单维度数据）
     * Standard Laplacian noise for 1D data
     * 
     * @param epsilon 隐私预算
     * @param sensitivity 敏感度（数据变化范围）
     * @return 拉普拉斯噪声值
     */
    fun laplacianNoise(epsilon: Double, sensitivity: Double = 1.0): Double {
        val u = Random.nextDouble() - 0.5
        val scale = sensitivity / epsilon
        return -scale * sign(u) * ln(1 - 2 * abs(u))
    }
    
    /**
     * 高斯噪声（用于组合查询）
     * Gaussian noise for composition
     * 
     * @param epsilon 隐私预算
     * @param delta δ参数（通常 < 1/n²）
     * @param sensitivity 敏感度
     * @return 高斯噪声值
     */
    fun gaussianNoise(epsilon: Double, delta: Double = 1e-5, sensitivity: Double = 1.0): Double {
        // σ = sensitivity * sqrt(2 * ln(1.25/δ)) / ε
        val sigma = sensitivity * sqrt(2 * ln(1.25 / delta)) / epsilon
        
        // Box-Muller 变换生成高斯分布
        val u1 = Random.nextDouble()
        val u2 = Random.nextDouble()
        val z = sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
        
        return z * sigma
    }
    
    /**
     * 将米转换为纬度度数
     * Convert meters to latitude degrees
     */
    private fun metersToLatitudeDegrees(meters: Double): Double {
        return meters / EARTH_RADIUS_METERS * (180.0 / PI)
    }
    
    /**
     * 将米转换为经度度数（考虑纬度）
     * Convert meters to longitude degrees (accounting for latitude)
     */
    private fun metersToLongitudeDegrees(meters: Double, latitude: Double): Double {
        val latRad = latitude * PI / 180.0
        return meters / (EARTH_RADIUS_METERS * cos(latRad)) * (180.0 / PI)
    }
    
    /**
     * 标准化经度到 [-180, 180]
     * Normalize longitude to [-180, 180]
     */
    private fun normalizeLongitude(longitude: Double): Double {
        var normalized = longitude
        while (normalized > 180.0) normalized -= 360.0
        while (normalized < -180.0) normalized += 360.0
        return normalized
    }
    
    /**
     * 计算两个位置之间的距离（米）
     * Calculate distance between two positions in meters
     */
    fun calculateDistance(
        lat1: Double, lng1: Double,
        lat2: Double, lng2: Double
    ): Double {
        val lat1Rad = lat1 * PI / 180.0
        val lat2Rad = lat2 * PI / 180.0
        val deltaLat = (lat2 - lat1) * PI / 180.0
        val deltaLng = (lng2 - lng1) * PI / 180.0
        
        val a = sin(deltaLat / 2) * sin(deltaLat / 2) +
                cos(lat1Rad) * cos(lat2Rad) *
                sin(deltaLng / 2) * sin(deltaLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        
        return EARTH_RADIUS_METERS * c
    }
    
    /**
     * 验证差分隐私保护效果
     * Verify differential privacy protection
     * 
     * @return 噪声统计信息（用于调试）
     */
    fun testNoiseDistribution(
        latitude: Double,
        longitude: Double,
        privacyLevel: PrivacyLevel,
        sampleSize: Int = 1000
    ): NoiseStatistics {
        if (privacyLevel == PrivacyLevel.PRECISE) {
            return NoiseStatistics(0.0, 0.0, 0.0, 0.0)
        }
        
        val distances = mutableListOf<Double>()
        
        repeat(sampleSize) {
            val (noisyLat, noisyLng) = addLocationNoise(latitude, longitude, privacyLevel)
            val distance = calculateDistance(latitude, longitude, noisyLat, noisyLng)
            distances.add(distance)
        }
        
        val mean = distances.average()
        val median = distances.sorted()[sampleSize / 2]
        val min = distances.minOrNull() ?: 0.0
        val max = distances.maxOrNull() ?: 0.0
        
        return NoiseStatistics(mean, median, min, max)
    }
    
    /**
     * 噪声统计信息
     * Noise statistics for testing
     */
    data class NoiseStatistics(
        val meanDistance: Double,
        val medianDistance: Double,
        val minDistance: Double,
        val maxDistance: Double
    ) {
        override fun toString(): String {
            return """
                噪声统计 (1000次采样):
                - 平均距离: ${meanDistance.toInt()}米
                - 中位距离: ${medianDistance.toInt()}米
                - 最小距离: ${minDistance.toInt()}米
                - 最大距离: ${maxDistance.toInt()}米
            """.trimIndent()
        }
    }
}

