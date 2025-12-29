package com.wireless.locationshare.privacy

/**
 * 差分隐私级别
 * Differential Privacy Level
 */
enum class PrivacyLevel(
    val epsilon: Double,        // 隐私预算（越小越私密）
    val radiusMeters: Double,   // 噪声半径（米）
    val displayName: String
) {
    /**
     * 精确模式 - 无噪声
     * Precise mode - No noise added
     */
    PRECISE(
        epsilon = Double.MAX_VALUE,
        radiusMeters = 0.0,
        displayName = "精确位置"
    ),
    
    /**
     * 平衡模式 - 适度噪声
     * Balanced mode - Moderate noise (~50m radius)
     */
    BALANCED(
        epsilon = 0.1,
        radiusMeters = 50.0,
        displayName = "平衡模式"
    ),
    
    /**
     * 高隐私模式 - 强噪声
     * High privacy mode - Strong noise (~200m radius)
     */
    PRIVATE(
        epsilon = 0.01,
        radiusMeters = 200.0,
        displayName = "高隐私"
    ),
    
    /**
     * 极致隐私模式 - 极强噪声
     * Maximum privacy mode - Very strong noise (~500m radius)
     */
    MAXIMUM(
        epsilon = 0.001,
        radiusMeters = 500.0,
        displayName = "极致隐私"
    );
    
    /**
     * 获取隐私级别描述
     * Get privacy level description
     */
    fun getDescription(): String {
        return when (this) {
            PRECISE -> "显示精确位置（±10米），适合朋友间精确定位"
            BALANCED -> "添加适度噪声（±50米），平衡精度与隐私"
            PRIVATE -> "添加强噪声（±200米），提供高隐私保护"
            MAXIMUM -> "添加极强噪声（±500米），最大程度保护隐私"
        }
    }
}

