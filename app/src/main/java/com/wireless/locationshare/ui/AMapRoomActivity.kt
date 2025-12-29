package com.wireless.locationshare.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.amap.api.location.AMapLocation
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.location.AMapLocationListener
import com.amap.api.maps2d.AMap
import com.amap.api.maps2d.CameraUpdateFactory
import com.amap.api.maps2d.MapView
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.amap.api.maps2d.model.BitmapDescriptor
import com.amap.api.maps2d.model.BitmapDescriptorFactory
import com.amap.api.maps2d.model.LatLng
import com.amap.api.maps2d.model.Marker
import com.amap.api.maps2d.model.MarkerOptions
import com.amap.api.maps2d.model.MyLocationStyle
import com.amap.api.maps2d.model.Text
import com.amap.api.maps2d.model.TextOptions
import com.wireless.locationshare.R
import com.wireless.locationshare.databinding.ActivityAmapRoomBinding
import com.wireless.locationshare.models.LocationWithUserInfo
import com.wireless.locationshare.privacy.PrivacyLevel
import com.wireless.locationshare.service.LocationSharingService
import com.wireless.locationshare.utils.UserPreferences
import com.wireless.locationshare.viewmodel.RoomViewModel

/**
 * 房间界面Activity - 使用高德地图
 * Room activity with AMap for location sharing
 */
class AMapRoomActivity : AppCompatActivity(), AMapLocationListener {
    
    private val TAG = "AMapRoomActivity"
    
    private lateinit var binding: ActivityAmapRoomBinding
    private lateinit var viewModel: RoomViewModel
    private var aMap: AMap? = null
    private lateinit var mapView: MapView
    
    private var roomId: String? = null
    private var userId: String? = null
    private var isLocationSharing = false
    
    // 高德定位客户端
    private var locationClient: AMapLocationClient? = null
    private var locationOption: AMapLocationClientOption? = null
    private var currentMarker: Marker? = null
    private var isFirstLocation = true
    
    private var locationService: LocationSharingService? = null
    private var serviceBound = false
    
    private lateinit var userPreferences: UserPreferences
    
    // 权限请求
    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        when {
            permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true -> {
                // 精确位置权限已授予
                Log.d(TAG, "位置权限已授予")
                // 只有在用户已打开位置共享开关时才启动定位
                if (isLocationSharing) {
                startLocation()
                }
            }
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true -> {
                // 粗略位置权限已授予
                Log.d(TAG, "粗略位置权限已授予")
                if (isLocationSharing) {
                startLocation()
                }
            }
            else -> {
                Toast.makeText(this, "需要位置权限才能共享位置", Toast.LENGTH_SHORT).show()
                // 如果权限被拒绝，关闭位置共享开关
                binding.switchLocationSharing.isChecked = false
            }
        }
    }
    
    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as LocationSharingService.LocalBinder
            locationService = binder.getService()
            serviceBound = true
        }
        
        override fun onServiceDisconnected(name: ComponentName?) {
            locationService = null
            serviceBound = false
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAmapRoomBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        viewModel = ViewModelProvider(this)[RoomViewModel::class.java]
        userPreferences = UserPreferences(this)
        
        roomId = intent.getStringExtra("ROOM_ID")
        userId = intent.getStringExtra("USER_ID")
        val roomName = intent.getStringExtra("ROOM_NAME")
        
        if (roomId == null || userId == null) {
            Toast.makeText(this, "房间ID或用户ID无效", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        
        title = roomName ?: "房间"
        
        // 初始化地图
        mapView = binding.mapView
        mapView.onCreate(savedInstanceState)
        
        setupMap()
        setupUI()
        ensureUserInRoomAndLoad()
    }
    
    private fun setupMap() {
        aMap = mapView.map
        
        // 设置地图UI设置
        aMap?.uiSettings?.apply {
            isZoomControlsEnabled = true
            isCompassEnabled = true
            isMyLocationButtonEnabled = true
            isScaleControlsEnabled = true
        }
        
        // 初始化高德定位（不自动启动）
        initLocation()
        
        // 监听地图移动/缩放事件，实时更新边界指示器
        aMap?.setOnCameraChangeListener(object : AMap.OnCameraChangeListener {
            override fun onCameraChange(position: com.amap.api.maps2d.model.CameraPosition?) {
                // 相机正在移动中
            }
            
            override fun onCameraChangeFinish(position: com.amap.api.maps2d.model.CameraPosition?) {
                // 相机移动结束，刷新标记位置
                refreshMarkers()
            }
        })
        
        // 观察位置数据更新
        observeLocations()
    }
    
    /**
     * 刷新标记（当地图移动/缩放后重新计算边界指示器位置）
     * Refresh markers after map movement/zoom
     */
    private fun refreshMarkers() {
        // 触发位置列表的重新观察，会自动重新计算边界位置
        viewModel.locationsWithUserInfo.value?.let { locations ->
            aMap?.clear()
            
            locations.forEach { location ->
                val position = LatLng(location.latitude, location.longitude)
                val visibleRegion = aMap?.projection?.visibleRegion
                val isVisible = visibleRegion?.let { isPositionInVisibleRegion(position, it) } ?: true
                
                if (isVisible) {
                    addMarkerAtPosition(position, location.userName, location)
                } else {
                    val boundaryPosition = calculateBoundaryPosition(position, visibleRegion!!)
                    addEdgeIndicator(boundaryPosition, location.userName, location, position)
                }
            }
        }
    }
    
    /**
     * 初始化高德定位
     */
    private fun initLocation() {
        try {
            // 初始化定位客户端
            AMapLocationClient.updatePrivacyShow(this, true, true)
            AMapLocationClient.updatePrivacyAgree(this, true)
            
            locationClient = AMapLocationClient(this)
            
            // 设置定位回调监听
            locationClient?.setLocationListener(this)
            
            // 初始化定位参数
            locationOption = AMapLocationClientOption().apply {
                // 设置定位模式为高精度模式
                locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
                // 设置定位间隔，单位毫秒，默认为2000ms
                interval = 2000
                // 设置是否返回地址信息（默认返回地址信息）
                isNeedAddress = true
                // 设置是否强制刷新WIFI，默认为强制刷新
                isWifiActiveScan = true
                // 设置是否允许模拟位置，默认为true
                isMockEnable = false
                // 设置是否单次定位
                isOnceLocation = false
                // 设置是否使用缓存定位，默认为true
                isLocationCacheEnable = true
            }
            
            // 设置定位参数
            locationClient?.setLocationOption(locationOption)
            
            Log.d(TAG, "高德定位初始化成功")
        } catch (e: Exception) {
            Log.e(TAG, "高德定位初始化失败", e)
            Toast.makeText(this, "定位初始化失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    
    /**
     * 检查位置权限
     */
    private fun checkLocationPermission() {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED -> {
                // 权限已授予，开始定位
                startLocation()
            }
            else -> {
                // 请求权限
                locationPermissionRequest.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }
    }
    
    /**
     * 开始定位
     */
    private fun startLocation() {
        try {
            locationClient?.startLocation()
            Log.d(TAG, "开始定位")
        } catch (e: Exception) {
            Log.e(TAG, "启动定位失败", e)
            Toast.makeText(this, "启动定位失败", Toast.LENGTH_SHORT).show()
        }
    }
    
    /**
     * 停止定位
     */
    private fun stopLocation() {
        try {
            locationClient?.stopLocation()
            Log.d(TAG, "停止定位")
        } catch (e: Exception) {
            Log.e(TAG, "停止定位失败", e)
        }
    }
    
    /**
     * 定位回调
     */
    override fun onLocationChanged(location: AMapLocation?) {
        if (location == null) {
            Log.w(TAG, "定位失败：location is null")
            return
        }
        
        if (location.errorCode == 0) {
            // 定位成功
            val latitude = location.latitude
            val longitude = location.longitude
            val accuracy = location.accuracy
            
            Log.d(TAG, "定位成功 - 纬度: $latitude, 经度: $longitude, 精度: ${accuracy}米")
            
            val latLng = LatLng(latitude, longitude)
            
            // 首次定位时移动地图到当前位置
            if (isFirstLocation) {
                aMap?.moveCamera(CameraUpdateFactory.newLatLngZoom(latLng, 16f))
                isFirstLocation = false
                Log.d(TAG, "首次定位，移动地图到当前位置")
            }
            
            // 更新当前位置标记
            if (currentMarker == null) {
                val markerOptions = MarkerOptions()
                    .position(latLng)
                    .title("我的位置")
                    .snippet("精度: ${accuracy}米")
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_BLUE))
                
                currentMarker = aMap?.addMarker(markerOptions)
            } else {
                currentMarker?.position = latLng
                currentMarker?.snippet = "精度: ${accuracy}米"
            }
            
            Toast.makeText(
                this, 
                "定位成功：${location.address ?: "($latitude, $longitude)"}", 
                Toast.LENGTH_SHORT
            ).show()
            
        } else {
            // 定位失败
            val errorInfo = when (location.errorCode) {
                7 -> "定位失败：高德 Key 校验失败(错误码7)\n" +
                    "请检查：Manifest 里的 com.amap.api.v2.apikey 是否为真实 Key；\n" +
                    "以及高德控制台里 Key 绑定的包名/SHA1 是否与当前安装包一致。\n" +
                    "详细：${location.errorInfo}"
                10 -> "定位失败：定位服务启动失败(错误码10)\n" +
                    "请检查：系统定位开关已打开、应用定位权限已授予(精确/粗略)、网络可用；\n" +
                    "若仍失败，确认 Manifest 已声明 com.amap.api.location.APSService。\n" +
                    "详细：${location.errorInfo}"
                else -> "定位失败\n错误码: ${location.errorCode}\n错误信息: ${location.errorInfo}"
            }
            Log.e(TAG, errorInfo)
            Toast.makeText(this, errorInfo, Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun setupUI() {
        // 位置共享切换按钮
        binding.switchLocationSharing.setOnCheckedChangeListener { _, isChecked ->
            toggleLocationSharing(isChecked)
        }
        
        // 位置列表按钮
        binding.buttonLocationList.setOnClickListener {
            showLocationList()
        }
        
        // 隐私级别按钮
        binding.buttonPrivacyLevel.setOnClickListener {
            showPrivacyLevelDialog()
        }
        
        // 离开房间按钮
        binding.buttonLeaveRoom.setOnClickListener {
            showLeaveRoomDialog()
        }
        
        // 删除房间按钮（只对创建者可见）
        binding.buttonDeleteRoom.setOnClickListener {
            showDeleteRoomDialog()
        }
        
        // 显示房间信息按钮
        binding.buttonRoomInfo.setOnClickListener {
            showRoomInfo()
        }
    }
    
    /**
     * 确保用户在房间中，然后加载数据
     * Ensure user is in room before loading data
     */
    private fun ensureUserInRoomAndLoad() {
        val rId = roomId ?: return
        val uId = userId ?: return
        
        // 先确保用户在房间成员中
        viewModel.ensureUserInRoom(rId, uId) { success ->
            if (success) {
                Log.d(TAG, "User is now in room, loading data...")
                loadRoomData()
            } else {
                Log.e(TAG, "Failed to ensure user in room")
                Toast.makeText(this, "无法加入房间", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun loadRoomData() {
        roomId?.let { id ->
            viewModel.loadRoom(id)
            
            viewModel.currentRoom.observe(this) { room ->
                room?.let {
                    binding.textViewRoomName.text = "房间: ${it.roomName}"
                    // 如果房间ID比较短（<=8位），显示完整ID，否则截断
                    binding.textViewRoomId.text = if (it.roomId.length <= 8) {
                        "房间号: ${it.roomId}"
                    } else {
                        "ID: ${it.roomId.take(8)}..."
                    }
                    
                    // 如果当前用户是创建者，显示删除按钮
                    if (it.creatorUserId == userId) {
                        binding.buttonDeleteRoom.visibility = android.view.View.VISIBLE
                    } else {
                        binding.buttonDeleteRoom.visibility = android.view.View.GONE
                    }
                }
            }
            
            // 观察从网络获取的成员数（来自 MockAPI）
            viewModel.memberCountFromNetwork.observe(this) { count ->
                Log.d(TAG, "Network member count updated: $count members")
                binding.textViewMemberCount.text = "成员数: $count"
            }
            
            // 也观察本地成员列表（用于其他用途，但不显示成员数）
            viewModel.members.observe(this) { members ->
                Log.d(TAG, "Local members updated: ${members.size} members")
                members.forEach { member ->
                    Log.d(TAG, "  - Local member: userId=${member.userId}, joinedAt=${member.joinedAt}")
                }
            }
        }
    }
    
    private fun observeLocations() {
        viewModel.locationsWithUserInfo.observe(this) { locations ->
            Log.d(TAG, "Locations updated: ${locations.size} locations")
            
            aMap?.clear()
            
            // 在地图上显示所有位置，使用用户名
            locations.forEachIndexed { index, location ->
                val position = LatLng(location.latitude, location.longitude)
                
                Log.d(TAG, "  - Location $index: user=${location.userName}, lat=${location.latitude}, lng=${location.longitude}")
                
                // 检查位置是否在可见区域内
                val visibleRegion = aMap?.projection?.visibleRegion
                val isVisible = visibleRegion?.let { isPositionInVisibleRegion(position, it) } ?: true
                
                if (isVisible) {
                    // 位置在可见区域内，显示在实际位置
                    addMarkerAtPosition(position, location.userName, location)
                } else {
                    // 位置在可见区域外，显示在边界
                    val boundaryPosition = calculateBoundaryPosition(position, visibleRegion!!)
                    addEdgeIndicator(boundaryPosition, location.userName, location, position)
                }
            }
            
            // 首次加载时移动到第一个位置（只执行一次）
            if (locations.isNotEmpty() && isFirstLocation) {
                val firstLocation = locations.first()
                val position = LatLng(firstLocation.latitude, firstLocation.longitude)
                aMap?.moveCamera(CameraUpdateFactory.newLatLngZoom(position, 15f))
                // isFirstLocation 在这里不改变，因为这是观察其他用户位置，不是自己的定位
            }
        }
    }
    
    /**
     * 判断位置是否在可见区域内
     * Check if position is within visible region
     */
    private fun isPositionInVisibleRegion(position: LatLng, visibleRegion: com.amap.api.maps2d.model.VisibleRegion): Boolean {
        val bounds = visibleRegion.latLngBounds
        return bounds.contains(position)
    }
    
    /**
     * 计算边界位置（地图中心到目标位置的连线与边界的交点）
     * Calculate boundary position where the line from map center to target intersects the boundary
     */
    private fun calculateBoundaryPosition(targetPosition: LatLng, visibleRegion: com.amap.api.maps2d.model.VisibleRegion): LatLng {
        val projection = aMap?.projection ?: return targetPosition
        val bounds = visibleRegion.latLngBounds
        
        // 获取地图中心点
        val centerLatLng = aMap?.cameraPosition?.target ?: return targetPosition
        
        // 将经纬度转换为屏幕坐标
        val centerPoint = projection.toScreenLocation(centerLatLng)
        val targetPoint = projection.toScreenLocation(targetPosition)
        
        // 获取屏幕尺寸
        val screenWidth = mapView.width.toFloat()
        val screenHeight = mapView.height.toFloat()
        
        // 计算方向向量
        val dx = targetPoint.x - centerPoint.x
        val dy = targetPoint.y - centerPoint.y
        
        // 计算与屏幕边界的交点
        val intersectionPoint = calculateScreenIntersection(
            centerPoint.x.toFloat(), centerPoint.y.toFloat(),
            dx.toFloat(), dy.toFloat(),
            screenWidth, screenHeight
        )
        
        // 将屏幕坐标转换回经纬度
        return projection.fromScreenLocation(android.graphics.Point(
            intersectionPoint.x.toInt(),
            intersectionPoint.y.toInt()
        ))
    }
    
    /**
     * 计算射线与屏幕边界的交点
     * Calculate intersection of ray with screen boundaries
     */
    private fun calculateScreenIntersection(
        centerX: Float, centerY: Float,
        dirX: Float, dirY: Float,
        screenWidth: Float, screenHeight: Float
    ): android.graphics.PointF {
        // 留出一些边距（避免标记完全贴边）
        val margin = 80f
        val left = margin
        val right = screenWidth - margin
        val top = margin
        val bottom = screenHeight - margin
        
        // 计算与四条边的交点，取最近的一个
        var minT = Float.MAX_VALUE
        var intersectionX = centerX
        var intersectionY = centerY
        
        // 与右边界相交
        if (dirX > 0) {
            val t = (right - centerX) / dirX
            val y = centerY + t * dirY
            if (t > 0 && y >= top && y <= bottom && t < minT) {
                minT = t
                intersectionX = right
                intersectionY = y
            }
        }
        
        // 与左边界相交
        if (dirX < 0) {
            val t = (left - centerX) / dirX
            val y = centerY + t * dirY
            if (t > 0 && y >= top && y <= bottom && t < minT) {
                minT = t
                intersectionX = left
                intersectionY = y
            }
        }
        
        // 与下边界相交
        if (dirY > 0) {
            val t = (bottom - centerY) / dirY
            val x = centerX + t * dirX
            if (t > 0 && x >= left && x <= right && t < minT) {
                minT = t
                intersectionX = x
                intersectionY = bottom
            }
        }
        
        // 与上边界相交
        if (dirY < 0) {
            val t = (top - centerY) / dirY
            val x = centerX + t * dirX
            if (t > 0 && x >= left && x <= right && t < minT) {
                minT = t
                intersectionX = x
                intersectionY = top
            }
        }
        
        return android.graphics.PointF(intersectionX, intersectionY)
    }
    
    /**
     * 在实际位置添加标记
     * Add marker at actual position
     */
    private fun addMarkerAtPosition(position: LatLng, userName: String, location: LocationWithUserInfo) {
        // 创建标记（使用放大的图标）
        val markerOptions = MarkerOptions()
            .position(position)
            .title(userName)
            .snippet(buildLocationSnippet(location))
            .icon(getLargeMarkerIcon())
        
        aMap?.addMarker(markerOptions)
        
        // 在标记下方添加文本标签显示用户名
        val textOptions = TextOptions()
            .position(position)
            .text(userName)
            .fontSize(64)
            .fontColor(android.graphics.Color.BLACK)
            .backgroundColor(android.graphics.Color.WHITE)
            .align(Text.ALIGN_CENTER_HORIZONTAL, Text.ALIGN_TOP)
        
        aMap?.addText(textOptions)
    }
    
    /**
     * 在边界位置添加指示器（用于屏幕外的位置）
     * Add edge indicator for off-screen positions
     */
    private fun addEdgeIndicator(position: LatLng, userName: String, location: LocationWithUserInfo, actualPosition: LatLng) {
        // 创建边界指示标记（使用带透明度的橙红色图标）
        val markerOptions = MarkerOptions()
            .position(position)
            .title("$userName (屏幕外)")
            .snippet(buildLocationSnippet(location))
            .icon(getEdgeIndicatorIcon(0.8f)) // 传入透明度参数
        
        aMap?.addMarker(markerOptions)
        
        // 在标记下方添加文本标签显示用户名（添加箭头符号）
        val textOptions = TextOptions()
            .position(position)
            .text("→ $userName")
            .fontSize(56)
            .fontColor(android.graphics.Color.parseColor("#FF5722"))
            .backgroundColor(android.graphics.Color.WHITE)
            .align(Text.ALIGN_CENTER_HORIZONTAL, Text.ALIGN_TOP)
        
        aMap?.addText(textOptions)
    }
    
    /**
     * 获取放大的标记图标
     * Get large marker icon
     */
    private fun getLargeMarkerIcon(): BitmapDescriptor {
        // 创建一个放大的圆形标记（蓝色）
        val size = 120 // 图标大小（像素）
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        
        val paint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.parseColor("#4A90E2") // 蓝色
            style = Paint.Style.FILL
        }
        
        // 绘制外圆（主体）
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5, paint)
        
        // 绘制白色边框
        paint.apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 8f
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5, paint)
        
        // 绘制中心白点
        paint.apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 6f, paint)
        
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }
    
    /**
     * 获取边界指示器图标（用于屏幕外位置）
     * Get edge indicator icon for off-screen positions
     */
    private fun getEdgeIndicatorIcon(alpha: Float = 1.0f): BitmapDescriptor {
        // 创建一个橙色的圆形标记（表示屏幕外）
        val size = 100 // 稍小一点
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        
        val paint = Paint().apply {
            isAntiAlias = true
            // 应用透明度到颜色
            val baseColor = android.graphics.Color.parseColor("#FF5722") // 橙红色
            this.color = android.graphics.Color.argb(
                (255 * alpha).toInt(),
                android.graphics.Color.red(baseColor),
                android.graphics.Color.green(baseColor),
                android.graphics.Color.blue(baseColor)
            )
            style = Paint.Style.FILL
        }
        
        // 绘制外圆（主体）
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5, paint)
        
        // 绘制白色边框
        paint.apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5, paint)
        
        // 绘制箭头（指向实际位置）
        paint.apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
        val path = android.graphics.Path()
        path.moveTo(size / 2f, size / 4f)
        path.lineTo(size / 2f - 15f, size / 2f)
        path.lineTo(size / 2f + 15f, size / 2f)
        path.close()
        canvas.drawPath(path, paint)
        
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }
    
    /**
     * 构建位置标记的详细信息
     * Build location marker snippet
     */
    private fun buildLocationSnippet(location: LocationWithUserInfo): String {
        val parts = mutableListOf<String>()
        
        if (location.accuracy != null) {
            parts.add("精度: ${String.format("%.1f", location.accuracy)}米")
        }
        
        parts.add("时间: ${formatShortTime(location.timestamp)}")
        
        return parts.joinToString(" | ")
    }
    
    /**
     * 格式化简短时间
     * Format short time string
     */
    private fun formatShortTime(date: java.util.Date): String {
        val now = java.util.Date()
        val diffMillis = now.time - date.time
        val diffMinutes = diffMillis / (60 * 1000)
        val diffHours = diffMillis / (60 * 60 * 1000)
        
        return when {
            diffMinutes < 1 -> "刚刚"
            diffMinutes < 60 -> "${diffMinutes}分钟前"
            diffHours < 24 -> "${diffHours}小时前"
            else -> {
                val sdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                sdf.format(date)
            }
        }
    }
    
    /**
     * 显示位置列表对话框
     * Show location list dialog
     */
    private fun showLocationList() {
        val dialogView = layoutInflater.inflate(com.wireless.locationshare.R.layout.dialog_location_list, null)
        val recyclerView = dialogView.findViewById<androidx.recyclerview.widget.RecyclerView>(
            com.wireless.locationshare.R.id.recycler_view_locations
        )
        val emptyState = dialogView.findViewById<android.widget.TextView>(
            com.wireless.locationshare.R.id.text_empty_state
        )
        
        val adapter = LocationListAdapter { location ->
            // 点击列表项时，在地图上定位到该用户
            val position = LatLng(location.latitude, location.longitude)
            aMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(position, 17f))
            // 关闭对话框
            (dialogView.parent as? android.view.ViewGroup)?.let { parent ->
                (parent.parent as? AlertDialog)?.dismiss()
            }
        }
        
        recyclerView.adapter = adapter
        
        viewModel.locationsWithUserInfo.observe(this) { locations ->
            if (locations.isEmpty()) {
                recyclerView.visibility = android.view.View.GONE
                emptyState.visibility = android.view.View.VISIBLE
            } else {
                recyclerView.visibility = android.view.View.VISIBLE
                emptyState.visibility = android.view.View.GONE
                adapter.submitList(locations)
            }
        }
        
        AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton("关闭", null)
            .show()
    }
    
    private fun toggleLocationSharing(enabled: Boolean) {
        val rId = roomId ?: return
        val uId = userId ?: return
        
        if (enabled) {
            // 打开位置共享时，先检查权限
            checkLocationPermissionAndStart(rId, uId)
        } else {
            // 关闭位置共享
            stopLocationSharing()
            isLocationSharing = false
            viewModel.updateLocationSharingStatus(rId, uId, false)
        }
    }
    
    /**
     * 检查位置权限并开始位置共享
     * Check location permission and start location sharing
     */
    private fun checkLocationPermissionAndStart(roomId: String, userId: String) {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED -> {
                // 权限已授予，开始定位和位置共享
                startLocationSharing(roomId, userId)
                isLocationSharing = true
                viewModel.updateLocationSharingStatus(roomId, userId, true)
            }
            else -> {
                // 请求权限
                isLocationSharing = true // 先设置状态，权限回调中会检查
                locationPermissionRequest.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }
    }
    
    private fun startLocationSharing(roomId: String, userId: String) {
        // 启动本地定位（用于显示自己的位置）
        startLocation()
        
        // 启动位置共享服务
        val intent = Intent(this, LocationSharingService::class.java).apply {
            action = LocationSharingService.ACTION_START_SHARING
            putExtra(LocationSharingService.EXTRA_ROOM_ID, roomId)
            putExtra(LocationSharingService.EXTRA_USER_ID, userId)
        }
        startService(intent)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        
        Toast.makeText(this, "开始共享位置", Toast.LENGTH_SHORT).show()
    }
    
    private fun stopLocationSharing() {
        // 停止本地定位
        stopLocation()
        
        // 停止位置共享服务
        val intent = Intent(this, LocationSharingService::class.java).apply {
            action = LocationSharingService.ACTION_STOP_SHARING
        }
        startService(intent)
        
        if (serviceBound) {
            unbindService(serviceConnection)
            serviceBound = false
        }
        
        Toast.makeText(this, "停止共享位置", Toast.LENGTH_SHORT).show()
    }
    
    /**
     * 显示隐私级别选择对话框
     * Show privacy level selection dialog
     */
    private fun showPrivacyLevelDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_privacy_level, null)
        val radioGroup = dialogView.findViewById<android.widget.RadioGroup>(R.id.radio_group_privacy_level)
        
        // 设置当前选中的隐私级别
        val currentLevel = userPreferences.getPrivacyLevel()
        when (currentLevel) {
            PrivacyLevel.PRECISE -> radioGroup.check(R.id.radio_precise)
            PrivacyLevel.BALANCED -> radioGroup.check(R.id.radio_balanced)
            PrivacyLevel.PRIVATE -> radioGroup.check(R.id.radio_private)
            PrivacyLevel.MAXIMUM -> radioGroup.check(R.id.radio_maximum)
        }
        
        AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton("确定") { _, _ ->
                // 保存选择的隐私级别
                val selectedLevel = when (radioGroup.checkedRadioButtonId) {
                    R.id.radio_precise -> PrivacyLevel.PRECISE
                    R.id.radio_balanced -> PrivacyLevel.BALANCED
                    R.id.radio_private -> PrivacyLevel.PRIVATE
                    R.id.radio_maximum -> PrivacyLevel.MAXIMUM
                    else -> PrivacyLevel.BALANCED
                }
                
                userPreferences.setPrivacyLevel(selectedLevel)
                
                Toast.makeText(
                    this,
                    "隐私级别已设置为: ${selectedLevel.displayName}",
                    Toast.LENGTH_SHORT
                ).show()
                
                Log.d(TAG, "Privacy level changed to: ${selectedLevel.displayName} (epsilon=${selectedLevel.epsilon})")
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun showRoomInfo() {
        roomId?.let { id ->
            viewModel.getMemberCount(id) { count ->
                val room = viewModel.currentRoom.value
                val privacyLevel = userPreferences.getPrivacyLevel()
                val info = """
                    房间名称: ${room?.roomName}
                    房间ID: ${room?.roomId}
                    成员数量: $count / ${room?.maxMembers}
                    创建时间: ${room?.createdAt}
                    
                    当前隐私级别: ${privacyLevel.displayName}
                    ${privacyLevel.getDescription()}
                """.trimIndent()
                
                AlertDialog.Builder(this)
                    .setTitle("房间信息")
                    .setMessage(info)
                    .setPositiveButton("确定", null)
                    .show()
            }
        }
    }
    
    private fun showLeaveRoomDialog() {
        AlertDialog.Builder(this)
            .setTitle("离开房间")
            .setMessage("确定要离开这个房间吗？")
            .setPositiveButton("确定") { _, _ ->
                leaveRoom()
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun showDeleteRoomDialog() {
        AlertDialog.Builder(this)
            .setTitle("删除房间")
            .setMessage("确定要删除这个房间吗？删除后所有成员都无法访问此房间。")
            .setPositiveButton("删除") { _, _ ->
                deleteRoom()
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun leaveRoom() {
        if (isLocationSharing) {
            stopLocationSharing()
        }
        
        roomId?.let { rId ->
            userId?.let { uId ->
                viewModel.leaveRoom(rId, uId) {
                    Toast.makeText(this, "已离开房间", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }
    
    private fun deleteRoom() {
        if (isLocationSharing) {
            stopLocationSharing()
        }
        
        roomId?.let { rId ->
            viewModel.deleteRoom(rId) {
                Toast.makeText(this, "房间已删除", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }
    
    // 地图生命周期管理
    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }
    
    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        
        // 停止定位
        stopLocation()
        
        // 销毁定位客户端
        locationClient?.onDestroy()
        locationClient = null
        
        // 销毁地图
        mapView.onDestroy()
        
        // 解绑服务
        if (serviceBound) {
            unbindService(serviceConnection)
        }
    }
    
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mapView.onSaveInstanceState(outState)
    }
}

