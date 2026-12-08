package com.wtmt.voicechanger.storage

import kotlinx.serialization.Serializable
import java.io.File

@Serializable
enum class AccessMode(val displayName: String, val shortLabel: String) {
    AUTO("自动选择", "自动"), // Legacy config compatibility only; migrated to explicit mode
    ROOT("Root 权限 (libsu)", "Root"),
    SHIZUKU("Shizuku 免 Root", "Shizuku"),
    WIRELESS_ADB("内置无线 ADB（离线保活）", "无线 ADB"),
    SAF("SAF 目录授权", "SAF");

    companion object {
        val selectableModes: List<AccessMode> = listOf(ROOT, SHIZUKU, WIRELESS_ADB, SAF)
    }
}

enum class ProviderState {
    READY,
    PERMISSION_REQUIRED,
    NOT_RUNNING,
    NOT_INSTALLED,
    UNAVAILABLE
}

data class ProviderStatus(
    val mode: AccessMode,
    val state: ProviderState,
    val message: String
) {
    val isReady: Boolean get() = state == ProviderState.READY
}

data class GameFileEntry(
    val relativePath: String,
    val absolutePath: String,
    val name: String,
    val size: Long,
    val lastModified: Long,
    val isDirectory: Boolean
)

interface StorageProvider {
    val mode: AccessMode
    suspend fun checkAvailability(targetDir: String): ProviderStatus
    suspend fun exists(path: String): Boolean
    suspend fun listFiles(dirPath: String, recursive: Boolean = true): Result<List<GameFileEntry>>
    suspend fun copyToGame(localSource: File, gameDestPath: String): Result<Unit>
    suspend fun copyFromGame(gameSourcePath: String, localDest: File): Result<Unit>
    suspend fun deleteGameFile(gamePath: String): Result<Unit>
    suspend fun ensureDirectory(dirPath: String): Result<Unit>
    suspend fun computeSha256(gamePath: String): Result<String>
    suspend fun isProcessRunning(packageName: String): Boolean? = null
}
