# 架构设计文档

## 一、系统架构概述

本应用采用MVVM（Model-View-ViewModel）架构模式，结合Repository模式实现数据访问层的抽象。

## 二、架构层次

```mermaid
flowchart TD
    subgraph UI Layer
        UI["UI Layer
(Activity, Fragment, Adapter, View Binding)
- LoginActivity
- MainActivity
- AMapRoomActivity
- Adapters"]
    end
    
    subgraph ViewModel Layer
        VM["ViewModel Layer
(MainViewModel, RoomViewModel)
- 管理UI状态
- 处理用户交互
- 协调Repository"]
    end
    
    subgraph Repository Layer
        REPO["Repository Layer
(RoomRepository, UserRepository, LocationRepository)
- 业务逻辑
- 数据协调
- DP噪声添加（LocationRepository）"]
    end
    
    subgraph Data Sources
        DS["Data Sources
- Room Database
- DAO层
- SharedPrefs
- Network API"]
    end
    
    subgraph Services
        S["Services
- LocationSharing
- Crypto (Tink)
- DPManager
- AMapLocation"]
    end

    %% 连接关系（保留原交互说明）
    UI -->|LiveData观察| VM
    VM -->|协程调用| REPO
    REPO --> DS
    REPO --> S

    %% 可选美化样式（提升可读性，不影响核心逻辑）
    classDef layerStyle fill:#f8f9fa,stroke:#2196f3,stroke-width:1px,rounded:1,font-size:11px
    class UI,VM,REPO,DS,S layerStyle
```

## 三、核心组件

### 1. 数据模型层 (Models)

#### 实体类
- **Room**: 房间实体，包含房间ID、名称、加密密钥等
- **User**: 用户实体，包含用户ID、公私钥对等
- **RoomMember**: 房间成员关联实体
- **EncryptedLocation**: 加密的位置数据实体
- **LocationShareState**: 位置共享状态实体

所有实体类都使用 `@Entity` 注解标记，由Room数据库管理。

### 2. 数据访问层 (DAO)

每个实体对应一个DAO接口：
- **RoomDao**: 房间数据访问
- **UserDao**: 用户数据访问
- **RoomMemberDao**: 成员关系数据访问
- **EncryptedLocationDao**: 位置数据访问
- **LocationShareStateDao**: 共享状态数据访问

使用 `suspend` 函数支持协程，`LiveData` 支持响应式更新。

### 3. 数据库层 (Database)

**AppDatabase**
- 继承自 `RoomDatabase`
- 单例模式
- 使用 `@Database` 注解声明所有实体
- 提供所有DAO的访问接口

### 4. 仓库层 (Repository)

#### RoomRepository
负责房间相关的业务逻辑：
- 创建房间（生成密钥、加密存储）
- 加入/离开房间
- 管理房间成员
- 解密房间密钥

#### UserRepository
负责用户相关的业务逻辑：
- 创建用户（生成密钥对）
- 更新用户信息
- 管理用户状态

#### LocationRepository
负责位置数据的业务逻辑：
- 加密位置数据
- 解密位置数据
- 存储和查询位置
- 管理共享状态

### 5. ViewModel层

#### MainViewModel
主界面的ViewModel：
- 管理房间列表
- 处理创建/加入房间操作
- 管理当前用户状态

#### RoomViewModel
房间界面的ViewModel：
- 管理当前房间信息
- 加载和解密位置数据
- 管理房间成员列表

### 6. 服务层 (Services)

#### LocationSharingService
前台服务，负责持续的位置共享：
- 获取位置更新
- 加密位置数据
- 存储到本地数据库
- 显示通知

#### LocationManager
位置服务的封装：
- 权限检查
- 获取位置更新
- 提供Flow接口

### 7. 加密层 (Crypto)

#### CryptoManager
核心加密管理器：
- 基于Google Tink实现
- 密钥生成和管理
- AEAD加密/解密
- 支持多种数据类型加密

**加密流程**：
1. 主密钥存储在Android Keystore（硬件保护）
2. 房间密钥使用主密钥加密后存储
3. 位置数据使用房间密钥加密
4. 每次加密使用唯一nonce

### 8. 网络层 (Network)

#### ApiService
定义REST API接口：
- 房间管理API
- 位置数据同步API
- 成员管理API

#### NetworkRepository
网络请求的封装：
- 处理API调用
- 错误处理
- 返回Result类型

#### RetrofitClient
Retrofit单例：
- 配置OkHttp
- 添加日志拦截器
- 设置超时时间

### 9. UI层

#### MainActivity
主界面：
- 显示房间列表
- 创建/加入房间
- 显示用户信息

#### RoomActivity
房间界面：
- 显示Google地图
- 显示成员位置
- 控制位置共享
- 显示房间信息

#### Adapters
- **RoomAdapter**: 房间列表适配器

