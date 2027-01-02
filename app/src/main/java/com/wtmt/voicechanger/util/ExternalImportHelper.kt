package com.wtmt.voicechanger.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object ExternalImportHelper {

    private val FORBIDDEN_SYSTEM_PREFIXES = listOf(
        "/proc",
        "/sys",
        "/dev",
        "/data/data",
        "/data/user",
        "/data/user_de"
    )

    fun isSafeFilePathForExternalImport(
        canonicalFilePath: String,
        appDataDirs: Collection<String>
    ): Boolean {
        val normalized = normalizePath(canonicalFilePath)
        if (normalized.isBlank()) return false

        for (prefix in FORBIDDEN_SYSTEM_PREFIXES) {
            if (isPathUnderPrefix(normalized, prefix)) return false
        }

        for (dir in appDataDirs) {
            val normalizedDir = normalizePath(dir)
            if (normalizedDir.isNotBlank() && isPathUnderPrefix(normalized, normalizedDir)) {
                return false
            }
        }
        return true
    }

    fun validateExternalImportUri(context: Context, uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        return when (scheme) {
            "content" -> {
                val authority = uri.authority ?: return true
                authority != "${context.packageName}.fileprovider" &&
                    authority != "${context.packageName}.shizuku"
            }
            else -> false
        }
    }

    fun extractImportUriFromIntent(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            else -> null
        }
    }

    fun consumeImportIntentExtras(intent: Intent?) {
        if (intent == null) return
        intent.data = null
        intent.clipData = null
        intent.removeExtra(Intent.EXTRA_STREAM)
        intent.action = null
    }

    private fun normalizePath(path: String): String {
        val replaced = path.trim().replace('\\', '/')
        if (replaced.isEmpty()) return ""
        return if (replaced.length > 1) replaced.trimEnd('/') else replaced
    }

    private fun isPathUnderPrefix(path: String, prefix: String): Boolean {
        return path == prefix || path.startsWith("$prefix/")
    }
}

@Serializable
data class PersistedExternalImport(
    val stagedFileName: String,
    val displayName: String? = null,
    val fileSizeBytes: Long = 0L,
    val createdAtMs: Long = 0L
)

object PendingExternalImportStore {
    const val DIR_NAME = "pending_external_import"
    const val MANIFEST_FILE_NAME = "manifest.json"
    private const val MANIFEST_TMP_NAME = "manifest.json.tmp"
    const val EXPIRATION_MS = 24L * 60L * 60L * 1000L

    private val storeLock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun getDir(baseDir: File): File = File(baseDir, DIR_NAME)

    fun isValidSingleSegmentFileName(fileName: String): Boolean {
        if (fileName.isBlank()) return false
        if (fileName.contains('/') || fileName.contains('\\')) return false
        if (fileName.contains("..")) return false
        if (fileName.indexOf('\u0000') >= 0) return false
        return true
    }

    fun resolveSafeFile(baseDir: File, fileName: String): File? {
        if (!isValidSingleSegmentFileName(fileName)) return null
        val dir = getDir(baseDir)
        val dirCanonical = runCatching { dir.canonicalPath }.getOrNull() ?: return null
        val target = File(dir, fileName)
        val targetCanonical = runCatching { target.canonicalPath }.getOrNull() ?: return null
        val prefix = if (dirCanonical.endsWith(File.separator)) dirCanonical else dirCanonical + File.separator
        if (!targetCanonical.startsWith(prefix)) return null
        return target
    }

    fun saveManifest(baseDir: File, entry: PersistedExternalImport): Boolean = synchronized(storeLock) {
        if (!isValidSingleSegmentFileName(entry.stagedFileName)) return@synchronized false
        val dir = getDir(baseDir)
        if (!dir.exists() && !dir.mkdirs()) return@synchronized false
        val encoded = runCatching { json.encodeToString(entry) }.getOrNull() ?: return@synchronized false
        val tmpFile = File(dir, MANIFEST_TMP_NAME)
        val manifestFile = File(dir, MANIFEST_FILE_NAME)
        val written = runCatching {
            tmpFile.writeText(encoded, Charsets.UTF_8)
            if (tmpFile.renameTo(manifestFile)) {
                true
            } else {
                manifestFile.writeText(encoded, Charsets.UTF_8)
                tmpFile.delete()
                true
            }
        }.getOrDefault(false)
        if (!written) {
            runCatching { tmpFile.delete() }
            return@synchronized false
        }
        dir.listFiles()?.forEach { file ->
            if (file.isFile &&
                file.name.startsWith("ext_") &&
                file.name.endsWith(".bin") &&
                file.name != entry.stagedFileName
            ) {
                runCatching { file.delete() }
            }
        }
        true
    }

    fun loadValid(
        baseDir: File,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<PersistedExternalImport, File>? = synchronized(storeLock) {
        val dir = getDir(baseDir)
        if (!dir.exists()) return@synchronized null
        val manifestFile = File(dir, MANIFEST_FILE_NAME)
        if (!manifestFile.exists() || !manifestFile.isFile) {
            cleanupExpiredLooseFiles(dir, nowMs)
            return@synchronized null
        }
        val entry = runCatching {
            json.decodeFromString<PersistedExternalImport>(manifestFile.readText(Charsets.UTF_8))
        }.getOrNull()
        if (entry == null) {
            clearUnlocked(baseDir)
            return@synchronized null
        }
        if (entry.createdAtMs <= 0L || nowMs - entry.createdAtMs > EXPIRATION_MS) {
            clearUnlocked(baseDir)
            return@synchronized null
        }
        val stagedFile = resolveSafeFile(baseDir, entry.stagedFileName)
        if (stagedFile == null || !stagedFile.exists() || !stagedFile.isFile || stagedFile.length() <= 0L) {
            clearUnlocked(baseDir)
            return@synchronized null
        }
        entry to stagedFile
    }

    fun clearManifestOnly(baseDir: File) = synchronized(storeLock) {
        val dir = getDir(baseDir)
        if (!dir.exists()) return@synchronized
        runCatching { File(dir, MANIFEST_FILE_NAME).delete() }
        runCatching { File(dir, MANIFEST_TMP_NAME).delete() }
    }

    fun clear(baseDir: File) = synchronized(storeLock) {
        clearUnlocked(baseDir)
    }

    private fun clearUnlocked(baseDir: File) {
        val dir = getDir(baseDir)
        if (!dir.exists()) return
        val manifestFile = File(dir, MANIFEST_FILE_NAME)
        if (manifestFile.exists()) {
            val entry = runCatching {
                json.decodeFromString<PersistedExternalImport>(manifestFile.readText(Charsets.UTF_8))
            }.getOrNull()
            if (entry != null) {
                resolveSafeFile(baseDir, entry.stagedFileName)?.let { runCatching { it.delete() } }
            }
        }
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                runCatching { file.delete() }
            }
        }
    }

    private fun cleanupExpiredLooseFiles(dir: File, nowMs: Long) {
        val cutoff = nowMs - EXPIRATION_MS
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }
}
