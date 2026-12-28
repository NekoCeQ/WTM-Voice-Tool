package com.wtmt.voicechanger.storage

import java.io.File
import java.net.URLDecoder
import java.nio.file.Files

/**
 * Central safety guard protecting against wrong directory selection, accidental mass-copy/backup,
 * path traversal in voice packs, and runaway recursive folder scans.
 */
object PathSafetyGuard {

    const val MAX_SCAN_DEPTH = 6
    const val MAX_VISITED_ENTRIES = 1500
    const val MAX_IMPORT_FILES = 500
    const val MAX_SINGLE_FILE_BYTES = 1024L * 1024L * 1024L       // 1 GB
    const val MAX_IMPORT_TOTAL_BYTES = 4096L * 1024L * 1024L      // 4 GB
    const val MAX_BACKUP_SINGLE_FILE_BYTES = 1024L * 1024L * 1024L // 1 GB

    fun formatByteLimit(bytes: Long): String {
        val oneGb = 1024L * 1024L * 1024L
        val oneMb = 1024L * 1024L
        return when {
            bytes >= oneGb && bytes % oneGb == 0L -> "${bytes / oneGb} GB"
            bytes >= oneGb -> String.format(java.util.Locale.US, "%.1f GB", bytes.toDouble() / oneGb.toDouble())
            bytes >= oneMb && bytes % oneMb == 0L -> "${bytes / oneMb} MB"
            bytes >= oneMb -> String.format(java.util.Locale.US, "%.1f MB", bytes.toDouble() / oneMb.toDouble())
            else -> "$bytes B"
        }
    }

    private val VOICE_PACK_EXTENSIONS = setOf("bank", "fsb")
    private val STUDIO_AUDIO_EXTENSIONS = setOf("wav", "mp3", "ogg", "m4a", "flac", "aac", "opus")

    private val FORBIDDEN_EXACT_PATHS = setOf(
        "/",
        "/system",
        "/vendor",
        "/product",
        "/odm",
        "/data",
        "/proc",
        "/sys",
        "/dev",
        "/etc",
        "/mnt",
        "/storage",
        "/storage/emulated",
        "/storage/emulated/0",
        "/storage/self",
        "/storage/self/primary",
        "/sdcard",
        "/storage/emulated/0/android",
        "/storage/emulated/0/android/data",
        "/storage/emulated/0/android/obb",
        "/storage/emulated/0/android/media",
        "/sdcard/android",
        "/sdcard/android/data",
        "/sdcard/android/obb",
        "/sdcard/android/media",
        "/storage/emulated/0/download",
        "/storage/emulated/0/downloads",
        "/storage/emulated/0/dcim",
        "/storage/emulated/0/pictures",
        "/storage/emulated/0/movies",
        "/storage/emulated/0/music",
        "/storage/emulated/0/documents",
        "/storage/emulated/0/alarms",
        "/storage/emulated/0/notifications",
        "/storage/emulated/0/ringtones",
        "/storage/emulated/0/podcasts",
        "/sdcard/download",
        "/sdcard/downloads",
        "/sdcard/dcim",
        "/sdcard/pictures",
        "/sdcard/movies",
        "/sdcard/music",
        "/sdcard/documents"
    )

    private val FORBIDDEN_PREFIXES = listOf(
        "/system/",
        "/vendor/",
        "/product/",
        "/odm/",
        "/proc/",
        "/sys/",
        "/dev/",
        "/etc/",
        "/storage/emulated/0/dcim/",
        "/storage/emulated/0/pictures/",
        "/storage/emulated/0/movies/",
        "/sdcard/dcim/",
        "/sdcard/pictures/",
        "/sdcard/movies/"
    )

    fun isVoicePackAudioFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in VOICE_PACK_EXTENSIONS
    }

    fun isStudioAudioFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in STUDIO_AUDIO_EXTENSIONS
    }

    /**
     * Validates a relative file path inside a voice pack or ZIP/folder import.
     * Blocks absolute paths, drive prefixes, control characters, and '..' traversal segments.
     */
    fun sanitizeRelativePath(rawRelPath: String): String? {
        if (rawRelPath.isBlank()) return null
        if (rawRelPath.any { it.code < 32 }) return null
        val replaced = rawRelPath.replace('\\', '/').trim()
        if (replaced.startsWith("/") || replaced.contains(':')) return null
        val segments = replaced.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return null
        for (seg in segments) {
            if (seg == "." || seg == ".." || seg.contains('\u0000')) return null
        }
        return segments.joinToString("/")
    }

    private val ANDROID_DATA_GAME_SUBPATH_REGEX = Regex(
        "^/(?:storage/emulated/0|sdcard|storage/self/primary)/android/data/([a-z0-9_]+(?:\\.[a-z0-9_]+)+)/(.+)$"
    )

    val DEFAULT_PRIVILEGED_ROOTS: List<String> = listOf(
        "/storage/emulated/0/Android/data",
        "/sdcard/Android/data",
        "/storage/self/primary/Android/data"
    )

    /**
     * Validates that a configured game sound directory or file path resides inside
     * Android/data/<packageName>/<subpath> and is not a dangerous system, storage root,
     * personal media, or top-level Android/data path.
     */
    fun validateGameSoundPath(
        rawPath: String,
        expectedPackageName: String? = null
    ): Result<String> = runCatching {
        val trimmed = rawPath.trim()
        require(trimmed.startsWith("/")) { "安全拦截：目标游戏路径必须是以 / 开头的绝对路径" }
        require(trimmed.none { it.code < 32 || it == '\u0000' }) { "安全拦截：目标路径包含非法控制字符" }

        val segments = trimmed.split('/').filter { it.isNotEmpty() }
        require(segments.isNotEmpty()) { "安全拦截：禁止选择系统根目录 /" }
        require(segments.none { it == "." || it == ".." }) { "安全拦截：目标路径不允许包含 . 或 .. 路径跳转" }

        val normalized = "/" + segments.joinToString("/")
        val lower = normalized.lowercase()

        require(lower !in FORBIDDEN_EXACT_PATHS) {
            "安全拦截：禁止将「$normalized」设为游戏语音目录，请指向游戏的 files/sound 目录"
        }
        for (prefix in FORBIDDEN_PREFIXES) {
            require(!lower.startsWith(prefix)) {
                "安全拦截：禁止将系统或个人媒体目录「$normalized」设为游戏语音目录"
            }
        }

        // Prevent targeting /storage/emulated/0/Android/data/<pkg> directly without a subdirectory (e.g. files/sound)
        val androidDataMatch = Regex("^/(?:storage/emulated/0|sdcard|storage/self/primary)/android/data/([^/]+)$").find(lower)
        require(androidDataMatch == null) {
            "安全拦截：不能直接指向应用数据根目录，请具体到 files/sound 子目录"
        }

        // Enforce allowlist boundary: must be under Android/data/<packageName>/<subpath>
        val allowedMatch = ANDROID_DATA_GAME_SUBPATH_REGEX.find(lower)
            ?: error("安全拦截：特权路径必须位于 Android/data/<游戏包名>/ 子目录内，已拒绝「$normalized」")

        val pkg = allowedMatch.groupValues[1]
        if (!expectedPackageName.isNullOrBlank()) {
            require(pkg.equals(expectedPackageName.trim(), ignoreCase = true)) {
                "安全拦截：路径所属包名「$pkg」与当前配置的游戏包名「${expectedPackageName.trim()}」不一致"
            }
        }

        normalized
    }

    /**
     * Resolves and validates a privileged filesystem target against allowed roots,
     * rejecting '..' traversal, out-of-bounds canonical paths, and symlink escapes.
     *
     * When [allowedRoots] is null, enforces [validateGameSoundPath] and checks canonical
     * containment against [DEFAULT_PRIVILEGED_ROOTS].
     */
    fun resolveSafePrivilegedFile(
        rawPath: String,
        allowedRoots: List<String>? = null,
        rejectSymlinkTarget: Boolean = false
    ): Result<File> = runCatching {
        val trimmed = rawPath.trim()
        require(trimmed.isNotEmpty()) { "安全拦截：路径不能为空" }
        require(trimmed.none { it.code < 32 || it == '\u0000' }) { "安全拦截：路径包含非法控制字符" }

        val slashNorm = trimmed.replace('\\', '/')
        val rawSegments = slashNorm.split('/').filter { it.isNotEmpty() }
        require(rawSegments.isNotEmpty()) { "安全拦截：禁止操作根目录" }
        require(rawSegments.none { it == "." || it == ".." }) { "安全拦截：路径不允许包含 . 或 .. 跳转" }

        val target = if (allowedRoots == null) {
            val validated = validateGameSoundPath(trimmed).getOrThrow()
            File(validated)
        } else {
            val f = File(trimmed)
            require(f.isAbsolute) { "安全拦截：特权路径必须为绝对路径" }
            f
        }

        val effectiveRoots = allowedRoots ?: DEFAULT_PRIVILEGED_ROOTS
        val canonicalRoots = effectiveRoots.mapNotNull { root ->
            val r = File(root)
            runCatching { r.canonicalPath }.getOrNull()?.trimEnd('/', '\\')
        }.distinct()
        val rawRoots = effectiveRoots.map { it.trimEnd('/', '\\') }.distinct()

        val caseInsensitive = allowedRoots == null || File.separatorChar == '\\'

        fun isInsideAnyRoot(path: String, roots: List<String>): Boolean {
            val normPath = path.replace('\\', '/').trimEnd('/')
            return roots.any { root ->
                val normRoot = root.replace('\\', '/').trimEnd('/')
                normPath.equals(normRoot, ignoreCase = caseInsensitive) ||
                    normPath.startsWith("$normRoot/", ignoreCase = caseInsensitive)
            }
        }

        if (rejectSymlinkTarget) {
            val isLink = runCatching { Files.isSymbolicLink(target.toPath()) }.getOrDefault(false)
            require(!isLink) { "安全拦截：禁止对符号链接执行写入或删除操作 ($rawPath)" }
        }

        // Walk up to the deepest existing ancestor and verify its canonical path stays inside allowed roots.
        var existing: File? = target
        while (existing != null && !existing.exists()) {
            existing = existing.parentFile
        }

        if (existing != null) {
            val canonicalExisting = existing.canonicalPath
            val allowedByCanonical = isInsideAnyRoot(canonicalExisting, canonicalRoots) ||
                isInsideAnyRoot(canonicalExisting, rawRoots)
            require(allowedByCanonical) {
                "安全拦截：路径规范化后越界或存在符号链接逃逸 ($rawPath -> $canonicalExisting)"
            }
        } else {
            val allowedByRaw = isInsideAnyRoot(target.absolutePath, rawRoots) ||
                isInsideAnyRoot(target.absolutePath, canonicalRoots)
            require(allowedByRaw) {
                "安全拦截：路径不在允许的游戏数据目录范围内 ($rawPath)"
            }
        }

        // If target itself exists, verify its own canonicalPath is also contained.
        if (target.exists()) {
            val canonicalTarget = target.canonicalPath
            val contained = isInsideAnyRoot(canonicalTarget, canonicalRoots) ||
                isInsideAnyRoot(canonicalTarget, rawRoots)
            require(contained) {
                "安全拦截：目标文件规范化路径越界或指向外部符号链接 ($rawPath -> $canonicalTarget)"
            }
        }

        target
    }

    /**
     * Extracts a normalized /storage/emulated/0/... path from a SAF tree URI when it points to primary storage.
     */
    fun extractPrimaryPathFromSafUri(uriString: String): String? {
        val treePart = uriString.substringAfter("/tree/", missingDelimiterValue = "")
            .substringBefore("/document/")
            .substringBefore("?")
            .ifBlank { return null }
        val decoded = runCatching { URLDecoder.decode(treePart, "UTF-8") }.getOrDefault(treePart)
        if (!decoded.startsWith("primary:", ignoreCase = true)) return null
        val sub = decoded.substringAfter(":").trim('/')
        return if (sub.isEmpty()) "/storage/emulated/0" else "/storage/emulated/0/$sub"
    }

    /**
     * Validates a SAF tree directory before accepting or writing to it.
     */
    fun validateSafDirectory(
        uriString: String,
        docName: String?,
        topLevelChildNames: List<String>,
        expectedPackageName: String
    ): Result<Unit> = runCatching {
        val primaryPath = extractPrimaryPathFromSafUri(uriString)
        if (primaryPath != null) {
            validateGameSoundPath(primaryPath).getOrThrow()
        }

        val hasBank = topLevelChildNames.any { isVoicePackAudioFile(it) }
        if (hasBank) return@runCatching

        val label = docName?.takeIf { it.isNotBlank() } ?: primaryPath ?: "所选目录"
        val lowerPath = (primaryPath ?: uriString).lowercase()
        val lowerName = docName.orEmpty().lowercase()
        val looksLikeSoundDir = lowerName == "sound" ||
            lowerPath.endsWith("/sound") ||
            (expectedPackageName.isNotBlank() && lowerPath.contains(expectedPackageName.lowercase()))

        if (topLevelChildNames.isNotEmpty()) {
            // Even inside a named directory, warn/block if it has files/folders but zero .bank/.fsb
            // Allow if it looks like a sound folder that only contains language/mod subfolders (e.g. "mod")
            val hasSubdirSoundHint = looksLikeSoundDir && topLevelChildNames.all { !it.contains('.') }
            if (!hasSubdirSoundHint) {
                error(
                    "疑似选错目录：「$label」内未发现任何 .bank / .fsb 游戏音频文件（检测到 ${topLevelChildNames.size} 个其他项目）。请选择游戏的 Android/data/$expectedPackageName/files/sound 目录"
                )
            }
        } else if (!looksLikeSoundDir) {
            error(
                "疑似选错目录：「$label」为空且名称不是 sound 目录，请选择游戏的 Android/data/$expectedPackageName/files/sound 目录"
            )
        }
    }

    /**
     * Pre-write safety check before backing up originals or applying a voice pack into targetDir.
     */
    fun validateTargetSoundDirBeforeWrite(
        targetDir: String,
        existingEntries: List<GameFileEntry>
    ): Result<Unit> = runCatching {
        val normalized = validateGameSoundPath(targetDir).getOrThrow()
        val fileEntries = existingEntries.filter { !it.isDirectory }
        if (fileEntries.isEmpty()) return@runCatching

        val hasAudioBank = fileEntries.any { isVoicePackAudioFile(it.name) }
        if (!hasAudioBank) {
            error(
                "安全拦截：目标目录「$normalized」中未检测到任何 .bank / .fsb 游戏音频文件（发现 ${fileEntries.size} 个其他文件），疑似选错目录，已阻止备份与写入"
            )
        }
    }

    fun checkImportFileQuota(
        currentFileCount: Int,
        currentTotalBytes: Long,
        nextFileBytes: Long,
        fileName: String
    ): Result<Unit> = runCatching {
        require(currentFileCount < MAX_IMPORT_FILES) {
            "安全熔断：单次导入文件数超过上限（最多 $MAX_IMPORT_FILES 个），请确认没有误选整个系统或下载目录"
        }
        if (nextFileBytes > 0L) {
            require(nextFileBytes <= MAX_SINGLE_FILE_BYTES) {
                "安全熔断：文件「$fileName」体积超过单文件上限（${formatByteLimit(MAX_SINGLE_FILE_BYTES)}），已停止导入"
            }
            require(currentTotalBytes + nextFileBytes <= MAX_IMPORT_TOTAL_BYTES) {
                "安全熔断：单次导入总大小超过上限（${formatByteLimit(MAX_IMPORT_TOTAL_BYTES)}），请确认没有误选大目录"
            }
        }
    }
}
