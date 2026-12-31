<div align="center">

# WTMVoiceTool

**《战争雷霆手游》(War Thunder Mobile) Android 原生语音包管理、PC 端游适配与 FMOD 自制工坊**

[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Haze-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Build](https://img.shields.io/github/actions/workflow/status/NekoCeQ/WTM-Voice-Tool/build-apk.yml?branch=main&style=flat-square&label=CI%20Build)](https://github.com/NekoCeQ/WTM-Voice-Tool/actions)
[![Release](https://img.shields.io/github/v/release/NekoCeQ/WTM-Voice-Tool?style=flat-square&color=E8A838)](https://github.com/NekoCeQ/WTM-Voice-Tool/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue?style=flat-square)](LICENSE)
![Built with Antigravity](https://img.shields.io/badge/Built%20with-Antigravity%20(Google%20DeepMind)-1A73E8?style=flat-square&logo=googlegemini&logoColor=white)

</div>

---

## 简介

`WTMVoiceTool` 是一款专为 **《战争雷霆手游》（War Thunder Mobile, `com.gaijingames.wtm`）** 设计的 Android 原生语音包工具，集 **启动前还原与大厅热替换启动器**、**PC 端游语音包一键适配**、**FMOD `.bank` 自制语音工坊**、**WT Live 社区音效资源浏览** 与 **游戏音频目录浏览器** 于一体。

默认管理的游戏音频目录：

```text
/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound/
```

> 包名与目标目录均可在应用内「设置」中自定义，以兼容不同区服或测试客户端。

---

## 核心特性

### 1. 启动前还原 · 大厅一键热替换

《战争雷霆手游》在启动加载阶段通常会检查本地音频文件，若在启动前直接修改 `.bank` 文件，客户端可能会重新下载原版文件将其覆盖。`WTMVoiceTool` 通过在特定时序备份、还原与替换本地音频文件来协助管理语音包（受系统后台限制与游戏版本策略影响，**无法保证**游戏侧校验结果或守护进程在所有机型上持续存活）：

1. **启动前尝试还原原版**：点击首页「安全启动 War Thunder Mobile」前，检查并尝试将已修改的音频还原为经 SHA-256 与大小校验的原版备份，使启动阶段目录尽量保持原版状态。
2. **边缘自动吸边悬浮胶囊**：进入游戏主大厅后，轻点贴边单按钮「替换语音」即可执行文件替换（支持拖动并松手自动贴合屏幕左/右边缘，不遮挡按键）。
3. **静默收起与失败重试**：替换成功后胶囊变绿提示并在 2 秒后自动隐藏；若发生异常则保留重试按钮，随时可一键重试。
4. **退出游戏尝试自动还原**：后台进程守护检测到游戏进程退出后，自动尝试将目录还原为原版文件（若系统强杀后台守护进程，下次启动前可再次手动或通过安全启动触发还原）。

### 2. 多引擎存储权限支持（Root / Shizuku / 内置无线 ADB / SAF）

针对 Android 11–15+ 对 `Android/data` 目录的严格分区存储限制，内置四层独立存储引擎，可在「设置 → 权限引擎」中按需点选当前使用的引擎（不自动静默回退，不可用时直接提示原因）：

| 引擎 | 适用场景 | 核心实现 |
| :--- | :--- | :--- |
| **Root** | Magisk / KernelSU / APatch 设备 | 基于 `libsu 6.0.0` + `FLAG_MOUNT_MASTER`，原子替换并自动修复文件权限与 SELinux 上下文 |
| **Shizuku** | 免 Root（已安装 Shizuku） | 自定义 `UserService`（AIDL）+ `ParcelFileDescriptor` 流式传输，超时自动降级 Shizuku 原生流式直连 |
| **内置无线 ADB** | 免 Root（无需安装 Shizuku，Android 11+） | 基于 `libadb-android` 通知栏无线配对，激活后拉起独立离线保活守护进程，断 Wi-Fi 切流量通常不受影响（Android 14+ / HyperOS / ColorOS / OriginOS 请保持系统无线调试开关开启） |
| **SAF** | Android 12 及以下支持授权 `Android/data` 的系统（Android 13+ 已锁定） | 基于 `DocumentFile` 树形 URI 读写 |

### 3. 语音包管理与智能导入分流

- 支持导入 **`.zip` 压缩包**、**单个/多个 `.bank` 文件** 或 **整个文件夹**，自动剥离 `sound/mod/` 等冗余层级并内置 Zip Slip 安全防护。
- **双槽叠加**：支持语音包与纯音效包（如炮声/引擎音效）同时选中叠加生效，互不覆盖。
- **智能端游识别与预加载偏移校验**：导入时自动扫描包内特征（如 `sound/mod/`、`config.blk`、端游命名规则）并检测 `mobile_base.assets.bank` / `mobile.assets.bank` 的预加载偏移一致性，命中 PC 端游包或旧版非原位适配包时自动从底部弹出引导至「PC 适配」。
- **原版保险箱与防混包切换**：首次替换自动校验 SHA-256 并备份原版；切换不同语音包时自动清理上一套包的残留文件，随时支持一键完整还原原版。
- **语音包音量增强**：部分社区或端游语音包在游戏内将车组语音调至 100% 后外放或佩戴耳机仍偏小，可在语音包菜单（以及 PC 适配、自制工坊）中一键使用**智能响度均衡**或 **+3 / +6 / +9 / +12 / +15 / +18 / +21 dB** 增益并防止破音，支持另存为新语音包或覆盖当前包。
- **独立游戏文件浏览器**：按「全部 / 仅 `.bank` / 已替换 / 原版」筛选查看手机 `/files/sound/` 目录实时状态，支持单文件提取分享或直接送入自制工坊。

### 4. PC 端游语音包无损音轨移植

- 自动识别端游 `crew_dialogs_ground` → 手游 `crew_dialogs_ground_new` 等命名差异，自动过滤 `config.blk`、不兼容的 `masterbank` 及无音轨的纯索引 `.bank` 文件。
- **二进制无损音轨移植**：以手机 `/files/sound/`（或原版备份库）中的原版 `.assets.bank` 作为结构模板，完整保留手游 `BNKI` Bank GUID 与 `STBL` 音轨索引表，按音轨名将端游 `FSB5` Vorbis 语音无损移植进手游对应槽位并自动修正嵌套 `SNDH` 偏移。
- 支持 **语言槽位一键强制重映射**（例如将英/德/日系端游语音一键移植到手游中文 `_zh` 槽位）以及逐条手动指定目标文件名。
- **兼容性说明**：由于端游与手游的音频结构、事件命名及打包方式存在差异，**不保证每一个端游语音包都能成功导入并正常使用**，部分语音包可能会出现导入失败、语音缺失或不生效等问题。

### 5. 自制工坊（FMOD `.bank` / FSB5 解析与重打包）

- 直接从手机游戏目录或本地存储加载任意 `.bank` / `.assets.bank` / `.fsb` 作为模板。
- 纯 Kotlin 解析 `RIFF/FEV` 容器、`SNDH` 偏移表、`SND ` 数据块及所有 `FSB5` 子音频槽位（名称、采样率、声道、编码与时长）。
- 内置 `MediaCodec` 通用音频解码器（支持导入 `.mp3` / `.wav` / `.ogg` / `.m4a` / `.flac` / `.aac`）与纯 Kotlin **FADPCM / PCM16 / IMA-ADPCM** 编解码器。
- 支持单条试听（内置 **FSB5 Vorbis → Ogg 实时码本重建** 与原生 `stb_vorbis` 直出解码，原版 Vorbis 语音可直接流畅播放）、导出 WAV、单条替换或**按文件名批量匹配文件夹替换**，重打包可选 **FADPCM（4:1 压缩，手游推荐）** 或 **PCM16（无损高兼容）**，未替换的 Vorbis/FADPCM/PCM 槽位均可自动解码保留原声。
- **草稿自动落盘与预加载防爆音保护**：编辑进度自动持久化到本地私有目录（切后台/重启可恢复，切换多个 FSB 数据块不再丢失已改记录）；编辑 `mobile_base.assets.bank` / `mobile.assets.bank` 时自动启用原位等长替换并锁定 `FADPCM`，保持文件大小与全部偏移不变，避免大厅与空战爆音。

### 6. WT Live 社区音效资源浏览

- 在确认第三方资源免责声明后，可直接在工坊内浏览、搜索、排序与按兵种筛选 WT Live 社区音效资源，查看帖子详情与全屏预览图。
- 支持 **4 线程 Range 分片下载** 至 `Download/WTMVoiceTool`（带实时速度与悬浮下载条），并可一键送入「PC 适配」处理。
- 底层基于 `OkHttp`（HTTP/2 与连接复用），支持冷启动磁盘缓存、后台静默刷新、缩略图/原图分离与独立「无图模式」开关，兼顾加载速度与流量控制。

---

## 快速上手

### 环境要求

- **系统版本**：Android 8.0（API 26）及以上（推荐 Android 12+ 以体验硬件加速实时模糊）
- **文件访问权限**（按需任选其一）：
  - **免 Root · Shizuku（推荐）**：安装并启动 [Shizuku](https://shizuku.rikka.app/) 授权即可
  - **免 Root · 内置无线 ADB（Android 11+）**：无需安装任何第三方工具，应用内通知栏无线配对并一键激活离线保活
  - **Root 设备**：已安装 Magisk / KernelSU / APatch 并授予超级用户权限
- **悬浮窗权限**：用于在游戏中显示边缘「替换语音」胶囊（首次启动热替换时会引导开启）

### 下载安装

1. 前往本仓库的 [Releases](https://github.com/NekoCeQ/WTM-Voice-Tool/releases) 页面下载最新的 **`WTMVoiceTool-v*-release.apk`**。
   - 页面附带的 `SHA256SUMS.txt` 用于校验下载文件是否完整、未被传输损坏，**不等同于验证发布者身份**。
   - 安装完成后，可在应用「关于与更新」内读取**当前已安装应用**的签名证书 SHA-256 指纹，并与 Release 页面公布的官方签名指纹比对（应用内更新检查仅读取 GitHub Release 元数据，不会在下载安装前自动对 APK 验签）。
2. 安装后打开应用，按以下 4 步完成替换：
   1. 在 **设置 → 权限引擎** 中点选并就绪任意一种权限（**Root** / **Shizuku** / **内置无线 ADB** / **SAF**）。
   2. 在 **首页** 点击右下角 **「导入」**，导入手游语音包（若是 PC 端游包，按底部提示一键进入 **工坊 → PC 适配** 完成映射保存）。
   3. 轻点选中语音包，点击顶部主控台的 **「安全启动 War Thunder Mobile」**。
   4. 等待游戏加载并进入 **主大厅界面** 后，点击屏幕边缘的 **「替换语音」** 悬浮胶囊，提示「替换成功」后即可开始游戏。

---

## 常见问题

<details>
<summary><strong>1. 为什么替换后进游戏语音又变回原版了？</strong></summary>

请勿在启动游戏前直接点击「直接替换」。《战争雷霆手游》开屏会检查资源完整性并重新拉取原版文件。请使用首页的 **「安全启动 War Thunder Mobile」**，等待进入**游戏主大厅**后再点击悬浮按钮执行替换。

</details>

<details>
<summary><strong>2. 免 Root 使用 Shizuku 时没有弹出授权怎么办？</strong></summary>

1. 确认 Shizuku 服务当前处于「正在运行」状态；
2. 打开 Shizuku 应用 →「已授权应用」列表，确认已开启 **WTMVoiceTool** 的开关；
3. 返回 WTMVoiceTool「设置」页点击「刷新权限状态」或「请求 Shizuku 授权」。

</details>

<details>
<summary><strong>3. Android 11 以下或部分机型看不到实时液态玻璃模糊？</strong></summary>

实时背景模糊（RenderEffect）依赖 Android 12（API 31）及以上系统的硬件渲染管线；在 Android 8–11 上会自动优雅降级为高对比度磨砂玻璃样式。你也可以在 **设置 → 外观与显示** 中手动关闭「液态玻璃效果」以换取更低功耗。

</details>

<details>
<summary><strong>4. Release 版与 Debug 版有什么区别？</strong></summary>

- `WTMVoiceTool-v*-release.apk`：正式发布包，包名 `com.wtmt.voicechanger`。官方 GitHub Release 强制使用发布者配置的固定签名密钥构建，官方正式版之间可直接覆盖升级不丢数据；若本地或 Fork 构建未配置签名密钥，则会回退为 Debug 签名（无法与官方正式版直接覆盖安装）。
- `WTMVoiceTool-v*-debug.apk`：调试构建包，包名 `com.wtmt.voicechanger.debug`，可与正式版并存测试。

</details>

---

## 项目架构

```text
app/src/main/
├── aidl/com/wtmt/voicechanger/shizuku/
│   └── IFileService.aidl              # Shizuku UserService 跨进程文件与进程检测接口
├── cpp/
│   ├── CMakeLists.txt                 # Android NDK 原生音频加速库构建脚本 (libwtm_audio.so)
│   ├── stb_vorbis.c                   # Public Domain / MIT Ogg Vorbis 音频解码库
│   └── wtm_audio_jni.c                # Vorbis 解码、响度增益限幅与 FADPCM/PCM16 融合加速引擎
└── java/com/wtmt/voicechanger/
    ├── MainActivity.kt                # Edge-to-Edge 主界面、公用滚动收起顶栏与 Haze 液态玻璃悬浮底栏
    ├── WtmVoiceApp.kt                 # Application 单例初始化（Storage / Repository / Config / Logger）
    ├── adb/
    │   ├── AdbDaemonMain.kt           # 独立运行于 UID 2000 的离线保活回环守护进程
    │   ├── AdbDaemonClient.kt         # 64KB 二进制流式回环客户端与 Token 鉴权
    │   ├── WtmAdbConnectionManager.kt # 基于 libadb-android 的无线 TLS 配对与守护进程激活器
    │   └── AdbPairingService.kt       # mDNS 监听与通知栏 RemoteInput 配对码输入服务
    ├── adapter/
    │   └── PcVoicePackAdapter.kt      # PC 端游语音包扫描、文件名对齐与多国语言槽位映射引擎
    ├── data/
    │   ├── AppConfig.kt               # 配置持久化（引擎偏好、路径、热替换、外观与日志开关）
    │   ├── SafeZipExtractor.kt        # 安全 ZIP 解压（UTF-8/GBK 兼容、伪装压缩包与加密识别）
    │   ├── VoicePackModels.kt         # 语音包、原版备份清单与游戏文件状态模型
    │   └── VoicePackRepository.kt     # 语音包库管理、ZIP/目录导入、安全备份还原与端游侦测
    ├── studio/
    │   └── StudioDraftStore.kt        # 自制工坊单草稿持久化存储（母版副本、槽位 WAV 与清单）
    ├── fmod/
    │   ├── FmodModels.kt              # RIFF/FEV 与 FSB5 数据结构定义
    │   ├── FmodBankParser.kt          # .bank / .fsb 二进制解析器
    │   ├── FmodEventGraphResolver.kt  # PC 端游自定义事件图与字符串树映射解析器
    │   ├── FsbAudioCodec.kt           # 纯 Kotlin FADPCM / PCM16 / IMA-ADPCM 编解码与 WAV 封装
    │   ├── FsbVorbisRebuilder.kt      # FSB5 Vorbis 码本查表与标准 Ogg Vorbis 实时重建器
    │   ├── NativeAudioBridge.kt       # 原生 C 音频加速引擎 JNI 桥接与自动回退层
    │   ├── AudioLoudnessProcessor.kt  # 语音响度均衡、多档音量增益与防破音限幅
    │   ├── AudioDecoder.kt            # Android MediaCodec 通用音频解码与重采样
    │   └── FmodBankRepacker.kt        # FSB5 重建、无损音轨移植与 .bank 重打包器
    ├── service/
    │   └── HotSwapService.kt          # 前台守护服务、边缘自动吸边悬浮胶囊与退出自动还原
    ├── shizuku/
    │   └── ShizukuFileService.kt      # 运行在 Shizuku 特权进程中的流式文件与进程监控服务
    ├── storage/
    │   ├── StorageManager.kt          # 显式四引擎权限调度与状态管理器
    │   ├── StorageModels.kt           # 存储引擎接口、状态概览与文件条目模型
    │   ├── PathSafetyGuard.kt         # 目录防误选校验、路径防穿越与导入配额熔断
    │   ├── RootStorageProvider.kt     # libsu Root 引擎实现
    │   ├── ShizukuStorageProvider.kt  # Shizuku UserService + 兼容直连双通道实现
    │   ├── AdbStorageProvider.kt      # 内置无线 ADB 离线保活引擎实现
    │   └── SafStorageProvider.kt      # SAF DocumentFile 引擎实现
    ├── update/
    │   └── UpdateChecker.kt           # GitHub Releases 版本比对与更新检查引擎
    ├── wtlive/
    │   ├── WtLiveClient.kt            # OkHttp 网络客户端、列表/详情请求与 4 线程分片下载
    │   ├── WtLiveFeedDiskCache.kt     # 社区列表冷启动磁盘缓存与过期刷新管理
    │   ├── WtLiveImageLoader.kt       # 缩略图/原图分离加载与 30 MB 图片缓存
    │   └── WtLiveModels.kt            # WT Live 帖子、筛选、排序与下载状态模型
    ├── util/
    │   ├── AppIntegrityVerifier.kt    # 官方构建签名 SHA-256 验真工具
    │   └── AppLogger.kt               # 可选本地诊断日志（自动限容轮转）与闪退堆栈捕获
    └── ui/
        ├── MainViewModel.kt           # 统一状态管理与异步任务编排
        ├── theme/Theme.kt             # 主题色彩、浅/深色模式、圆角与排版规范
        ├── components/
        │   ├── CommonComponents.kt    # 通用卡片、分段切换、自定义 Snackbar 与加载窗
        │   ├── DisclaimerDialog.kt    # 首次启动强制确认免责声明弹窗
        │   └── GuideBottomSheet.kt    # 内置 5 步使用指引与常见问题抽屉
        └── screens/
            ├── PacksScreen.kt         # 首页（启动器主控台、语音包列表与智能导入抽屉）
            ├── PcAdapterScreen.kt     # 工坊 - PC 端游语音包适配页
            ├── VoiceStudioScreen.kt   # 工坊 - FMOD 自制语音工作台
            ├── WtLiveScreen.kt        # 工坊 - WT Live 社区音效资源浏览页
            ├── GameFilesScreen.kt     # 独立游戏音频目录浏览器
            ├── SettingsAndFilesScreen.kt # 设置页（权限引擎、热替换、外观、备份库与诊断日志）
            └── AboutScreen.kt         # 全屏关于与更新页（版本号、签名验真、制作人员与开源致谢）
```

### 核心技术栈

| 分类 | 技术 / 依赖 | 版本 |
| :--- | :--- | :--- |
| 语言与编译 | Kotlin / Android Gradle Plugin / JDK 17 | `2.0.21` / `8.7.3` |
| UI 框架 | Jetpack Compose BOM / Material 3 | `2024.12.01` |
| 液态玻璃模糊 | [Haze](https://github.com/chrisbanes/haze) | `1.2.0` |
| 免 Root 特权 | [Shizuku API & Provider](https://github.com/RikkaApps/Shizuku) / [libadb-android](https://github.com/MuntashirAkon/libadb-android) | `13.1.5` / `3.1.1` |
| Root 引擎 | [libsu](https://github.com/topjohnwu/libsu) | `6.0.0` |
| 网络通信 | [OkHttp](https://square.github.io/okhttp/) | `4.12.0` |
| 异步与序列化 | Kotlinx Coroutines / Kotlinx Serialization JSON | `1.9.0` / `1.7.3` |

---

## 自行构建

### 方式一：本地构建（Android Studio / CLI）

环境要求：**JDK 17**、**Android SDK 35**、**Android NDK 与 CMake**（用于编译原生 C 音频加速库）。

```bash
git clone https://github.com/NekoCeQ/WTM-Voice-Tool.git
cd WTM-Voice-Tool

# 运行单元测试（FMOD 编解码 / 端游映射引擎）
./gradlew testDebugUnitTest

# 构建 Debug 与 Release APK
./gradlew assembleDebug assembleRelease
```

构建产物位于 `app/build/outputs/apk/`。

### 方式二：GitHub Actions 云端自动打包

本仓库内置 [.github/workflows/build-apk.yml](.github/workflows/build-apk.yml)，Fork 本项目后无需本地环境即可云端构建：

1. 推送代码到 `main` 分支，或在 **Actions** 页面手动触发 `Build & Release Android APK`。
2. 工作流采用权限隔离设计：Pull Request 仅运行只读、无密钥的单元测试与 Debug 构建检查；推送至 `main` / `v*` 标签或手动触发时才运行完整构建并上传 Artifacts。
3. 当 `app/build.gradle.kts` 中的 `versionName` 升级为新版本（或推送 `v*` 标签 / 手动勾选发布开关）时，工作流会创建并发布 **GitHub Release**，附带安装包与 `SHA256SUMS.txt`（仅用于校验文件完整性）。**正式发布强制要求配置下方签名 Secret，缺失时将中止发布而不会静默回退 Debug 签名。**
4. **配置正式签名密钥**（本地/非发布测试构建未配置时回退为 Debug 签名；正式 Release 必需）：在仓库 `Settings -> Secrets and variables -> Actions` 中添加以下 4 个 Secret：
   - `KEYSTORE_BASE64`：PKCS12 (`.p12` / `.jks`) 签名文件的 Base64 编码
   - `KEYSTORE_PASSWORD`：Keystore 密码
   - `KEY_ALIAS`：密钥别名
   - `KEY_PASSWORD`：密钥密码

> 为兼容 OpenSSL 3.x 生成的 PKCS12 证书与 JDK 17，工作流会在打包前自动标准化证书封装并执行 `keytool` 自检，不改变原有证书指纹。

---

## 参与贡献与交流

欢迎提交 Issue 反馈机型适配、音频映射规则或 Bug，也欢迎直接发起 Pull Request：

1. Fork 本仓库并创建特性分支（`git checkout -b feat/your-feature`）；
2. 确保现有单元测试通过（`./gradlew testDebugUnitTest`）；
3. 提交清晰规范的 Commit 信息并发起 Pull Request。

- **QQ 交流群**：`1135548214`（闲聊吹水与使用交流，免费开源群，谢绝广告与倒卖）

---

## 致谢

- [Shizuku](https://github.com/RikkaApps/Shizuku) — 提供强大的免 Root 系统级 API 能力
- [libsu](https://github.com/topjohnwu/libsu) — 稳定高效的 Android Root Shell 解决方案
- [Haze](https://github.com/chrisbanes/haze) — 优雅流畅的 Jetpack Compose 实时背景模糊引擎
- [libadb-android](https://github.com/MuntashirAkon/libadb-android) — Android 原生无线 ADB 配对与 TLS 通信库
- [vgmstream](https://github.com/vgmstream/vgmstream)（ISC License）& [python-fsb5](https://github.com/HearthSim/python-fsb5)（MIT License）— 仓库内打包的 `app/src/main/res/raw/fsb_vorbis_codebooks.fvcbz` 为基于上述开源项目整理的 FSB5 Vorbis 编解码器初始化码本查表数据（gzip 压缩的 `FVCB` 索引表），仅包含标准 Vorbis setup 码本参数，不含任何游戏音频素材
- [stb_vorbis](https://github.com/nothings/stb) — Public Domain / MIT 原生 C 高速 Ogg Vorbis 音频解码引擎
- **Antigravity (Google DeepMind)** — 架构设计、界面实现与全流程代码构建协作

---

## 开源协议

本项目基于 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 协议开源。任何对本项目的修改、二次打包或再分发行为均须遵守 GPL-3.0 协议，保留原作者版权声明并以相同协议开源完整源码。

---

## 免责声明与开发说明

1. **AI 构建声明**：本项目的代码架构、界面设计与核心模块主要由 AI 辅助生成并迭代，经由自动化单元测试与 Android 真机实测验证；全部源代码均已公开可供自由审查，欢迎开发者审阅、反馈或提交 Pull Request 共同完善。
2. **技术中立、音频版权与端游原作者免打扰说明**：本工具仅作为纯本地运行的文件管理与格式适配工具，**不内置、不托管、不提供任何游戏原版音频或第三方语音包资源**。所有第三方 PC/手游语音包及角色音频素材的版权均归各自原版权方（含相关游戏厂商及 IP 权利人）与语音包制作者所有；使用本工具适配、转换或重打包他人作品**仅限个人学习与本地自用**，如需二次发布、分享或用于其他用途，请务必事先获得相关授权并保留原始署名，严禁未经授权搬运或用于任何商业倒卖。因用户擅自分发第三方资源引发的版权纠纷由使用者自行承担。**PC 端游语音包适配属于本工具提供的跨端移植功能，与端游语音包原作者无任何关联；由于端游与手游音频结构存在差异，不保证每一个端游语音包都能成功导入并正常使用，可能会出现导入失败、部分语音缺失、不生效或手游版本更新导致失效等问题，遇到问题请统一在本仓库 Issues 反馈，切勿因此去打扰端游语音包原作者。**
3. **非作弊声明与官方协议风险**：本项目仅读写本地音频资源文件并用于 FMOD 格式研究，**不读取也不修改任何游戏可执行代码、配置文件、内存数据或网络通信**。文中提及的 *War Thunder*、*War Thunder Mobile*（Gaijin Entertainment）与 *FMOD*（Firelight Technologies）等商标均归各自权利人所有，本项目与上述官方无任何关联。鉴于移动端尚未开放官方 Sound Mod 接口，替换客户端本地音频文件可能触及 [Gaijin 最终用户许可协议（EULA）](https://legal.gaijin.net/eula)（特别是第 **3.2.2** 条关于禁止未经授权修改游戏文件、第 **3.2.3** 条关于禁止未经授权的第三方修改及绕过技术保护措施的规定），且官方可能随时调整完整性校验或风控策略，存在账号限制乃至永久封禁的风险。**在意账号安全的玩家请勿使用**；使用前请自行查阅官方条款，审慎评估并自行承担使用后果。
4. **高权限操作提示**：本工具在 Root / Shizuku / 内置无线 ADB 模式下拥有较高文件读写权限。在「设置」中修改自定义目标目录前，请务必确认路径准确指向游戏音频目录，并妥善备份重要数据；开发者不对因错误配置路径或不当操作导致的数据丢失承担责任。
5. **隐私与网络权限说明**：本应用申请的网络相关权限**仅用于三项本地/公开用途**：① 向 GitHub Releases 公开接口查询最新版本（可在「设置 → 关于与更新」随时关闭）；② 通过本机回环地址与无线调试 mDNS / 离线保活守护进程通信；③ 在用户主动同意第三方资源免责声明后，向 WT Live 公开社区接口请求帖子列表、预览图及公开资源下载链接。本应用不接入任何第三方统计或广告 SDK，**不会自动收集或上传**设备信息、账号信息或本地音频文件；仅在用户主动开启或手动导出本地诊断日志时，导出的文本中会包含设备型号、Android 版本、ABI、当前权限引擎、目标目录路径及异常堆栈，向外分享日志前请自行检查内容。
