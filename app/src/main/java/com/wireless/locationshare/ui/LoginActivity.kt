package com.wireless.locationshare.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doOnTextChanged
import androidx.lifecycle.ViewModelProvider
import com.wireless.locationshare.databinding.ActivityLoginBinding
import com.wireless.locationshare.viewmodel.MainViewModel

/**
 * 登录/注册界面
 * Login/Register activity
 */
class LoginActivity : AppCompatActivity() {
    
    private lateinit var binding: ActivityLoginBinding
    private lateinit var viewModel: MainViewModel
    private var isRegisterMode = false
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        
        setupUI()
        setLoginMode() // 默认登录模式
    }
    
    private fun setupUI() {
        // 登录模式按钮
        binding.buttonLoginMode.setOnClickListener {
            setLoginMode()
        }
        
        // 注册模式按钮
        binding.buttonRegisterMode.setOnClickListener {
            setRegisterMode()
        }
        
        // 提交按钮
        binding.buttonSubmit.setOnClickListener {
            if (isRegisterMode) {
                handleRegister()
            } else {
                handleLogin()
            }
        }
        
        // 输入监听
        binding.editTextUsername.doOnTextChanged { _, _, _, _ ->
            binding.layoutUsername.error = null
        }
        
        binding.editTextPassword.doOnTextChanged { _, _, _, _ ->
            binding.layoutPassword.error = null
        }
        
        binding.editTextConfirmPassword.doOnTextChanged { _, _, _, _ ->
            binding.layoutConfirmPassword.error = null
        }
    }
    
    private fun setLoginMode() {
        isRegisterMode = false
        
        // 更新UI
        binding.buttonLoginMode.isEnabled = false
        binding.buttonRegisterMode.isEnabled = true
        binding.layoutUsername.hint = "用户名 或 ID"
        binding.layoutConfirmPassword.visibility = android.view.View.GONE
        binding.textViewHint.text = "登录时可输入用户名或ID"
        binding.buttonSubmit.text = "登录"
        
        // 清空输入
        binding.editTextUsername.text?.clear()
        binding.editTextPassword.text?.clear()
        binding.editTextConfirmPassword.text?.clear()
    }
    
    private fun setRegisterMode() {
        isRegisterMode = true
        
        // 更新UI
        binding.buttonLoginMode.isEnabled = true
        binding.buttonRegisterMode.isEnabled = false
        binding.layoutUsername.hint = "用户名"
        binding.layoutConfirmPassword.visibility = android.view.View.VISIBLE
        binding.textViewHint.text = "注册后将自动分配6位数字ID"
        binding.buttonSubmit.text = "注册"
        
        // 清空输入
        binding.editTextUsername.text?.clear()
        binding.editTextPassword.text?.clear()
        binding.editTextConfirmPassword.text?.clear()
    }
    
    private fun handleLogin() {
        val userNameOrId = binding.editTextUsername.text.toString().trim()
        val password = binding.editTextPassword.text.toString()
        
        // 验证输入
        if (userNameOrId.isEmpty()) {
            binding.layoutUsername.error = "请输入用户名或ID"
            return
        }
        
        if (password.isEmpty()) {
            binding.layoutPassword.error = "请输入密码"
            return
        }
        
        // 禁用按钮防止重复点击
        binding.buttonSubmit.isEnabled = false
        
        viewModel.login(
            userNameOrId = userNameOrId,
            password = password,
            onSuccess = { user ->
                Toast.makeText(this, "登录成功！欢迎回来，${user.userName}", Toast.LENGTH_SHORT).show()
                navigateToMain()
            },
            onError = { error ->
                binding.buttonSubmit.isEnabled = true
                Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            }
        )
    }
    
    private fun handleRegister() {
        val userName = binding.editTextUsername.text.toString().trim()
        val password = binding.editTextPassword.text.toString()
        val confirmPassword = binding.editTextConfirmPassword.text.toString()
        
        // 验证输入
        if (userName.isEmpty()) {
            binding.layoutUsername.error = "请输入用户名"
            return
        }
        
        if (userName.length < 2) {
            binding.layoutUsername.error = "用户名至少2个字符"
            return
        }
        
        if (password.isEmpty()) {
            binding.layoutPassword.error = "请输入密码"
            return
        }
        
        if (password.length < 6) {
            binding.layoutPassword.error = "密码至少6个字符"
            return
        }
        
        if (confirmPassword != password) {
            binding.layoutConfirmPassword.error = "两次密码输入不一致"
            return
        }
        
        // 禁用按钮防止重复点击
        binding.buttonSubmit.isEnabled = false
        
        viewModel.registerUser(
            userName = userName,
            password = password,
            onSuccess = { user ->
                Toast.makeText(
                    this, 
                    "注册成功！\n用户名: ${user.userName}\n您的ID: ${user.userId}\n请妥善保管", 
                    Toast.LENGTH_LONG
                ).show()
                navigateToMain()
            },
            onError = { error ->
                binding.buttonSubmit.isEnabled = true
                Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            }
        )
    }
    
    private fun navigateToMain() {
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
    
    override fun onBackPressed() {
        // 禁止返回，必须登录
        // 如果需要允许返回，取消注释下面这行
        // super.onBackPressed()
    }
}

