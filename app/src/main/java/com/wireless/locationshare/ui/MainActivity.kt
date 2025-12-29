package com.wireless.locationshare.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.wireless.locationshare.R
import com.wireless.locationshare.databinding.ActivityMainBinding
import com.wireless.locationshare.ui.adapter.RoomAdapter
import com.wireless.locationshare.viewmodel.MainViewModel

/**
 * 主界面Activity
 * Main activity for room management
 */
class MainActivity : AppCompatActivity() {
    
    private lateinit var binding: ActivityMainBinding
    private lateinit var viewModel: MainViewModel
    private lateinit var roomAdapter: RoomAdapter
    
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        if (!allGranted) {
            Toast.makeText(this, "需要位置权限才能使用位置共享功能", Toast.LENGTH_LONG).show()
        }
    }
    
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, "需要通知权限以保持位置共享服务运行", Toast.LENGTH_LONG).show()
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        
        // 检查用户是否已登录
        if (!viewModel.isUserLoggedIn()) {
            // 未登录，跳转到登录页面
            navigateToLogin()
            return
        }
        
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        setupUI()
        requestPermissions()
        autoLoginUser()
    }
    
    private fun setupUI() {
        // 设置RecyclerView
        roomAdapter = RoomAdapter(
            onRoomClick = { room ->
                // 点击房间项 - 使用高德地图版本
                val intent = Intent(this, AMapRoomActivity::class.java)
                intent.putExtra("ROOM_ID", room.roomId)
                intent.putExtra("ROOM_NAME", room.roomName)
                intent.putExtra("USER_ID", viewModel.getCurrentUser()?.userId)
                startActivity(intent)
            },
            onRoomLongClick = { room ->
                // 长按房间项 - 显示删除选项
                showDeleteRoomOption(room)
            }
        )
        
        binding.recyclerViewRooms.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = roomAdapter
        }
        
        // 创建房间按钮
        binding.buttonCreateRoom.setOnClickListener {
            showCreateRoomDialog()
        }
        
        // 加入房间按钮
        binding.buttonJoinRoom.setOnClickListener {
            showJoinRoomDialog()
        }
        
        // 退出登录按钮
        binding.buttonLogout.setOnClickListener {
            showLogoutDialog()
        }
        
        // 不在这里观察房间列表，等用户加载后再观察
    }
    
    private fun autoLoginUser() {
        viewModel.autoLogin { user ->
            // 显示用户信息（6位数字ID直接显示）
            binding.textViewUserId.text = "ID: ${user.userId}"
            binding.textViewUserName.text = "${user.userName}"
            
            // 加载用户的房间列表
            loadMyRooms()
        }
    }
    
    private fun loadMyRooms() {
        // 加载用户的房间
        viewModel.loadMyRooms()
        
        // 观察房间列表变化
        viewModel.myRooms.observe(this) { rooms ->
            roomAdapter.submitList(rooms)
            if (rooms.isEmpty()) {
                binding.textViewEmptyState.visibility = android.view.View.VISIBLE
                binding.textViewEmptyState.text = "还没有加入任何房间\n\n点击\"创建房间\"创建新房间\n或点击\"加入房间\"输入房间号加入"
            } else {
                binding.textViewEmptyState.visibility = android.view.View.GONE
            }
        }
    }
    
    private fun showLogoutDialog() {
        AlertDialog.Builder(this)
            .setTitle("退出登录")
            .setMessage("确定要退出当前账号吗？")
            .setPositiveButton("退出") { _, _ ->
                viewModel.logout()
                Toast.makeText(this, "已退出登录", Toast.LENGTH_SHORT).show()
                navigateToLogin()
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun navigateToLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
    
    private fun showCreateRoomDialog() {
        val input = android.widget.EditText(this)
        input.hint = "房间名称"
        
        AlertDialog.Builder(this)
            .setTitle("创建房间")
            .setView(input)
            .setPositiveButton("创建") { _, _ ->
                val roomName = input.text.toString().trim()
                if (roomName.isNotEmpty()) {
                    viewModel.createRoom(
                        roomName = roomName,
                        onSuccess = { room ->
                            Toast.makeText(this, "房间创建成功! 房间ID: ${room.roomId}", Toast.LENGTH_LONG).show()
                            // 自动进入房间 - 使用高德地图版本
                            val intent = Intent(this, AMapRoomActivity::class.java)
                            intent.putExtra("ROOM_ID", room.roomId)
                            intent.putExtra("ROOM_NAME", room.roomName)
                            intent.putExtra("USER_ID", viewModel.getCurrentUser()?.userId)
                            startActivity(intent)
                        },
                        onError = { error ->
                            Toast.makeText(this, "创建失败: $error", Toast.LENGTH_SHORT).show()
                        }
                    )
                } else {
                    Toast.makeText(this, "请输入房间名称", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun showJoinRoomDialog() {
        val input = android.widget.EditText(this)
        input.hint = "房间ID"
        
        AlertDialog.Builder(this)
            .setTitle("加入房间")
            .setMessage("请输入房间ID")
            .setView(input)
            .setPositiveButton("加入") { _, _ ->
                val roomId = input.text.toString().trim()
                if (roomId.isNotEmpty()) {
                    viewModel.joinRoom(
                        roomId = roomId,
                        onSuccess = {
                            Toast.makeText(this, "成功加入房间", Toast.LENGTH_SHORT).show()
                            // 进入房间 - 使用高德地图版本
                            val intent = Intent(this, AMapRoomActivity::class.java)
                            intent.putExtra("ROOM_ID", roomId)
                            intent.putExtra("USER_ID", viewModel.getCurrentUser()?.userId)
                            startActivity(intent)
                        },
                        onError = { error ->
                            Toast.makeText(this, "加入失败: $error", Toast.LENGTH_SHORT).show()
                        }
                    )
                } else {
                    Toast.makeText(this, "请输入房间ID", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun showDeleteRoomOption(room: com.wireless.locationshare.models.ChatRoom) {
        val currentUser = viewModel.getCurrentUser()
        
        // 检查是否是创建者
        if (room.creatorUserId != currentUser?.userId) {
            Toast.makeText(this, "只有创建者才能删除房间", Toast.LENGTH_SHORT).show()
            return
        }
        
        // 显示删除确认对话框
        AlertDialog.Builder(this)
            .setTitle("删除房间")
            .setMessage("确定要删除房间 \"${room.roomName}\" 吗？\n房间号: ${room.roomId}\n\n删除后所有成员都无法访问此房间。")
            .setPositiveButton("删除") { _, _ ->
                viewModel.deleteRoom(
                    roomId = room.roomId,
                    onSuccess = {
                        Toast.makeText(this, "房间已删除", Toast.LENGTH_SHORT).show()
                    },
                    onError = { error ->
                        Toast.makeText(this, "删除失败: $error", Toast.LENGTH_SHORT).show()
                    }
                )
            }
            .setNegativeButton("取消", null)
            .show()
    }
    
    private fun requestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        
        val needsRequest = permissions.any {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (needsRequest) {
            locationPermissionLauncher.launch(permissions.toTypedArray())
        }
    }
}

