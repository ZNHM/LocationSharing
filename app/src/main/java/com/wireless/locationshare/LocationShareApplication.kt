package com.wireless.locationshare

import android.app.Application
import com.google.crypto.tink.config.TinkConfig

/**
 * 应用程序类
 * Application class
 */
class LocationShareApplication : Application() {
    
    override fun onCreate() {
        super.onCreate()
        
        // 初始化Tink加密库
        try {
            TinkConfig.register()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

