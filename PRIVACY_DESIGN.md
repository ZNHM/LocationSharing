# 隐私保护设计文档

## 一、隐私保护目标

实现"位置数据可用不可见"的核心目标：
- **可用**：房间内成员可以看到彼此的位置
- **不可见**：服务器和第三方无法获知真实位置
- **安全**：即使数据库泄露，也无法解密位置信息

---

## 二、双层隐私保护

本项目实现了**差分隐私 + 端到端加密**的双层保护。

```
原始位置 (39.9042°N, 116.4074°E)
    ↓
┌─────────────────────────────────────┐
│  第一层：差分隐私噪声               │
│  - 添加拉普拉斯噪声                │
│  - 保护隐私预算 ε                  │
│  - 输出：带噪声位置                │
└──────────────┬──────────────────────┘
    ↓
带噪声位置 (39.9045°N, 116.4080°E)
    ↓
┌─────────────────────────────────────┐
│  第二层：端到端加密                 │
│  - XChaCha20-Poly1305 AEAD         │
│  - 房间密钥加密                    │
│  - 输出：密文                      │
└──────────────┬──────────────────────┘
    ↓
加密数据存储/传输
    ↓
服务器（无法解密，无法获知真实位置）
    ↓
房间成员解密
    ↓
看到带噪声的位置（无法推断精确位置）
```

---

## 第一层：差分隐私保护

### 1. 数学原理

**ε-差分隐私定义**：对于任意两个相邻数据集 $D$ 和 $D'$（仅差一条记录），以及任意输出集合 $S$：


$Pr[M(D) ∈ S] ≤ e^ε × Pr[M(D') ∈ S]$


其中：

- $ε$：隐私预算，越小越私密
- $M$：差分隐私机制
- $e^ε$：隐私损失上界



**地理不可区分性**：

基于极坐标的拉普拉斯机制，为地理位置专门设计：

1. 极坐标噪声采样

```kotlin
// 半径采样（Gamma分布，k=2）
fun sampleRadius(epsilon: Double): Double {
    val u1 = Random.nextDouble()
    val u2 = Random.nextDouble()
    return -(1.0 / epsilon) * (ln(u1) + ln(u2))
}

// 角度采样（均匀分布）
fun sampleAngle(): Double {
    return Random.nextDouble() * 2 * PI
}
```

2. 坐标转换

```kotlin
// 极坐标 → 笛卡尔坐标（米）
val deltaLatMeters = radius * cos(angle)
val deltaLngMeters = radius * sin(angle)

// 米 → 经纬度（考虑地球曲率）
val deltaLat = deltaLatMeters / EARTH_RADIUS * (180.0 / PI)
val deltaLng = deltaLngMeters / (EARTH_RADIUS * cos(lat * PI / 180)) * (180.0 / PI)

// 应用噪声
val noisyLat = originalLat + deltaLat
val noisyLng = originalLng + deltaLng
```

3. 隐私保证

对于距离 $d$ 内的任意两个位置 $l₁$ 和 $l₂$：


$Pr[M(l₁) = l'] / Pr[M(l₂) = l'] ≤ e^(ε × d)$

含义：攻击者无法通过观察输出位置来区分你是在 l₁ 还是 l₂。

### 2. 代码实现

核心类：`DifferentialPrivacyManager.kt`

隐私级别枚举：`PrivacyLevel.kt`

### 3. 集成到位置保存流程

详见 `LocationRepository.kt` 中 `saveEncryptedLocation` 函数。

---

## 第二层：端到端加密

### 1. 加密算法选择：AEAD加密（XChaCha20-Poly1305）

### 2. 密钥管理架构：三层密钥体系

```mermaid
flowchart TD
    %% 定义节点（保留所有原文，用换行整合层级）
    Layer1["第一层：Android Keystore<br/>- 硬件安全模块（HSM/TEE）<br/>- 密钥永不离开安全区域<br/>- 生物识别保护"]
    Layer2["第二层：主密钥（Master Key）<br/>- 存储在Keystore中<br/>- 通过Google Tink管理<br/>- 用于加密房间密钥"]
    Layer3["第三层：房间密钥（Room Key）<br/>- AES-256密钥<br/>- 每个房间一个独立密钥<br/>- 用主密钥加密后存储"]
    Layer4["位置数据（Location Data）<br/>- 用房间密钥加密<br/>- 每次加密使用唯一nonce"]

    %% 连接关系 + 标注交互逻辑
    Layer1 -.->|加密/解密| Layer2
    Layer2 -.->|加密/解密| Layer3
    Layer3 -.->|加密/解密| Layer4

    %% 样式美化（可选，增强可读性）
    classDef layerStyle fill:#f5f9ff,stroke:#1e88e5,stroke-width:1.5px,font-size:11px,rounded:1
    classDef dataStyle fill:#f0f8fb,stroke:#0069d9,stroke-width:1.5px,font-size:11px,rounded:1
    class Layer1,Layer2,Layer3 layerStyle
    class Layer4 dataStyle
```

### 3. 数据传输流程

```mermaid
flowchart TD
    A["用户设备A"] -->|"1. 获取位置 (39.9042, 116.4074)"| B["2. 使用房间密钥加密<br/>encLat = encrypt(39.9042, roomKey)<br/>encLng = encrypt(116.4074, roomKey)"]
    B --> C["加密位置数据<br/>{<br/>  encryptedLatitude: 'xK9...',<br/>  encryptedLongitude: 'yL8...',<br/>  nonce: 'zA7...'<br/>}"]
    C -->|"3. 通过HTTPS传输<br/>(TLS 1.3加密)"| D["服务器<br/>← 无法解密，只存储密文"]
    D -->|"4. 转发到房间成员"| E["用户设备B"]
    E -->|"5. 使用房间密钥解密<br/>lat = decrypt(encLat, roomKey)<br/>lng = decrypt(encLng, roomKey)"| F["6. 在地图上显示 (39.9042, 116.4074)"]

    %% 样式优化（可选，让流程更清晰）
    style A fill:#f9f,stroke:#333,stroke-width:2px
    style D fill:#9ff,stroke:#333,stroke-width:2px
    style E fill:#f9f,stroke:#333,stroke-width:2px
    style C fill:#ff9,stroke:#333,stroke-width:2px
```

