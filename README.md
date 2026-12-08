# 战雷手游语音盒 (WTM Voice Tool)

专为《战争雷霆手游》(War Thunder Mobile, `com.gaijingames.wtm`) 打造的 Android 原生语音包管理、PC 端游语音包适配转换与 FMOD 自定义语音制作工具。

默认目标音频目录：
```text
/storage/emulated/0/Android/data/com.gaijingames.wtm/files/sound/
```

---

## 核心功能

### 1. 多引擎权限支持（Root + Shizuku + SAF）
- **Root 模式（`libsu`）**：支持 Magisk / KernelSU / APatch，启用 `FLAG_MOUNT_MASTER` 全局挂载命名空间，写入时自动原子替换并修复权限与 SELinux 上下文。
- **Shizuku 免 Root 模式**：通过自定义 `UserService`（AIDL + `ParcelFileDescriptor` 流式拷贝），无需 Root 即可在 Android 11–15+ 高速读写 `Android/data/com.gaijingames.wtm/files/sound/`，大体积 `.bank` 文件无 Binder 1MB 限制。
- **SAF / 直连兜底**：支持系统目录授权（`DocumentFile`）与低版本直连。
- 默认采用 **自动选择优先级（Root > Shizuku > SAF > 直连）**，也可在「目录与设置」中手动指定引擎或自定义包名/路径。

### 2. 语音包管理与安全替换
- 支持导入 `.zip` 压缩包、单个/多个 `.bank` 文件、或整个文件夹（自动清理 `sound/mod/` 包装层级并防 Zip Slip）。
- **首次覆盖自动备份原版**：写入前自动校验哈希并备份原版 `.bank`，支持检测游戏版本更新后的原版文件变化。
- **防混包热切换 & 一键还原原版**：切换不同语音包时自动清理上一套包的残留文件；随时可一键还原全部原版音频。
- 内置 **游戏音频目录浏览器**：实时查看手机 `/files/sound/` 下所有文件状态（原版 / 已替换 / 新增），支持提取分享或直接送入自制工坊。

### 3. PC 端游语音包智能适配转换
- 导入端游 `.zip` 或文件夹，自动剔除 `config.blk`、说明文档等非音频文件，自动校验 FMOD Bank 头部并默认取消勾选不兼容的端游 `masterbank`。
- **对齐手机真实目录**：读取你手机上 `/files/sound/` 的真实文件列表，自动规范化前导下划线（如 `_crew_dialogs_...` ↔ `crew_dialogs_...`）与国家后缀别名（如 `_en_us` → `_en`、`_ur`/`_su` → `_ru`）。
- 支持 **语言槽位强制重映射**（如把德系/日系/英系端游语音一键映射到手游中文 `_zh` 槽位）与逐条手动指定目标名。

### 4. 自制工坊（FMOD `.bank` / FSB5 解析与重打包）
- 直接从手机游戏目录或本地加载任意 `.bank` / `.assets.bank` / `.fsb` 作为模板。
- 解析 `RIFF/FEV` 结构、`SNDH` 偏移表、`SND ` 数据块及所有 `FSB5` 音频槽位名称、采样率、声道与时长。
- 内置纯 Kotlin **FADPCM / PCM / IMA-ADPCM** 编解码器与 `MediaCodec` 全格式解码器（支持导入 `.mp3` / `.wav` / `.ogg` / `.m4a` / `.flac` / `.aac`），支持单条试听、导出 WAV、单条替换或**按文件名批量匹配文件夹替换**。
- 支持重打包输出 **FADPCM（4:1 压缩，手游推荐）** 或 **PCM16（无损高兼容）**，自动更新 `FSB5`、`SND `、`SNDH` 与 `RIFF` 大小并保留原版兼容性哈希。

---

## GitHub Actions 云端打包 APK

本项目已配置 `.github/workflows/build-apk.yml`，无需本地安装 Android Studio 或 JDK：

1. 在 GitHub 创建一个新仓库，并将本项目代码推送到 `main` 分支：
   ```bash
   git init
   git add .
   git commit -m "Initial commit: WTM Voice Tool"
   git branch -M main
   git remote add origin https://github.com/<你的用户名>/<仓库名>.git
   git push -u origin main
   ```
2. 打开仓库的 **Actions** 页面，等待 `Build Android APK` 工作流自动运行完成（自动执行单元测试 + 编译 Debug 与 Release APK）。
3. 在运行结果页面的 **Artifacts** 区域下载 `WTMVoiceTool-APKs-<run_number>`，解压即可安装 `WTMVoiceTool-release-*.apk`。
4. 如需自动发布到 GitHub Releases，只需推送一个版本标签：
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
5. （可选）如需使用自定义正式签名密钥打包 Release APK，在仓库 `Settings -> Secrets and variables -> Actions` 中配置以下 4 个 Secret（不配置时将自动回退 Debug 签名，同样可直接安装）：
   - `KEYSTORE_BASE64`（`.jks` / `.keystore` 文件的 Base64 编码）
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`

---

## 免责声明

本工具仅用于本地音频文件管理、格式研究与个人学习交流，不修改游戏可执行代码或内存数据。修改客户端资源可能受游戏官方校验或协议限制，请自行评估风险并做好备份。
