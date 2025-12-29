package com.wireless.locationshare.privacy

import org.junit.Test
import org.junit.Assert.*
import kotlin.math.abs

/**
 * 差分隐私单元测试
 * Unit tests for Differential Privacy implementation
 */
class DifferentialPrivacyTest {
    
    private val dpManager = DifferentialPrivacyManager()
    
    // 测试位置（北京天安门）
    private val testLat = 39.9042
    private val testLng = 116.4074
    
    @Test
    fun `test precise mode adds no noise`() {
        val (noisyLat, noisyLng) = dpManager.addLocationNoise(
            testLat, testLng, PrivacyLevel.PRECISE
        )
        
        assertEquals(testLat, noisyLat, 0.0)
        assertEquals(testLng, noisyLng, 0.0)
    }
    
    @Test
    fun `test balanced mode adds moderate noise`() {
        val distances = mutableListOf<Double>()
        
        repeat(100) {
            val (noisyLat, noisyLng) = dpManager.addLocationNoise(
                testLat, testLng, PrivacyLevel.BALANCED
            )
            
            val distance = dpManager.calculateDistance(
                testLat, testLng, noisyLat, noisyLng
            )
            distances.add(distance)
        }
        
        val avgDistance = distances.average()
        
        // 平衡模式的平均噪声应该在 30-70 米之间
        assertTrue("Average noise distance should be ~50m, got ${avgDistance}m",
            avgDistance in 30.0..70.0)
    }
    
    @Test
    fun `test private mode adds strong noise`() {
        val distances = mutableListOf<Double>()
        
        repeat(100) {
            val (noisyLat, noisyLng) = dpManager.addLocationNoise(
                testLat, testLng, PrivacyLevel.PRIVATE
            )
            
            val distance = dpManager.calculateDistance(
                testLat, testLng, noisyLat, noisyLng
            )
            distances.add(distance)
        }
        
        val avgDistance = distances.average()
        
        // 高隐私模式的平均噪声应该在 150-250 米之间
        assertTrue("Average noise distance should be ~200m, got ${avgDistance}m",
            avgDistance in 150.0..250.0)
    }
    
    @Test
    fun `test maximum mode adds very strong noise`() {
        val distances = mutableListOf<Double>()
        
        repeat(100) {
            val (noisyLat, noisyLng) = dpManager.addLocationNoise(
                testLat, testLng, PrivacyLevel.MAXIMUM
            )
            
            val distance = dpManager.calculateDistance(
                testLat, testLng, noisyLat, noisyLng
            )
            distances.add(distance)
        }
        
        val avgDistance = distances.average()
        
        // 极致隐私模式的平均噪声应该在 400-600 米之间
        assertTrue("Average noise distance should be ~500m, got ${avgDistance}m",
            avgDistance in 400.0..600.0)
    }
    
    @Test
    fun `test noise is different each time`() {
        val results = mutableSetOf<Pair<Double, Double>>()
        
        repeat(10) {
            val (noisyLat, noisyLng) = dpManager.addLocationNoise(
                testLat, testLng, PrivacyLevel.BALANCED
            )
            results.add(Pair(noisyLat, noisyLng))
        }
        
        // 10次采样应该产生10个不同的结果
        assertEquals("Each noise sample should be unique", 10, results.size)
    }
    
    @Test
    fun `test latitude stays within valid range`() {
        repeat(100) {
            val (noisyLat, _) = dpManager.addLocationNoise(
                testLat, testLng, PrivacyLevel.MAXIMUM
            )
            
            assertTrue("Latitude should be in [-90, 90], got $noisyLat",
                noisyLat in -90.0..90.0)
        }
    }
    
    @Test
    fun `test longitude stays within valid range`() {
        repeat(100) {
            val (_, noisyLng) = dpManager.addLocationNoise(
                testLat, testLng, PrivacyLevel.MAXIMUM
            )
            
            assertTrue("Longitude should be in [-180, 180], got $noisyLng",
                noisyLng in -180.0..180.0)
        }
    }
    
    @Test
    fun `test laplacian noise has correct properties`() {
        val epsilon = 0.1
        val samples = mutableListOf<Double>()
        
        repeat(1000) {
            samples.add(dpManager.laplacianNoise(epsilon, sensitivity = 1.0))
        }
        
        val mean = samples.average()
        val absValues = samples.map { abs(it) }
        val medianAbs = absValues.sorted()[500]
        
        // 拉普拉斯分布的均值应该接近0
        assertTrue("Mean should be close to 0, got $mean",
            abs(mean) < 1.0)
        
        // 中位绝对偏差应该接近 ln(2)/epsilon
        val expectedMedian = kotlin.math.ln(2.0) / epsilon
        assertTrue("Median absolute deviation should be ~$expectedMedian, got $medianAbs",
            abs(medianAbs - expectedMedian) < 2.0)
    }
    
    @Test
    fun `test distance calculation accuracy`() {
        // 北京到上海的距离约为 1067 公里
        val beijingLat = 39.9042
        val beijingLng = 116.4074
        val shanghaiLat = 31.2304
        val shanghaiLng = 121.4737
        
        val distance = dpManager.calculateDistance(
            beijingLat, beijingLng, shanghaiLat, shanghaiLng
        )
        
        // 允许 5% 的误差
        val expectedDistance = 1067000.0 // 米
        val error = abs(distance - expectedDistance) / expectedDistance
        
        assertTrue("Distance calculation error should be < 5%, got ${error * 100}%",
            error < 0.05)
    }
    
    @Test
    fun `test noise statistics for balanced mode`() {
        val stats = dpManager.testNoiseDistribution(
            testLat, testLng, PrivacyLevel.BALANCED, sampleSize = 1000
        )
        
        println(stats)
        
        // 验证统计结果在合理范围内
        assertTrue("Mean distance should be reasonable",
            stats.meanDistance in 30.0..70.0)
        assertTrue("Median distance should be reasonable",
            stats.medianDistance in 30.0..70.0)
        assertTrue("Min distance should be >= 0",
            stats.minDistance >= 0.0)
        assertTrue("Max distance should be reasonable",
            stats.maxDistance < 300.0)
    }
    
    @Test
    fun `test privacy levels have correct epsilon values`() {
        assertEquals(Double.MAX_VALUE, PrivacyLevel.PRECISE.epsilon, 0.0)
        assertEquals(0.1, PrivacyLevel.BALANCED.epsilon, 0.0001)
        assertEquals(0.01, PrivacyLevel.PRIVATE.epsilon, 0.0001)
        assertEquals(0.001, PrivacyLevel.MAXIMUM.epsilon, 0.0001)
    }
    
    @Test
    fun `test privacy levels have correct radius values`() {
        assertEquals(0.0, PrivacyLevel.PRECISE.radiusMeters, 0.0)
        assertEquals(50.0, PrivacyLevel.BALANCED.radiusMeters, 0.0)
        assertEquals(200.0, PrivacyLevel.PRIVATE.radiusMeters, 0.0)
        assertEquals(500.0, PrivacyLevel.MAXIMUM.radiusMeters, 0.0)
    }
}

