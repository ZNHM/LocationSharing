package com.wireless.locationshare.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.wireless.locationshare.data.dao.*
import com.wireless.locationshare.models.*

/**
 * 应用程序数据库
 * Main database class for the application
 */
@Database(
    entities = [
        ChatRoom::class,
        User::class,
        RoomMember::class,
        EncryptedLocation::class,
        LocationShareState::class
    ],
    version = 2,  // 增加版本号，因为User添加了passwordHash字段
    exportSchema = false
)
@TypeConverters(DatabaseConverters::class)
abstract class AppDatabase : RoomDatabase() {
    
    abstract fun roomDao(): RoomDao
    abstract fun userDao(): UserDao
    abstract fun roomMemberDao(): RoomMemberDao
    abstract fun encryptedLocationDao(): EncryptedLocationDao
    abstract fun locationShareStateDao(): LocationShareStateDao
    
    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null
        
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "location_share_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

