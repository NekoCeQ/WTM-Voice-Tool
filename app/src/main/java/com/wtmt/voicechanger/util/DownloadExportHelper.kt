package com.wtmt.voicechanger.util

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object DownloadExportHelper {

    private const val SUBDIR_NAME = "WTMVoiceTool"
    private val ILLEGAL_NAME_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

    fun sanitizeDownloadFileName(rawName: String, fallbackBase: String = "wtlive_sound"): String {
        val cleaned = rawName.trim().replace(ILLEGAL_NAME_CHARS, "_").trim('.', ' ')
        return cleaned.ifBlank { "$fallbackBase.zip" }
    }

    private fun guessMimeType(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "zip" -> "application/zip"
            "rar" -> "application/x-rar-compressed"
            "7z" -> "application/x-7z-compressed"
            else -> "application/octet-stream"
        }
    }

    private fun uniqueTargetFile(dir: File, desiredName: String): File {
        var candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val dot = desiredName.lastIndexOf('.')
        val base = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    suspend fun saveFileToPublicDownloads(
        context: Context,
        sourceFile: File,
        displayName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.length() > 0L) { "待保存的临时文件不存在或为空" }
            val safeName = sanitizeDownloadFileName(displayName, sourceFile.nameWithoutExtension)
            val mimeType = guessMimeType(safeName)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$SUBDIR_NAME"
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法在系统下载目录创建文件记录")
                try {
                    val outStream = resolver.openOutputStream(itemUri)
                        ?: error("无法打开系统下载目录写入流")
                    outStream.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                            }
                            out.flush()
                        }
                    }
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(itemUri, doneValues, null, null)
                    val savedName = runCatching {
                        resolver.query(itemUri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) c.getString(0) else null
                        }
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: safeName
                    "Download/$SUBDIR_NAME/$savedName"
                } catch (t: Throwable) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw t
                }
            } else {
                @Suppress("DEPRECATION")
                val publicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(publicRoot, SUBDIR_NAME)
                val usableDir = runCatching {
                    if (targetDir.exists() || targetDir.mkdirs()) {
                        if (targetDir.canWrite()) targetDir else null
                    } else null
                }.getOrNull() ?: File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                    SUBDIR_NAME
                ).apply { mkdirs() }

                val dest = uniqueTargetFile(usableDir, safeName)
                try {
                    FileInputStream(sourceFile).use { input ->
                        FileOutputStream(dest).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                            }
                            out.flush()
                        }
                    }
                    val isPublic = usableDir.absolutePath.startsWith(publicRoot.absolutePath)
                    if (isPublic) {
                        "Download/$SUBDIR_NAME/${dest.name}"
                    } else {
                        dest.absolutePath
                    }
                } catch (t: Throwable) {
                    runCatching { if (dest.exists()) dest.delete() }
                    throw t
                }
            }
        }
    }
}
