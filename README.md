# 位置共享APP - Location Share App

​	基于Android的位置共享应用，支持房间管理和端到端加密的位置数据传输。该应用允许用户创建或加入房间，在房间内实时共享加密的位置信息，确保位置数据"可用不可见"。

## 一、核心功能

### 1. 房间管理
- **创建房间**：用户可以创建自己的位置共享房间，设置房间名称和最大成员数
- **加入房间**：通过房间ID加入现有房间
- **离开房间**：随时退出房间，停止位置共享
- **房间列表**：查看所有已加入的房间

### 2. 位置共享
- **实时位置更新**：使用Google Play Services Location API获取精确位置
- **前台服务**：通过前台服务保持位置共享持续运行
- **地图显示**：在高德地图上实时显示房间内所有成员的位置
- **可控共享**：用户可以随时开启或关闭位置共享

### 3. 隐私保护机制

#### 加密架构
本应用实现了多层加密保护：

1. **房间密钥生成**
   - 每个房间创建时自动生成AES-256密钥
   - 房间密钥用于加密所有位置数据

2. **主密钥保护**
   - 使用Google Tink库实现AEAD（Authenticated Encryption with Associated Data）
   - 房间密钥通过主密钥加密后存储
   - 主密钥存储在Android Keystore中，硬件级别保护

3. **位置数据加密**
   - 经度、纬度、海拔、精度等所有位置信息单独加密
   - 使用XChaCha20-Poly1305算法（AEAD加密）
   - 每次加密使用唯一的nonce（随机数），确保相同数据产生不同密文

4. **端到端加密**
   - 位置数据在本地加密后再传输
   - 服务器只能看到密文，无法解密实际位置
   - 只有拥有房间密钥的成员才能解密位置信息


### 4. 数据存储
- **本地数据库**：使用Room数据库存储加密的位置数据
- **离线支持**：本地缓存确保离线时数据不丢失

## 二、安装与运行

### 1、环境要求
- Android Studio Arctic Fox (2020.3.1) 或更高版本
- JDK 17
- Android SDK API 34
- Google Play Services

### 2、配置步骤

#### 1. 克隆项目
```bash
git clone <repository-url>
cd app-design
```

#### 2. 配置高德地图API Key

本应用使用高德地图SDK，适合中国大陆用户使用。

**步骤 2.1：注册高德开放平台账号**
1. 访问 [高德开放平台](https://lbs.amap.com/)
2. 注册/登录账号

**步骤 2.2：创建应用**
1. 进入控制台
2. 点击"应用管理" -> "我的应用" -> "创建新应用"
3. 填写应用名称（如：位置共享APP）
4. 提交创建

**步骤 2.3：添加Key**
1. 在应用详情页，点击"添加Key"
2. 选择服务平台：**Android平台**
3. 填写以下信息：
   - **Key名称**：如 "位置共享Key"
   - **PackageName**：`com.wireless.locationshare`
   - **SHA1安全码**：需要获取（见下方）

**步骤 2.4：获取SHA1安全码**

方式1 - 使用Gradle：
```bash
# 在项目根目录执行
./gradlew signingReport
```
在输出中找到 `SHA1` 值

方式2 - 使用keytool命令：
```bash
# Debug keystore（开发调试用）
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android

# Windows系统路径：
# keytool -list -v -keystore C:\Users\你的用户名\.android\debug.keystore -alias androiddebugkey -storepass android -keypass android
```

**步骤 2.5：配置到应用**

在 `app/src/main/AndroidManifest.xml` 中找到：
```xml
<meta-data
    android:name="com.amap.api.v2.apikey"
    android:value="YOUR_AMAP_API_KEY" />
```

将 `YOUR_AMAP_API_KEY` 替换为你从高德平台获取的真实API Key。

#### 3. 配置MockAPI（远程数据存储）

本应用使用MockAPI作为远程数据存储，支持跨设备房间共享。

**步骤 3.1：创建MockAPI项目**

1. 访问 [MockAPI.io](https://mockapi.io/)
2. 点击 "Sign up" 注册（可使用Google账号快速登录）
3. 登录后，点击 "+ New Project"
4. 项目名称输入：`LocationShare`
5. 创建成功后，您会看到API端点URL，类似：
   ```
   https://657abc1234567890.mockapi.io/api/v1/
   ```

**步骤 3.2：创建API资源**

在MockAPI项目中，依次创建以下3个资源：

**资源1 - users（用户表）**
- 点击 "+ New Resource"
- Resource name: `users`
- 添加字段：
  - `userId` - type: **string**
  - `userName` - type: **string**
  - `passwordHash` - type: **string**
  - `publicKey` - type: **string**
  - `privateKey` - type: **string**
  - `createdAt` - type: **string**
- 点击 "Create"

**资源2 - rooms（房间表）**
- 点击 "+ New Resource"
- Resource name: `rooms`
- 添加字段：
  - `roomId` - type: **string**
  - `roomName` - type: **string**
  - `creatorUserId` - type: **string**
  - `encryptedKey` - type: **string**
  - `memberIds` - type: **string**
  - `createdAt` - type: **string**
  - `isActive` - type: **boolean** (默认值: `true`)
  - `maxMembers` - type: **number** (默认值: `10`)
- 点击 "Create"

**资源3 - room_members（房间成员表）**
- 点击 "+ New Resource"
- Resource name: `room_members`
- 添加字段：
  - `roomId` - type: **string**
  - `userId` - type: **string**
  - `joinedAt` - type: **string**
- 点击 "Create"

**步骤 3.3：配置API端点到代码**

1. 复制你的MockAPI端点URL（例如：`https://657abc1234567890.mockapi.io/api/v1/`）
2. 打开文件：`app/src/main/java/com/wireless/locationshare/network/RetrofitClient.kt`
3. 找到这行：
   ```kotlin
   private const val BASE_URL = "https://YOUR_MOCKAPI_ID.mockapi.io/api/v1/"
   ```
4. 替换为你的实际API端点：
   ```kotlin
   private const val BASE_URL = "https://657abc1234567890.mockapi.io/api/v1/"
   ```

#### 4. 验证网络权限

确保 `AndroidManifest.xml` 中有以下权限（代码中已包含）：
```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
```

#### 5. 构建项目
```bash
./gradlew build
```

#### 6. 运行应用
- 连接Android设备或启动模拟器（**推荐真机测试**，GPS定位需要真实设备）
- 在Android Studio中点击Run按钮
- 或使用命令行：`./gradlew installDebug`

> **提示**：首次运行需要授予位置权限和通知权限。如果定位失败，请检查系统定位开关是否打开。

## 三、隐私与安全——双层隐私保护

### 第一层：差分隐私（Differential Privacy）
- 在加密前添加数学噪声
- 防止房间成员推断精确位置
- 基于ε-差分隐私理论，提供数学可证明的隐私保证
- 用户可选择4种隐私级别

### 第二层：端到端加密（E2EE）
- 使用XChaCha20-Poly1305 AEAD加密
- 防止服务器和网络窃听者获取位置
- 房间密钥保护，服务器无法解密
- 密钥存储在Android Keystore硬件安全模块

### 隐私级别说明

| 级别 | 噪声半径 |
|------|---------|
| 精确位置 | 0米 |
| 平衡模式 （推荐） | ~50米 |
| 高隐私 | ~200米 |
| 极致隐私 | ~500米 |
