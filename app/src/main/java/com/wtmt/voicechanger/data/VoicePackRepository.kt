package com.wtmt.voicechanger.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.wtmt.voicechanger.BuildConfig
import com.wtmt.voicechanger.fmod.DecodedAudio
import com.wtmt.voicechanger.fmod.FmodBankParser
import com.wtmt.voicechanger.fmod.FmodBankRepacker
import com.wtmt.voicechanger.fmod.Fsb5Mode
import com.wtmt.voicechanger.fmod.Fsb5SampleInfo
import com.wtmt.voicechanger.fmod.SampleDecoderSession
import com.wtmt.voicechanger.fmod.VolumeBoostPreset
import com.wtmt.voicechanger.storage.GameFileEntry
import com.wtmt.voicechanger.storage.PathSafetyGuard
import com.wtmt.voicechanger.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class VoicePackRepository(
    private val context: Context,
    private val configStore: ConfigStore,
    private val storageManager: StorageManager
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val packsRoot = File(context.filesDir, "packs").apply { mkdirs() }
    private val backupRoot = File(context.filesDir, "backups/original").apply { mkdirs() }
    private val backupManifestFile = File(context.filesDir, "backups/manifest.json")
    private val exportsRoot = File(context.filesDir, "exports").apply { mkdirs() }

    private val _packs = MutableStateFlow<List<VoicePack>>(emptyList())
    val packs: StateFlow<List<VoicePack>> = _packs.asStateFlow()

    private val _backupManifest = MutableStateFlow(BackupManifest())
    val backupManifest: StateFlow<BackupManifest> = _backupManifest.asStateFlow()

    // Serializes all apply / restore / clear operations against concurrent HotSwap exit watcher calls
    private val gameDirMutex = Mutex()

    suspend fun reloadAll() = withContext(Dispatchers.IO) {
        cleanupStaleTempFiles()
        _packs.value = readPacksFromDisk()
        _backupManifest.value = readBackupManifest()
    }

    private fun cleanupStaleTempFiles() {
        runCatching {
            val cutoffMs = System.currentTimeMillis() - 60L * 60L * 1000L // 1 hour
            val prefixes = listOf(
                "zip_import_", "bank_import_", "folder_import_", "vol_boost_",
                "pc_adapt_", "studio_workspace", ".tmp_zip_", "preview_", "decode_", "repacked_"
            )
            context.cacheDir.listFiles()?.forEach { f ->
                val matchesPrefix = prefixes.any { f.name.startsWith(it) }
                if (matchesPrefix && f.lastModified() < cutoffMs) {
                    if (f.isDirectory) f.deleteRecursively() else f.delete()
                }
            }
            val wtLiveCutoffMs = System.currentTimeMillis() - 24L * 60L * 60L * 1000L // 24 hours
            val wtLiveDir = File(context.cacheDir, "wtlive_downloads")
            if (wtLiveDir.exists() && wtLiveDir.isDirectory) {
                wtLiveDir.listFiles()?.forEach { f ->
                    if (f.isFile && (f.name.endsWith(".part") || f.lastModified() < wtLiveCutoffMs)) {
                        f.delete()
                    }
                }
            }
        }
    }

    fun hasPendingInstalledFiles(): Boolean {
        val m = _backupManifest.value
        return m.installedFileHashes.isNotEmpty() || m.addedFiles.isNotEmpty()
    }

    private fun readPacksFromDisk(): List<VoicePack> {
        val dirs = packsRoot.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val mf = File(dir, "manifest.json")
            if (!mf.exists()) return@mapNotNull null
            runCatching { json.decodeFromString<VoicePack>(mf.readText()) }.getOrNull()
        }.sortedByDescending { it.createdAt }
    }

    private fun readBackupManifest(): BackupManifest {
        val backupCopy = File(backupManifestFile.parentFile, "${backupManifestFile.name}.bak")
        if (backupManifestFile.exists()) {
            runCatching {
                return json.decodeFromString<BackupManifest>(backupManifestFile.readText())
            }
        }
        if (backupCopy.exists()) {
            runCatching {
                return json.decodeFromString<BackupManifest>(backupCopy.readText())
            }
        }
        return BackupManifest()
    }

    private fun saveBackupManifest(manifest: BackupManifest) {
        backupManifestFile.parentFile?.mkdirs()
        val encoded = json.encodeToString(manifest)
        val tmpFile = File(backupManifestFile.parentFile, ".${backupManifestFile.name}.tmp_${System.nanoTime()}")
        val bakFile = File(backupManifestFile.parentFile, "${backupManifestFile.name}.bak")
        try {
            FileOutputStream(tmpFile).use { fos ->
                fos.write(encoded.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (backupManifestFile.exists()) {
                runCatching { backupManifestFile.copyTo(bakFile, overwrite = true) }
            }
            if (!tmpFile.renameTo(backupManifestFile)) {
                tmpFile.copyTo(backupManifestFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
        _backupManifest.value = manifest
    }

    fun getPackFile(packId: String, relativePath: String): File {
        return File(File(packsRoot, "$packId/files"), relativePath)
    }

    /**
     * Returns the untouched original mobile game file from the local backup vault if backed up.
     */
    fun getOriginalBackupFile(relativePath: String): File? {
        val cleanRel = relativePath.replace('\\', '/').trimStart('/')
        if (cleanRel.isBlank()) return null
        val f = File(backupRoot, cleanRel)
        return if (f.exists() && f.isFile && f.length() > 0L) f else null
    }

    suspend fun importFromZipUri(
        uri: Uri,
        customName: String? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri) ?: "导入语音包.zip"
            val packName = customName?.trim().takeUnless { it.isNullOrEmpty() }
                ?: displayName.substringBeforeLast('.').ifBlank { "未命名语音包" }

            val stagingDir = File(context.cacheDir, "zip_import_${System.nanoTime()}").apply { mkdirs() }
            try {
                onProgress(0.1f, "正在解压语音包...")
                val ins = context.contentResolver.openInputStream(uri)
                    ?: error("无法打开所选 ZIP 文件")

                val extractRes = ins.use { rawIn ->
                    SafeArchiveExtractor.extractFromStream(
                        inputStream = rawIn,
                        stagingDir = stagingDir,
                        entryFilter = { normName -> PathSafetyGuard.isVoicePackAudioFile(normName) },
                        sourceName = displayName
                    )
                }
                val extracted = extractRes.extracted
                if (extracted.isEmpty()) {
                    if (extractRes.skippedCount > 0) {
                        error("压缩包内未找到任何 .bank / .fsb 语音文件（已自动跳过 ${extractRes.skippedCount} 个非语音文件）")
                    } else {
                        error("ZIP 压缩包内没有可用文件")
                    }
                }

                val normalizedMap = normalizeRelativePaths(extracted)
                val installedNames = fetchInstalledGameBankNamesLower()
                val filterRes = filterImportedBankEntries(normalizedMap, installedNames)
                require(filterRes.kept.isNotEmpty()) {
                    "压缩包内没有可用的有效音频文件（已跳过 ${filterRes.skippedSystemOrEmptyCount} 个系统/空占位文件）"
                }

                onProgress(0.55f, "正在校验与写入语音包库...")
                val filterNote = buildString {
                    append("从 $displayName 导入 (${filterRes.kept.size} 个文件)")
                    if (filterRes.skippedNotInGameCount > 0) {
                        append(" · 已筛除 ${filterRes.skippedNotInGameCount} 个手游目录不存在的文件")
                    }
                    if (filterRes.skippedSystemOrEmptyCount > 0) {
                        append(" · 已跳过 ${filterRes.skippedSystemOrEmptyCount} 个空/系统文件")
                    }
                }
                createPackFromStagedFiles(
                    name = packName,
                    author = "本地导入",
                    description = filterNote,
                    sourceType = PackSourceType.MOBILE_IMPORT,
                    stagedMap = filterRes.kept,
                    onProgress = { p, msg -> onProgress(0.55f + p * 0.45f, msg) }
                ).getOrThrow()
            } finally {
                stagingDir.deleteRecursively()
            }
        }
    }

    suspend fun importFromBankUris(
        uris: List<Uri>,
        packName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            require(uris.isNotEmpty()) { "未选择任何文件" }
            val stagingDir = File(context.cacheDir, "bank_import_${System.nanoTime()}").apply { mkdirs() }
            try {
                val stagedMap = linkedMapOf<String, File>()
                val canonicalRoot = stagingDir.canonicalPath + File.separator
                var skippedNonAudio = 0
                var totalBytes = 0L
                val buffer = ByteArray(64 * 1024)
                uris.forEachIndexed { idx, uri ->
                    onProgress(0.5f * idx / uris.size, "正在读取文件 ${idx + 1}/${uris.size}...")
                    val rawName = queryDisplayName(uri) ?: "voice_${idx + 1}.bank"
                    val baseName = rawName.substringAfterLast('/').substringAfterLast('\\')
                    if (!PathSafetyGuard.isVoicePackAudioFile(baseName)) {
                        skippedNonAudio++
                        return@forEachIndexed
                    }
                    val safeName = PathSafetyGuard.sanitizeRelativePath(baseName)
                        ?: error("非法文件名: $rawName")
                    PathSafetyGuard.checkImportFileQuota(
                        currentFileCount = stagedMap.size,
                        currentTotalBytes = totalBytes,
                        nextFileBytes = 0L,
                        fileName = safeName
                    ).getOrThrow()

                    val outFile = File(stagingDir, safeName)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                        error("非法文件路径: $safeName")
                    }
                    outFile.parentFile?.mkdirs()
                    val ins = context.contentResolver.openInputStream(uri)
                        ?: error("无法读取文件: $safeName")
                    var fileBytes = 0L
                    ins.use { input ->
                        FileOutputStream(outFile).use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                fileBytes += read
                                if (fileBytes > PathSafetyGuard.MAX_SINGLE_FILE_BYTES) {
                                    error(
                                        "安全熔断：文件 $safeName 超过单文件大小上限 (${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_SINGLE_FILE_BYTES)})"
                                    )
                                }
                                if (totalBytes + fileBytes > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                                    error(
                                        "安全熔断：导入总大小超过上限 (${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES)})"
                                    )
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    totalBytes += fileBytes
                    stagedMap[safeName] = outFile
                }

                require(stagedMap.isNotEmpty()) {
                    "仅支持 .bank / .fsb 音频文件，压缩包请改用「导入 ZIP 压缩包」或解压后「导入文件夹」"
                }

                val installedNames = fetchInstalledGameBankNamesLower()
                val filterRes = filterImportedBankEntries(stagedMap, installedNames)
                require(filterRes.kept.isNotEmpty()) {
                    "所选文件中没有可用的有效音频 Bank（已跳过 ${filterRes.skippedSystemOrEmptyCount} 个系统/空占位文件）"
                }

                val desc = buildString {
                    append("直接导入 ${filterRes.kept.size} 个音频 Bank 文件")
                    if (skippedNonAudio > 0) append(" · 已忽略 $skippedNonAudio 个非音频文件")
                    if (filterRes.skippedNotInGameCount > 0) {
                        append(" · 已筛除 ${filterRes.skippedNotInGameCount} 个手游目录不存在的文件")
                    }
                    if (filterRes.skippedSystemOrEmptyCount > 0) {
                        append(" · 已跳过 ${filterRes.skippedSystemOrEmptyCount} 个空/系统文件")
                    }
                }
                createPackFromStagedFiles(
                    name = packName.trim().ifEmpty { "自定义 Bank 语音包" },
                    author = "本地导入",
                    description = desc,
                    sourceType = PackSourceType.MOBILE_IMPORT,
                    stagedMap = filterRes.kept,
                    onProgress = { p, msg -> onProgress(0.5f + p * 0.5f, msg) }
                ).getOrThrow()
            } finally {
                stagingDir.deleteRecursively()
            }
        }
    }

    suspend fun importFromFolderUri(
        treeUri: Uri,
        customName: String? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("无法访问所选文件夹")
            val packName = customName?.trim().takeUnless { it.isNullOrEmpty() }
                ?: rootDoc.name ?: "文件夹语音包"

            val stagingDir = File(context.cacheDir, "folder_import_${System.nanoTime()}").apply { mkdirs() }
            try {
                val collected = mutableListOf<Pair<String, File>>()
                var visitedEntries = 0
                var skippedNonAudio = 0
                var skippedTooDeep = 0
                var totalBytes = 0L
                val canonicalRoot = stagingDir.canonicalPath + File.separator

                fun walk(doc: DocumentFile, prefix: String, depth: Int) {
                    if (depth > PathSafetyGuard.MAX_SCAN_DEPTH) {
                        skippedTooDeep++
                        return
                    }
                    for (child in doc.listFiles()) {
                        visitedEntries++
                        if (visitedEntries > PathSafetyGuard.MAX_VISITED_ENTRIES) {
                            error(
                                "安全熔断：所选文件夹包含超过 ${PathSafetyGuard.MAX_VISITED_ENTRIES} 个项目，疑似误选了系统或下载总目录，请直接进入语音包所在子文件夹"
                            )
                        }
                        val name = child.name ?: continue
                        val rawRel = if (prefix.isEmpty()) name else "$prefix/$name"
                        if (child.isDirectory) {
                            walk(child, rawRel, depth + 1)
                        } else if (child.isFile) {
                            // Filter BEFORE copying so selecting Download/DCIM never copies unrelated media
                            if (!PathSafetyGuard.isVoicePackAudioFile(name)) {
                                skippedNonAudio++
                                continue
                            }
                            val safeRel = PathSafetyGuard.sanitizeRelativePath(rawRel) ?: continue
                            val fileLen = child.length().coerceAtLeast(0L)
                            PathSafetyGuard.checkImportFileQuota(
                                currentFileCount = collected.size,
                                currentTotalBytes = totalBytes,
                                nextFileBytes = fileLen,
                                fileName = name
                            ).getOrThrow()

                            val outFile = File(stagingDir, safeRel)
                            if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                                error("非法文件路径: $safeRel")
                            }
                            outFile.parentFile?.mkdirs()
                            var fileBytes = 0L
                            val copyBuf = ByteArray(64 * 1024)
                            context.contentResolver.openInputStream(child.uri)?.use { input ->
                                FileOutputStream(outFile).use { output ->
                                    while (true) {
                                        val r = input.read(copyBuf)
                                        if (r <= 0) break
                                        fileBytes += r
                                        if (fileBytes > PathSafetyGuard.MAX_SINGLE_FILE_BYTES) {
                                            error(
                                                "安全熔断：文件 $name 超过单文件大小上限 (${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_SINGLE_FILE_BYTES)})"
                                            )
                                        }
                                        if (totalBytes + fileBytes > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                                            error(
                                                "安全熔断：导入总大小超过上限 (${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES)})"
                                            )
                                        }
                                        output.write(copyBuf, 0, r)
                                    }
                                }
                            }
                            if (outFile.exists()) {
                                totalBytes += fileBytes
                                if (totalBytes > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                                    error("安全熔断：导入总大小超过 ${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES)} 上限，已终止操作")
                                }
                                collected.add(safeRel to outFile)
                            }
                        }
                    }
                }
                onProgress(0.15f, "正在安全扫描语音包文件夹...")
                walk(rootDoc, "", 0)
                if (collected.isEmpty()) {
                    if (skippedTooDeep > 0) {
                        error("所选文件夹内目录层数超过 ${PathSafetyGuard.MAX_SCAN_DEPTH} 层深度限制，未找到可用的 .bank / .fsb 语音文件，请直接进入语音包所在子文件夹")
                    } else if (skippedNonAudio > 0) {
                        error("所选文件夹内未找到任何 .bank / .fsb 语音文件（已自动忽略 $skippedNonAudio 个非语音文件，避免误拷贝无关文件）")
                    } else {
                        error("文件夹内没有找到语音包文件")
                    }
                }

                val normalized = normalizeRelativePaths(collected)
                val installedNames = fetchInstalledGameBankNamesLower()
                val filterRes = filterImportedBankEntries(normalized, installedNames)
                require(filterRes.kept.isNotEmpty()) {
                    "文件夹内没有可用的有效音频文件（已跳过 ${filterRes.skippedSystemOrEmptyCount} 个系统/空占位文件）"
                }

                val filterNote = buildString {
                    append("从文件夹导入 ${filterRes.kept.size} 个文件")
                    if (filterRes.skippedNotInGameCount > 0) {
                        append(" · 已筛除 ${filterRes.skippedNotInGameCount} 个手游目录不存在的文件")
                    }
                    if (filterRes.skippedSystemOrEmptyCount > 0) {
                        append(" · 已跳过 ${filterRes.skippedSystemOrEmptyCount} 个空/系统文件")
                    }
                    if (skippedTooDeep > 0) {
                        append(" · 已跳过 $skippedTooDeep 个超过 ${PathSafetyGuard.MAX_SCAN_DEPTH} 层深度的子目录")
                    }
                }
                createPackFromStagedFiles(
                    name = packName,
                    author = "本地文件夹",
                    description = filterNote,
                    sourceType = PackSourceType.MOBILE_IMPORT,
                    stagedMap = filterRes.kept,
                    onProgress = { p, msg -> onProgress(0.5f + p * 0.5f, msg) }
                ).getOrThrow()
            } finally {
                stagingDir.deleteRecursively()
            }
        }
    }

    suspend fun createPackFromStagedFiles(
        name: String,
        author: String,
        description: String,
        sourceType: PackSourceType,
        stagedMap: Map<String, File>,
        version: String = "1.0",
        adapterEngineVersion: Int = 0,
        builtByAppVersion: String = BuildConfig.VERSION_NAME,
        dismissedReAdaptVersion: Int = 0,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            require(stagedMap.isNotEmpty()) { "语音包没有任何文件" }
            val packId = UUID.randomUUID().toString().take(12)
            val packDir = File(packsRoot, packId)
            val filesDir = File(packDir, "files").apply { mkdirs() }

            val packFiles = mutableListOf<VoicePackFile>()
            var totalSize = 0L
            val entries = stagedMap.entries.toList()

            entries.forEachIndexed { idx, (rawRel, srcFile) ->
                val rel = PathSafetyGuard.sanitizeRelativePath(rawRel)
                    ?: error("安全拦截：语音包包含非法相对路径 $rawRel")
                onProgress(idx.toFloat() / entries.size, "处理 ${rel.substringAfterLast('/')}...")
                val dest = File(filesDir, rel)
                dest.parentFile?.mkdirs()
                srcFile.copyTo(dest, overwrite = true)

                val sha = computeFileSha256(dest)
                val parsed = FmodBankParser.parse(dest).getOrNull()
                val summary = parsed?.summaryLine() ?: "普通文件"
                val valid = parsed?.isValidFmodFile == true

                packFiles.add(
                    VoicePackFile(
                        relativePath = rel,
                        size = dest.length(),
                        sha256 = sha,
                        fmodSummary = summary,
                        isFmodValid = valid
                    )
                )
                totalSize += dest.length()
            }

            val pack = VoicePack(
                id = packId,
                name = name.trim().ifEmpty { "未命名语音包" },
                author = author.trim().ifEmpty { "未知作者" },
                version = version.trim().ifEmpty { "1.0" },
                description = description.trim(),
                sourceType = sourceType,
                createdAt = System.currentTimeMillis(),
                totalSize = totalSize,
                files = packFiles.sortedBy { it.relativePath.lowercase() },
                adapterEngineVersion = adapterEngineVersion,
                builtByAppVersion = builtByAppVersion,
                dismissedReAdaptVersion = dismissedReAdaptVersion
            )

            writeTextAtomically(File(packDir, "manifest.json"), json.encodeToString(pack))
            _packs.value = readPacksFromDisk()
            onProgress(1f, "导入完成")
            pack
        }
    }

    suspend fun boostVoicePackVolume(
        packId: String,
        preset: VolumeBoostPreset,
        overwriteExisting: Boolean,
        newPackName: String? = null,
        selectedRelativePaths: Set<String>? = null,
        suppressNoise: Boolean = true,
        externalSampleDecoder: ((Fsb5SampleInfo, ByteArray) -> DecodedAudio?)? = null,
        externalSampleDecoderFactory: (() -> SampleDecoderSession)? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            require(preset.isActive) { "请选择一个音量增强档位" }
            val pack = _packs.value.firstOrNull { it.id == packId }
                ?: error("找不到目标语音包")
            require(pack.files.isNotEmpty()) { "该语音包没有任何音频文件" }

            val normalizedSelection = selectedRelativePaths
                ?.map { it.replace('\\', '/').trimStart('/').lowercase() }
                ?.toSet()
            fun isFileSelected(relPath: String): Boolean {
                if (normalizedSelection == null) return true
                val norm = relPath.replace('\\', '/').trimStart('/').lowercase()
                return norm in normalizedSelection
            }
            val selectedCount = pack.files.count { isFileSelected(it.relativePath) }
            require(selectedCount > 0) { "请至少勾选一个需要增强的 .bank 文件" }

            val stagingDir = File(context.cacheDir, "vol_boost_${System.nanoTime()}").apply { mkdirs() }
            try {
                val stagedMap = linkedMapOf<String, File>()
                var totalBoostedTracks = 0
                var boostedBanks = 0
                var processedSelectedIdx = 0

                pack.files.forEach { pf ->
                    if (isCancelled()) throw CancellationException("用户已终止音量增强")
                    val safeRel = PathSafetyGuard.sanitizeRelativePath(pf.relativePath)
                        ?: error("安全拦截：语音包条目路径非法 (${pf.relativePath})")
                    val srcFile = getPackFile(pack.id, safeRel)
                    require(srcFile.exists()) { "本地语音包文件缺失: $safeRel" }

                    val outFile = File(stagingDir, safeRel)
                    outFile.parentFile?.mkdirs()

                    if (!isFileSelected(safeRel)) {
                        srcFile.copyTo(outFile, overwrite = true)
                        stagedMap[safeRel] = outFile
                        return@forEach
                    }

                    val curIdx = processedSelectedIdx++
                    val baseP = curIdx.toFloat() / maxOf(1, selectedCount)
                    val span = 0.85f / maxOf(1, selectedCount)

                    val parsed = FmodBankParser.parse(srcFile).getOrNull()
                    if (parsed != null && parsed.totalSubsounds > 0) {
                        val isPreloadedBank = PreloadedBankGuard.isPreloadedBankPath(safeRel)
                        val tracks = FmodBankRepacker.repackAllAudioBlocks(
                            sourceBankFile = srcFile,
                            outputMode = Fsb5Mode.FADPCM,
                            outputFile = outFile,
                            volumeBoost = preset,
                            suppressNoise = suppressNoise,
                            externalSampleDecoder = externalSampleDecoder,
                            externalSampleDecoderFactory = externalSampleDecoderFactory,
                            preserveFixedOffsets = isPreloadedBank,
                            isCancelled = isCancelled,
                            onProgress = { subP, subMsg ->
                                onProgress(
                                    baseP * 0.85f + span * subP,
                                    "[${curIdx + 1}/$selectedCount] ${srcFile.name}: $subMsg"
                                )
                            }
                        ).getOrThrow()
                        totalBoostedTracks += tracks
                        boostedBanks++
                    } else {
                        srcFile.copyTo(outFile, overwrite = true)
                    }
                    stagedMap[safeRel] = outFile
                }

                if (isCancelled()) throw CancellationException("用户已终止音量增强")
                require(totalBoostedTracks > 0) {
                    "所选文件中没有可增强的 FMOD 音频轨道"
                }

                val fileScopeText = if (boostedBanks < pack.files.size) "$boostedBanks/${pack.files.size} 文件 · " else ""
                val boostTag = "音量增强: ${preset.shortLabel} (${fileScopeText}$totalBoostedTracks 条语音 · FADPCM)"
                val baseDesc = pack.description
                    .replace(Regex("\\s*·?\\s*音量增强:[^·]+"), "")
                    .trim()
                val updatedDesc = if (baseDesc.isBlank()) boostTag else "$baseDesc · $boostTag"

                if (overwriteExisting) {
                    onProgress(0.90f, "正在覆盖更新语音包库...")
                    val packDir = File(packsRoot, pack.id)
                    val newFilesDir = File(packDir, "files_boost_${System.nanoTime()}").apply { mkdirs() }
                    val updatedPackFiles = mutableListOf<VoicePackFile>()
                    var totalSize = 0L

                    for ((rel, stagedFile) in stagedMap) {
                        val dest = File(newFilesDir, rel)
                        dest.parentFile?.mkdirs()
                        if (!stagedFile.renameTo(dest)) {
                            stagedFile.copyTo(dest, overwrite = true)
                        }
                        val sha = computeFileSha256(dest)
                        val parsed = FmodBankParser.parse(dest).getOrNull()
                        updatedPackFiles.add(
                            VoicePackFile(
                                relativePath = rel,
                                size = dest.length(),
                                sha256 = sha,
                                fmodSummary = parsed?.summaryLine() ?: "普通文件",
                                isFmodValid = parsed?.isValidFmodFile == true
                            )
                        )
                        totalSize += dest.length()
                    }

                    val oldFilesDir = File(packDir, "files")
                    val backupOldDir = File(packDir, "files_old_${System.nanoTime()}")
                    val movedOld = oldFilesDir.exists() && oldFilesDir.renameTo(backupOldDir)
                    if (oldFilesDir.exists() && !movedOld) {
                        error("无法备份旧语音包文件目录，已中止覆盖")
                    }
                    try {
                        if (!newFilesDir.renameTo(oldFilesDir)) {
                            newFilesDir.copyRecursively(oldFilesDir, overwrite = true)
                            newFilesDir.deleteRecursively()
                        }
                    } catch (t: Throwable) {
                        runCatching { oldFilesDir.deleteRecursively() }
                        if (movedOld && backupOldDir.exists()) {
                            runCatching { backupOldDir.renameTo(oldFilesDir) }
                        }
                        throw t
                    }
                    if (backupOldDir.exists()) backupOldDir.deleteRecursively()

                    val updatedPack = pack.copy(
                        description = updatedDesc,
                        totalSize = totalSize,
                        files = updatedPackFiles.sortedBy { it.relativePath.lowercase() }
                    )
                    writeTextAtomically(File(packDir, "manifest.json"), json.encodeToString(updatedPack))
                    _packs.value = readPacksFromDisk()
                    onProgress(1f, "音量增强完成（已覆盖原语音包）")
                    updatedPack
                } else {
                    val targetName = newPackName?.trim().takeUnless { it.isNullOrEmpty() }
                        ?: "${pack.name} (${preset.shortLabel})"
                    createPackFromStagedFiles(
                        name = targetName,
                        author = pack.author,
                        description = updatedDesc,
                        sourceType = pack.sourceType,
                        stagedMap = stagedMap,
                        version = pack.version,
                        adapterEngineVersion = pack.adapterEngineVersion,
                        builtByAppVersion = pack.builtByAppVersion.ifBlank { BuildConfig.VERSION_NAME },
                        dismissedReAdaptVersion = pack.dismissedReAdaptVersion,
                        onProgress = { p, msg -> onProgress(0.85f + p * 0.15f, msg) }
                    ).getOrThrow()
                }
            } finally {
                stagingDir.deleteRecursively()
            }
        }
    }

    suspend fun updatePackMetadata(
        packId: String,
        name: String,
        author: String,
        version: String,
        description: String
    ): Result<VoicePack> = withContext(Dispatchers.IO) {
        runCatching {
            val pack = _packs.value.firstOrNull { it.id == packId }
                ?: error("找不到语音包: $packId")
            val updated = pack.copy(
                name = name.trim().ifEmpty { pack.name },
                author = author.trim().ifEmpty { "未知作者" },
                version = version.trim().ifEmpty { "1.0" },
                description = description.trim()
            )
            writeTextAtomically(File(File(packsRoot, packId), "manifest.json"), json.encodeToString(updated))
            _packs.value = readPacksFromDisk()
            updated
        }
    }

    suspend fun dismissPackReAdaptNotice(packId: String, engineVersion: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val pack = _packs.value.firstOrNull { it.id == packId }
                ?: error("找不到语音包: $packId")
            val updated = pack.copy(
                dismissedReAdaptVersion = maxOf(pack.dismissedReAdaptVersion, engineVersion)
            )
            writeTextAtomically(File(File(packsRoot, packId), "manifest.json"), json.encodeToString(updated))
            _packs.value = readPacksFromDisk()
        }
    }

    suspend fun deletePack(packId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(packsRoot, packId)
            if (dir.exists()) dir.deleteRecursively()
            configStore.update { cfg ->
                cfg.copy(
                    activePackId = if (cfg.activePackId == packId) null else cfg.activePackId,
                    selectedPackId = if (cfg.selectedPackId == packId) null else cfg.selectedPackId,
                    activeCannonPackId = if (cfg.activeCannonPackId == packId) null else cfg.activeCannonPackId,
                    selectedCannonPackId = if (cfg.selectedCannonPackId == packId) null else cfg.selectedCannonPackId
                )
            }
            _packs.value = readPacksFromDisk()
        }
    }

    /**
     * Quickly inspects a ZIP archive's entry names (without full extraction)
     * to detect whether it looks like a PC War Thunder voice pack (sound/mod/, config.blk, leading underscore banks).
     */
    suspend fun detectPcPackSignature(
        uri: Uri,
        referencePreloadedBankSizes: Map<String, Long> = emptyMap()
    ): PcPackHint = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "voice_pack.zip"
        val format = runCatching {
            context.contentResolver.openInputStream(uri)?.use { ArchiveFormatDetector.detect(it) }
                ?: ArchiveFormat.UNKNOWN
        }.getOrDefault(ArchiveFormat.UNKNOWN)

        if (format == ArchiveFormat.UNKNOWN) {
            return@withContext PcPackHint(displayName, isLikelyPcPack = false, reason = "")
        }

        if (format == ArchiveFormat.RAR4 || format == ArchiveFormat.RAR5) {
            val tempRar = File(context.cacheDir, ".tmp_sig_${System.nanoTime()}.rar")
            return@withContext try {
                val ins = context.contentResolver.openInputStream(uri)
                    ?: return@withContext PcPackHint(displayName, isLikelyPcPack = false, reason = "")
                var written = 0L
                val buf = ByteArray(64 * 1024)
                ins.use { raw ->
                    FileOutputStream(tempRar).use { fos ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val r = raw.read(buf)
                            if (r <= 0) break
                            written += r
                            if (written > PathSafetyGuard.MAX_IMPORT_TOTAL_BYTES) {
                                return@withContext PcPackHint(displayName, isLikelyPcPack = false, reason = "")
                            }
                            fos.write(buf, 0, r)
                        }
                    }
                }
                val acc = PcSignatureAccumulator(displayName, referencePreloadedBankSizes)
                SafeRarExtractor.inspectEntriesForSignature(
                    rarFile = tempRar,
                    shouldReadPrefix = { norm ->
                        val fileName = norm.replace('\\', '/').lowercase().substringAfterLast('/')
                        fileName.endsWith(".bank") && acc.shouldInspectHeader(fileName)
                    },
                    onEntry = { name, unpackedSize, prefix ->
                        acc.recordEntry(name, unpackedSize, prefix)
                    }
                )
                acc.buildHint()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                PcPackHint(displayName, isLikelyPcPack = false, reason = "")
            } finally {
                runCatching { tempRar.delete() }
            }
        }

        fun scanWithCharset(charset: java.nio.charset.Charset): Pair<PcPackHint, Boolean> {
            val acc = PcSignatureAccumulator(displayName, referencePreloadedBankSizes)
            var sawReplacementChar = false
            val ins = context.contentResolver.openInputStream(uri)
                ?: return PcPackHint(displayName, isLikelyPcPack = false, reason = "") to false
            ins.use { raw ->
                ZipInputStream(BufferedInputStream(raw), charset).use { zis ->
                    val prefixBuf = ByteArray(256 * 1024)
                    val discardBuf = ByteArray(64 * 1024)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.name.contains('\uFFFD')) {
                            sawReplacementChar = true
                        }
                        val norm = entry.name.replace('\\', '/').lowercase()
                        val fileName = norm.substringAfterLast('/')
                        var headerSlice: ByteArray? = null
                        var actualEntrySize = entry.size
                        if (fileName.endsWith(".bank") && acc.shouldInspectHeader(fileName)) {
                            var filled = 0
                            while (filled < prefixBuf.size) {
                                val r = zis.read(prefixBuf, filled, prefixBuf.size - filled)
                                if (r <= 0) break
                                filled += r
                            }
                            actualEntrySize = if (entry.size > 0L) entry.size else filled.toLong()
                            if (entry.size <= 0L && acc.needsExactSizeForOffsetCheck(fileName) && filled == prefixBuf.size) {
                                while (true) {
                                    val r = zis.read(discardBuf)
                                    if (r <= 0) break
                                    actualEntrySize += r
                                }
                            }
                            if (filled >= 20) {
                                headerSlice = if (filled == prefixBuf.size) prefixBuf else prefixBuf.copyOf(filled)
                            }
                        }
                        acc.recordEntry(entry.name, actualEntrySize, headerSlice)
                        zis.closeEntry()
                    }
                }
            }
            return acc.buildHint() to sawReplacementChar
        }

        try {
            val (utf8Hint, sawReplacementChar) = scanWithCharset(Charsets.UTF_8)
            if (sawReplacementChar) {
                runCatching { scanWithCharset(java.nio.charset.Charset.forName("GBK")).first }
                    .getOrDefault(utf8Hint)
            } else {
                utf8Hint
            }
        } catch (_: IllegalArgumentException) {
            runCatching { scanWithCharset(java.nio.charset.Charset.forName("GBK")).first }
                .getOrDefault(PcPackHint(displayName, isLikelyPcPack = false, reason = ""))
        } catch (_: Throwable) {
            PcPackHint(displayName, isLikelyPcPack = false, reason = "")
        }
    }

    suspend fun detectPcPackSignatureFromFolder(
        treeUri: Uri,
        referencePreloadedBankSizes: Map<String, Long> = emptyMap()
    ): PcPackHint = withContext(Dispatchers.IO) {
        runCatching {
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: return@runCatching PcPackHint("文件夹语音包", isLikelyPcPack = false, reason = "")
            val displayName = rootDoc.name ?: "文件夹语音包"
            val acc = PcSignatureAccumulator(displayName, referencePreloadedBankSizes)
            val prefixBuf = ByteArray(256 * 1024)
            var visited = 0

            fun walk(doc: DocumentFile, prefix: String, depth: Int) {
                if (depth > PathSafetyGuard.MAX_SCAN_DEPTH) return
                for (child in doc.listFiles()) {
                    visited++
                    if (visited > PathSafetyGuard.MAX_VISITED_ENTRIES) return
                    val name = child.name ?: continue
                    val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (child.isDirectory) {
                        walk(child, rel, depth + 1)
                    } else if (child.isFile) {
                        val fileNameLower = name.lowercase()
                        var headerSlice: ByteArray? = null
                        if (fileNameLower.endsWith(".bank") && acc.shouldInspectHeader(fileNameLower)) {
                            headerSlice = readHeaderPrefix(child.uri, prefixBuf)
                        }
                        acc.recordEntry(rel, child.length().coerceAtLeast(0L), headerSlice)
                    }
                }
            }

            walk(rootDoc, "", 0)
            acc.buildHint()
        }.getOrDefault(PcPackHint("文件夹语音包", false, ""))
    }

    suspend fun detectPcPackSignatureFromUris(
        uris: List<Uri>,
        packName: String,
        referencePreloadedBankSizes: Map<String, Long> = emptyMap()
    ): PcPackHint = withContext(Dispatchers.IO) {
        runCatching {
            val acc = PcSignatureAccumulator(packName, referencePreloadedBankSizes)
            val prefixBuf = ByteArray(256 * 1024)
            for (uri in uris) {
                val doc = DocumentFile.fromSingleUri(context, uri)
                val name = queryDisplayName(uri) ?: doc?.name ?: continue
                val fileNameLower = name.lowercase()
                val headerSlice = if (fileNameLower.endsWith(".bank") && acc.shouldInspectHeader(fileNameLower)) {
                    readHeaderPrefix(uri, prefixBuf)
                } else {
                    null
                }
                val sizeBytes = doc?.length()?.coerceAtLeast(0L) ?: 0L
                acc.recordEntry(name, sizeBytes, headerSlice)
            }
            acc.buildHint()
        }.getOrDefault(PcPackHint(packName, false, ""))
    }

    private fun readHeaderPrefix(uri: Uri, prefixBuf: ByteArray): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { ins ->
                var filled = 0
                while (filled < prefixBuf.size) {
                    val r = ins.read(prefixBuf, filled, prefixBuf.size - filled)
                    if (r <= 0) break
                    filled += r
                }
                if (filled >= 20) {
                    if (filled == prefixBuf.size) prefixBuf else prefixBuf.copyOf(filled)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    suspend fun exportPackToZip(packId: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val pack = _packs.value.firstOrNull { it.id == packId }
                ?: error("找不到语音包")
            val safeName = pack.name.replace(Regex("[^a-zA-Z0-9_\\-\\u4e00-\\u9fa5]"), "_")
            val outZip = File(exportsRoot, "${safeName}_wtm.zip")
            outZip.parentFile?.mkdirs()

            ZipOutputStream(FileOutputStream(outZip)).use { zos ->
                for (pf in pack.files) {
                    val f = getPackFile(packId, pf.relativePath)
                    if (!f.exists()) continue
                    zos.putNextEntry(ZipEntry(pf.relativePath))
                    FileInputStream(f).use { it.copyTo(zos, 64 * 1024) }
                    zos.closeEntry()
                }
            }
            outZip
        }
    }

    /**
     * Applies a voice pack to /storage/emulated/0/Android/data/<pkg>/<soundSubPath>.
     * Automatically cleans files from previously applied pack and safely backs up originals first.
     */
    suspend fun applyPack(
        packId: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<ApplyPackResult> = applyPacks(listOf(packId), onProgress)

    /**
     * Applies one or more selected packs (e.g. a voice pack + a cannon/SFX pack simultaneously).
     * Automatically cleans stale files from previously applied packs and safely backs up originals first.
     */
    suspend fun applyPacks(
        packIds: List<String>,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<ApplyPackResult> = withContext(Dispatchers.IO) {
        gameDirMutex.withLock {
            runCatching {
                val uniqueIds = packIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                val packsToApply = uniqueIds.mapNotNull { id -> _packs.value.firstOrNull { it.id == id } }
                require(packsToApply.isNotEmpty()) { "找不到目标语音包" }

                val provider = storageManager.requireActiveProvider().getOrThrow()
                val cfg = configStore.current
                val targetRoot = PathSafetyGuard.validateGameSoundPath(cfg.resolvedSoundDir, expectedPackageName = cfg.packageName).getOrThrow()

                provider.ensureDirectory(targetRoot).getOrThrow()

                // Guard against misconfigured / wrong directory before backing up or writing anything
                val existingTopEntries = provider.listFiles(targetRoot, recursive = false).getOrDefault(emptyList())
                PathSafetyGuard.validateTargetSoundDirBeforeWrite(targetRoot, existingTopEntries, expectedPackageName = cfg.packageName).getOrThrow()

                val currentManifest = readBackupManifest()
                val updatedEntries = currentManifest.entries.toMutableMap()
                val updatedAdded = currentManifest.addedFiles.toMutableSet()
                val updatedInstalled = currentManifest.installedFileHashes.toMutableMap()

                // Collect every SHA-256 across all imported voice packs + currently installed mod files
                // so a voice pack file is NEVER mistakenly backed up into the original backup vault.
                val allKnownModHashes = HashSet<String>().apply {
                    addAll(updatedInstalled.values)
                    _packs.value.forEach { p ->
                        p.files.forEach { f ->
                            if (f.sha256.isNotBlank()) add(f.sha256)
                        }
                    }
                }

                // Merge file entries across all selected packs (case-insensitive dedup, later pack wins if overlapping)
                val mergedEntriesByLower = LinkedHashMap<String, Pair<VoicePack, VoicePackFile>>()
                for (p in packsToApply) {
                    for (pf in p.files) {
                        val safeRel = PathSafetyGuard.sanitizeRelativePath(pf.relativePath)
                            ?: error("安全拦截：语音包条目路径非法 (${pf.relativePath})")
                        mergedEntriesByLower[safeRel.lowercase()] = p to pf.copy(relativePath = safeRel)
                    }
                }
                val mergedEntries = mergedEntriesByLower.values.toList()
                val newPackRelPaths = mergedEntries.map { it.second.relativePath }
                var cleanedOldCount = 0
                var backedUpCount = 0
                var replacedCount = 0
                var manifestDirty = false

                try {
                    // 1. Clean/restore any previously installed pack files that are NOT in the new combined set
                    val staleRelPaths = findStaleInstalledPathsIgnoreCase(
                        installedKeys = updatedInstalled.keys,
                        newPackRelPaths = newPackRelPaths
                    )
                    staleRelPaths.forEachIndexed { idx, rel ->
                        val safeStaleRel = PathSafetyGuard.sanitizeRelativePath(rel) ?: return@forEachIndexed
                        onProgress(
                            0.05f + 0.15f * (idx.toFloat() / maxOf(1, staleRelPaths.size)),
                            "清理旧语音包残留: $safeStaleRel"
                        )
                        val gamePath = "$targetRoot/$safeStaleRel"
                        val backupPair = findBackupEntryIgnoreCase(updatedEntries, safeStaleRel)
                        val backupEntry = backupPair?.second
                        val backupFile = File(backupRoot, backupPair?.first ?: safeStaleRel)
                        if (backupEntry != null) {
                            verifyBackupFileIntegrity(backupFile, backupEntry).getOrThrow()
                            provider.copyToGame(backupFile, gamePath).getOrThrow()
                            cleanedOldCount++
                        } else if (updatedAdded.any { it.equals(safeStaleRel, ignoreCase = true) }) {
                            provider.deleteGameFile(gamePath).getOrThrow()
                            updatedAdded.removeAll { it.equals(safeStaleRel, ignoreCase = true) }
                            cleanedOldCount++
                        }
                        updatedInstalled.remove(rel)
                        manifestDirty = true
                    }

                    // 2. Backup genuine original files & copy all merged pack files
                    mergedEntries.forEachIndexed { idx, (ownerPack, pf) ->
                        val safeRel = pf.relativePath
                        val baseP = 0.20f + 0.75f * (idx.toFloat() / maxOf(1, mergedEntries.size))
                        val gamePath = "$targetRoot/$safeRel"
                        val localPackFile = getPackFile(ownerPack.id, safeRel)
                        require(localPackFile.exists()) { "本地语音包文件缺失: $safeRel" }

                        val existsInGame = provider.exists(gamePath)
                        if (cfg.autoBackupBeforeApply && existsInGame) {
                            val existingBackupPair = findBackupEntryIgnoreCase(updatedEntries, safeRel)
                            val existingBackup = existingBackupPair?.second
                            val existingBackupFile = File(backupRoot, existingBackupPair?.first ?: safeRel)
                            val currentGameHash = provider.computeSha256(gamePath).getOrNull()
                            val shouldBackup = shouldBackupGameFile(
                                relativePath = safeRel,
                                existingBackup = existingBackup,
                                existingBackupFileExists = existingBackupFile.exists(),
                                currentGameFileHash = currentGameHash,
                                addedFiles = updatedAdded,
                                knownModHashes = allKnownModHashes
                            )

                            if (shouldBackup) {
                                onProgress(baseP, "备份原版: $safeRel")
                                val backupDest = File(backupRoot, safeRel)
                                backupDest.parentFile?.mkdirs()
                                val backupTmp = File(backupDest.parentFile, ".tmp_bak_${System.nanoTime()}_${backupDest.name}")
                                try {
                                    provider.copyFromGame(gamePath, backupTmp).getOrThrow()
                                    if (backupTmp.length() > PathSafetyGuard.MAX_BACKUP_SINGLE_FILE_BYTES) {
                                        error("安全熔断：待备份文件「$safeRel」体积异常超过 ${PathSafetyGuard.formatByteLimit(PathSafetyGuard.MAX_BACKUP_SINGLE_FILE_BYTES)}，已中止替换")
                                    }
                                    val origHash = computeFileSha256(backupTmp)
                                    // Double-check downloaded hash against known mod hashes before committing to original vault
                                    if (origHash in allKnownModHashes) {
                                        backupTmp.delete()
                                    } else {
                                        if (!backupTmp.renameTo(backupDest)) {
                                            backupTmp.copyTo(backupDest, overwrite = true)
                                            backupTmp.delete()
                                        }
                                        if (existingBackupPair != null && existingBackupPair.first != safeRel) {
                                            updatedEntries.remove(existingBackupPair.first)
                                        }
                                        updatedEntries[safeRel] = BackupEntry(
                                            relativePath = safeRel,
                                            originalSha256 = origHash,
                                            originalSize = backupDest.length(),
                                            backedUpAt = System.currentTimeMillis()
                                        )
                                        updatedAdded.removeAll { it.equals(safeRel, ignoreCase = true) }
                                        backedUpCount++
                                        manifestDirty = true
                                    }
                                } catch (t: Throwable) {
                                    runCatching { backupTmp.delete() }
                                    throw t
                                }
                            }
                        } else if (!existsInGame && findBackupEntryIgnoreCase(updatedEntries, safeRel) == null) {
                            updatedAdded.add(safeRel)
                            manifestDirty = true
                        }

                        onProgress(baseP + 0.02f, "写入音频: $safeRel")
                        provider.copyToGame(localPackFile, gamePath).getOrThrow()
                        updatedInstalled.keys.removeAll { it.equals(safeRel, ignoreCase = true) && it != safeRel }
                        updatedInstalled[safeRel] = pf.sha256
                        allKnownModHashes.add(pf.sha256)
                        replacedCount++
                        manifestDirty = true
                    }
                } finally {
                    if (manifestDirty) {
                        saveBackupManifest(
                            BackupManifest(
                                entries = updatedEntries,
                                addedFiles = updatedAdded,
                                installedFileHashes = updatedInstalled
                            )
                        )
                    }
                }

                val newActiveVoiceId = packsToApply.firstOrNull { !PackContentDetector.isCannonOnlyPack(it) }?.id
                val newActiveCannonId = packsToApply.firstOrNull { PackContentDetector.isCannonOnlyPack(it) }?.id
                configStore.update {
                    it.copy(
                        activePackId = newActiveVoiceId,
                        activeCannonPackId = newActiveCannonId
                    )
                }
                val combinedName = packsToApply.joinToString(" + ") { it.name }
                onProgress(1f, "替换完成")

                ApplyPackResult(
                    packName = combinedName,
                    replacedCount = replacedCount,
                    backedUpCount = backedUpCount,
                    cleanedOldCount = cleanedOldCount
                )
            }
        }
    }

    suspend fun restoreOriginal(
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<RestoreOriginalResult> = withContext(Dispatchers.IO) {
        gameDirMutex.withLock {
            runCatching {
                val provider = storageManager.requireActiveProvider().getOrThrow()
                val cfg = configStore.current
                val targetRoot = PathSafetyGuard.validateGameSoundPath(cfg.resolvedSoundDir, expectedPackageName = cfg.packageName).getOrThrow()
                val manifest = readBackupManifest()

                val entriesToRestore = manifest.entries.values.toList()
                val addedToDelete = manifest.addedFiles.toList()
                val totalOps = maxOf(1, entriesToRestore.size + addedToDelete.size)
                var done = 0
                var restoredCount = 0
                var deletedAddedCount = 0

                val remainingAdded = manifest.addedFiles.toMutableSet()
                val remainingInstalled = manifest.installedFileHashes.toMutableMap()
                val failedRestores = mutableListOf<String>()
                var manifestDirty = false

                try {
                    for (entry in entriesToRestore) {
                        val safeRel = PathSafetyGuard.sanitizeRelativePath(entry.relativePath) ?: continue
                        onProgress(done.toFloat() / totalOps, "校验并还原原版: $safeRel")
                        val backupFile = File(backupRoot, safeRel)
                        val integrity = verifyBackupFileIntegrity(backupFile, entry)
                        if (integrity.isSuccess) {
                            provider.copyToGame(backupFile, "$targetRoot/$safeRel").getOrThrow()
                            restoredCount++
                            remainingInstalled.keys.removeAll { it.equals(safeRel, ignoreCase = true) }
                            manifestDirty = true
                        } else {
                            failedRestores.add(integrity.exceptionOrNull()?.message ?: "备份校验失败: $safeRel")
                            if (remainingInstalled.keys.none { it.equals(safeRel, ignoreCase = true) }) {
                                remainingInstalled[safeRel] = "pending_restore_failed"
                                manifestDirty = true
                            }
                        }
                        done++
                    }

                    for (rel in addedToDelete) {
                        val safeRel = PathSafetyGuard.sanitizeRelativePath(rel) ?: continue
                        onProgress(done.toFloat() / totalOps, "清理新增文件: $safeRel")
                        val gamePath = "$targetRoot/$safeRel"
                        if (provider.exists(gamePath)) {
                            provider.deleteGameFile(gamePath).getOrThrow()
                            deletedAddedCount++
                        }
                        remainingAdded.removeAll { it.equals(safeRel, ignoreCase = true) }
                        remainingInstalled.keys.removeAll { it.equals(safeRel, ignoreCase = true) }
                        manifestDirty = true
                        done++
                    }
                } finally {
                    if (manifestDirty) {
                        saveBackupManifest(
                            manifest.copy(
                                addedFiles = remainingAdded,
                                installedFileHashes = remainingInstalled
                            )
                        )
                    }
                }

                if (failedRestores.isNotEmpty()) {
                    val summary = failedRestores.take(3).joinToString("；")
                    val extra = if (failedRestores.size > 3) " 等 ${failedRestores.size} 项" else ""
                    error("还原未完成（已保留待处理状态，未写入异常备份）：$summary$extra")
                }

                // Preserve backup files on disk so user stays protected, clear active mod tracking
                saveBackupManifest(
                    manifest.copy(
                        addedFiles = emptySet(),
                        installedFileHashes = emptyMap()
                    )
                )
                configStore.update { it.copy(activePackId = null, activeCannonPackId = null) }
                onProgress(1f, "已还原为原版语音")

                RestoreOriginalResult(
                    restoredCount = restoredCount,
                    deletedAddedCount = deletedAddedCount
                )
            }
        }
    }

    /**
     * Checks whether modified voice pack files are currently installed in /files/sound/.
     * If so, restores original files before game launch so WTM passes startup integrity verification.
     */
    suspend fun ensureOriginalBeforeLaunch(
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<RestoreOriginalResult> = withContext(Dispatchers.IO) {
        val manifest = readBackupManifest()
        val hasActiveChanges = manifest.installedFileHashes.isNotEmpty() ||
            manifest.addedFiles.isNotEmpty() ||
            configStore.current.hasActiveReplacement
        if (!hasActiveChanges) {
            Result.success(RestoreOriginalResult(restoredCount = 0, deletedAddedCount = 0))
        } else {
            restoreOriginal(onProgress)
        }
    }

    suspend fun clearBackupVault(): Result<Unit> = withContext(Dispatchers.IO) {
        gameDirMutex.withLock {
            runCatching {
                if (backupRoot.exists()) backupRoot.deleteRecursively()
                backupRoot.mkdirs()
                saveBackupManifest(BackupManifest())
                configStore.update { it.copy(activePackId = null, activeCannonPackId = null) }
            }
        }
    }

    private fun writeTextAtomically(targetFile: File, text: String) {
        targetFile.parentFile?.mkdirs()
        val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp_${System.nanoTime()}")
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(text.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    suspend fun scanGameSoundDir(): Result<List<GameSoundItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val provider = storageManager.requireActiveProvider().getOrThrow()
            val targetRoot = configStore.current.resolvedSoundDir.trimEnd('/')
            val entries = provider.listFiles(targetRoot, recursive = true).getOrThrow()
            val manifest = readBackupManifest()
            val backupByLower = manifest.entries.keys.associateBy { it.lowercase() }
            val addedLower = manifest.addedFiles.map { it.lowercase() }.toSet()
            val installedLower = manifest.installedFileHashes.keys.map { it.lowercase() }.toSet()

            entries.filter { !it.isDirectory }.map { entry ->
                val rel = entry.relativePath
                val relLower = rel.lowercase()
                val backupRel = backupByLower[relLower]
                val hasBackup = backupRel != null && File(backupRoot, backupRel).exists()
                val status = when {
                    relLower in addedLower -> GameFileStatus.ADDED
                    relLower in installedLower -> GameFileStatus.MODDED
                    hasBackup -> GameFileStatus.ORIGINAL
                    entry.name.endsWith(".bank", ignoreCase = true) -> GameFileStatus.ORIGINAL
                    else -> GameFileStatus.UNKNOWN
                }
                GameSoundItem(entry = entry, status = status, hasBackup = hasBackup)
            }
        }
    }

    suspend fun extractGameFileToLocal(entry: GameFileEntry, destFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val provider = storageManager.requireActiveProvider().getOrThrow()
                provider.copyFromGame(entry.absolutePath, destFile).getOrThrow()
                destFile
            }
        }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    companion object {
        /**
         * Determines whether a file currently present in the game directory should be backed up
         * as a genuine original game asset before overwriting it with a voice pack file.
         *
         * Prevents backup vault pollution across consecutive pack switches (Pack A -> Pack B without
         * restoring), added non-original files, or after clearing the backup vault while a pack is active.
         */
        internal fun findBackupEntryIgnoreCase(
            entries: Map<String, BackupEntry>,
            relativePath: String
        ): Pair<String, BackupEntry>? {
            entries[relativePath]?.let { return relativePath to it }
            val low = relativePath.lowercase()
            return entries.entries.firstOrNull { it.key.lowercase() == low }?.let { it.key to it.value }
        }

        internal fun findStaleInstalledPathsIgnoreCase(
            installedKeys: Set<String>,
            newPackRelPaths: Collection<String>
        ): List<String> {
            val newLower = newPackRelPaths.map { it.lowercase() }.toSet()
            return installedKeys.filter { it.lowercase() !in newLower }
        }

        fun shouldBackupGameFile(
            relativePath: String,
            existingBackup: BackupEntry?,
            existingBackupFileExists: Boolean,
            currentGameFileHash: String?,
            addedFiles: Set<String>,
            knownModHashes: Set<String>
        ): Boolean {
            // Rule 1: Never back up a file we know was added by a voice pack and didn't exist originally
            if (addedFiles.any { it.equals(relativePath, ignoreCase = true) }) return false

            // Rule 2: Never back up any file whose hash matches an installed or imported voice pack file
            if (!currentGameFileHash.isNullOrBlank() && currentGameFileHash in knownModHashes) {
                return false
            }

            // Rule 3: No backup yet (or backup file missing on disk) -> back up this genuine original file
            if (existingBackup == null || !existingBackupFileExists) {
                return true
            }

            // Rule 4: Backup exists -> refresh only if game officially updated the original file
            return !currentGameFileHash.isNullOrBlank() &&
                currentGameFileHash != existingBackup.originalSha256
        }

        fun verifyBackupFileIntegrity(backupFile: File, entry: BackupEntry): Result<Unit> = runCatching {
            require(backupFile.exists() && backupFile.isFile) {
                "备份文件缺失 (${entry.relativePath})"
            }
            if (entry.originalSize > 0L) {
                val actualSize = backupFile.length()
                require(actualSize == entry.originalSize) {
                    "备份文件大小不匹配 (${entry.relativePath}，期望 ${entry.originalSize} B，实际 $actualSize B)"
                }
            }
            if (entry.originalSha256.isNotBlank()) {
                val actualSha = computeFileSha256(backupFile)
                require(actualSha.equals(entry.originalSha256, ignoreCase = true)) {
                    "备份文件 SHA-256 校验失败 (${entry.relativePath})"
                }
            }
        }

        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    digest.update(buf, 0, r)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        /**
         * Strips common wrapper prefixes (e.g. MyPack/sound/mod/foo.bank -> foo.bank)
         * so extracted voice packs align cleanly with /files/sound/.
         */
        /**
         * War Thunder Mobile stores all `.bank` / `.fsb` assets flat inside `/files/sound/`.
         * Regardless of arbitrary wrapper or category folders inside a ZIP or local directory
         * (e.g. `主包/`, `副包/`, `sound/mod/`, nested version folders), flatten directly to bare
         * filenames and resolve any case-insensitive duplicates by preferring the larger file.
         */
        fun normalizeRelativePaths(items: List<Pair<String, File>>): Map<String, File> {
            if (items.isEmpty()) return emptyMap()

            val byLowerName = linkedMapOf<String, Pair<String, File>>()
            for ((rawPath, file) in items) {
                val baseName = rawPath.replace('\\', '/')
                    .trim('/')
                    .substringAfterLast('/')
                    .ifBlank { file.name }
                if (baseName.isBlank()) continue
                val key = baseName.lowercase()
                val existing = byLowerName[key]
                if (existing == null || file.length() > existing.second.length()) {
                    byLowerName[key] = baseName to file
                }
            }

            val result = linkedMapOf<String, File>()
            for ((baseName, file) in byLowerName.values) {
                result[baseName] = file
            }
            return result
        }

        data class ImportFilterResult(
            val kept: Map<String, File>,
            val skippedSystemOrEmptyCount: Int,
            val skippedNotInGameCount: Int,
            val fallbackKeptAll: Boolean
        )

        private val BLOCKED_SYSTEM_BANKS = setOf(
            "masterbank.bank",
            "masterbank.assets.bank",
            "masterbank.strings.bank",
            "launcher.bank",
            "launcher.strings.bank"
        )

        /**
         * Filters flattened imported audio files:
         * 1. Always removes dangerous global routing banks (`masterbank*`, `launcher*`) and 0-byte / 0-audio empty `.assets.bank` stubs.
         * 2. When [installedGameBankNamesLower] is known (storage permission ready), keeps only files matching existing files in WTM's `/files/sound/`.
         * 3. Safety fallback: if game-dir filtering would drop every file, keeps all safe non-empty files instead of failing.
         */
        fun filterImportedBankEntries(
            normalizedMap: Map<String, File>,
            installedGameBankNamesLower: Set<String>
        ): ImportFilterResult {
            val safeNonEmpty = linkedMapOf<String, File>()
            var skippedSystemOrEmpty = 0

            for ((name, file) in normalizedMap) {
                val low = name.lowercase()
                if (low in BLOCKED_SYSTEM_BANKS || file.length() <= 0L) {
                    skippedSystemOrEmpty++
                    continue
                }
                if (low.endsWith(".assets.bank")) {
                    val parsed = FmodBankParser.parse(file).getOrNull()
                    if (parsed != null && parsed.isRiffFev && parsed.totalSubsounds == 0) {
                        skippedSystemOrEmpty++
                        continue
                    }
                }
                safeNonEmpty[name] = file
            }

            if (installedGameBankNamesLower.isEmpty() || safeNonEmpty.isEmpty()) {
                return ImportFilterResult(
                    kept = safeNonEmpty,
                    skippedSystemOrEmptyCount = skippedSystemOrEmpty,
                    skippedNotInGameCount = 0,
                    fallbackKeptAll = false
                )
            }

            val matched = linkedMapOf<String, File>()
            for ((name, file) in safeNonEmpty) {
                if (name.lowercase() in installedGameBankNamesLower) {
                    matched[name] = file
                }
            }

            return if (matched.isNotEmpty()) {
                ImportFilterResult(
                    kept = matched,
                    skippedSystemOrEmptyCount = skippedSystemOrEmpty,
                    skippedNotInGameCount = safeNonEmpty.size - matched.size,
                    fallbackKeptAll = false
                )
            } else {
                ImportFilterResult(
                    kept = safeNonEmpty,
                    skippedSystemOrEmptyCount = skippedSystemOrEmpty,
                    skippedNotInGameCount = 0,
                    fallbackKeptAll = true
                )
            }
        }
    }

    private suspend fun fetchInstalledGameBankNamesLower(): Set<String> {
        val provider = storageManager.requireActiveProvider().getOrNull() ?: return emptySet()
        val targetRoot = configStore.current.resolvedSoundDir.trimEnd('/')
        return provider.listFiles(targetRoot, recursive = false)
            .getOrDefault(emptyList())
            .filter { !it.isDirectory }
            .map { it.name.lowercase() }
            .toSet()
    }
}
