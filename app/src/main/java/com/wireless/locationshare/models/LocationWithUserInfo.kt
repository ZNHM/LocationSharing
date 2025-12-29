package com.wireless.locationshare.models

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.Date

/**
 * 位置信息与用户信息的组合
 * Combined location and user information for display
 */
@Parcelize
data class LocationWithUserInfo(
    val userId: String,
    val userName: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double? = null,
    val accuracy: Float? = null,
    val timestamp: Date,
    val isLocationSharingEnabled: Boolean = true
) : Parcelable

