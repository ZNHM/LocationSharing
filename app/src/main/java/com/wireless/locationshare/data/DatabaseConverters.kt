package com.wireless.locationshare.data

import androidx.room.TypeConverter
import java.util.Date

/**
 * Room数据库类型转换器
 * Type converters for Room database
 */
class DatabaseConverters {
    
    @TypeConverter
    fun fromTimestamp(value: Long?): Date? {
        return value?.let { Date(it) }
    }
    
    @TypeConverter
    fun dateToTimestamp(date: Date?): Long? {
        return date?.time
    }
}

