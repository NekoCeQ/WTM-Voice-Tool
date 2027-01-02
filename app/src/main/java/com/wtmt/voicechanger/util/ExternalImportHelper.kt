package com.wtmt.voicechanger.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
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
            "file" -> {
                val rawPath = uri.path ?: return false
                val canonical = runCatching { File(rawPath).canonicalPath }.getOrNull()
                    ?: return false
                val appDataDirs = listOfNotNull(
                    runCatching { context.dataDir?.canonicalPath }.getOrNull(),
                    runCatching { context.filesDir?.canonicalPath }.getOrNull(),
                    runCatching { context.cacheDir?.canonicalPath }.getOrNull(),
                    runCatching { context.externalCacheDir?.canonicalPath }.getOrNull()
                )
                isSafeFilePathForExternalImport(canonical, appDataDirs)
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
