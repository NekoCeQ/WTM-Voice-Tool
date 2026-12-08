package com.wtmt.voicechanger.shizuku

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.system.exitProcess

@Keep
class ShizukuFileService : IFileService.Stub {

    @Keep
    constructor() : super()

    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : super()

    override fun destroy() {
        exitProcess(0)
    }

    override fun exists(path: String): Boolean {
        return try {
            File(path).exists()
        } catch (_: Throwable) {
            false
        }
    }

    override fun isDirectory(path: String): Boolean {
        return try {
            File(path).isDirectory
        } catch (_: Throwable) {
            false
        }
    }

    override fun mkdirs(path: String): Boolean {
        return try {
            val f = File(path)
            f.exists() && f.isDirectory || f.mkdirs()
        } catch (_: Throwable) {
            false
        }
    }

    override fun listFilesJson(dirPath: String, recursive: Boolean): String {
        val array = JSONArray()
        try {
            val root = File(dirPath)
            if (!root.exists() || !root.isDirectory) return array.toString()
            val rootPrefix = root.absolutePath.trimEnd('/') + "/"

            fun walk(dir: File) {
                val children = dir.listFiles() ?: return
                for (child in children) {
                    val abs = child.absolutePath
                    val rel = if (abs.startsWith(rootPrefix)) {
                        abs.removePrefix(rootPrefix)
                    } else {
                        child.name
                    }
                    val obj = JSONObject()
                    obj.put("relativePath", rel)
                    obj.put("absolutePath", abs)
                    obj.put("name", child.name)
                    obj.put("size", if (child.isFile) child.length() else 0L)
                    obj.put("lastModified", child.lastModified())
                    obj.put("isDirectory", child.isDirectory)
                    array.put(obj)
                    if (recursive && child.isDirectory) {
                        walk(child)
                    }
                }
            }
            walk(root)
        } catch (_: Throwable) {
            // Return whatever was collected
        }
        return array.toString()
    }

    override fun copyFromFd(srcFd: ParcelFileDescriptor?, destPath: String): Boolean {
        if (srcFd == null) return false
        return try {
            val dest = File(destPath)
            dest.parentFile?.let { parent ->
                if (!parent.exists()) parent.mkdirs()
            }
            val tmpFile = File(dest.parentFile, ".tmp_wtmt_${System.nanoTime()}_${dest.name}")
            srcFd.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.fd.sync()
                    }
                }
            }
            tmpFile.setReadable(true, false)
            if (dest.exists()) {
                dest.delete()
            }
            if (!tmpFile.renameTo(dest)) {
                // Fallback direct copy if rename across mount boundary fails
                FileInputStream(tmpFile).use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output, 64 * 1024)
                        output.fd.sync()
                    }
                }
                tmpFile.delete()
            }
            dest.setReadable(true, false)
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun copyToFd(srcPath: String, destFd: ParcelFileDescriptor?): Boolean {
        if (destFd == null) return false
        return try {
            val src = File(srcPath)
            if (!src.exists() || !src.isFile) return false
            destFd.use { pfd ->
                FileInputStream(src).use { input ->
                    FileOutputStream(pfd.fileDescriptor).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.fd.sync()
                    }
                }
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun deletePath(path: String): Boolean {
        return try {
            val f = File(path)
            if (!f.exists()) return true
            if (f.isDirectory) f.deleteRecursively() else f.delete()
        } catch (_: Throwable) {
            false
        }
    }

    override fun sha256(path: String): String {
        return try {
            val f = File(path)
            if (!f.exists() || !f.isFile) return ""
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(f).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Throwable) {
            ""
        }
    }

    override fun fileSize(path: String): Long {
        return try {
            val f = File(path)
            if (f.exists() && f.isFile) f.length() else -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    override fun isProcessRunning(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return try {
            val proc = ProcessBuilder("pidof", packageName).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            val code = proc.waitFor()
            if (code == 0 && out.isNotBlank()) return true

            val psProc = ProcessBuilder("ps", "-A").redirectErrorStream(true).start()
            val psOut = psProc.inputStream.bufferedReader().readText()
            psProc.waitFor()
            psOut.lineSequence().any { line ->
                line.trim().endsWith(" $packageName") || line.contains("\t$packageName")
            }
        } catch (_: Throwable) {
            false
        }
    }
}
