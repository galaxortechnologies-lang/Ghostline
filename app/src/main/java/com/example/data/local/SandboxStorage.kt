package com.example.data.local

import android.content.Context
import java.io.File

/**
 * Organized app-private storage sandbox inside Android's internal filesDir.
 * Requires zero runtime storage permissions.
 *
 * Logical layout:
 * GHOSTLINE/
 *   - database/
 *   - messages/
 *   - attachments/
 *   - profile/
 *   - stories/
 *   - wallpapers/
 *   - backups/
 *   - security/
 *   - cache/
 */
class SandboxStorage(private val context: Context) {

    val rootDir: File by lazy {
        File(context.filesDir, "ghostline").also { it.mkdirs() }
    }

    val subdirs: List<String> = listOf(
        "database", "messages", "attachments", "profile",
        "stories", "wallpapers", "backups", "security", "cache"
    )

    data class StorageBreakdown(
        val folderName: String,
        val bytes: Long,
        val fileCount: Int
    )

    fun ensureDirectories() {
        subdirs.forEach { name ->
            File(rootDir, name).mkdirs()
        }
    }

    fun folder(name: String): File = File(rootDir, name).also { it.mkdirs() }

    fun writeSealedFile(folderName: String, fileName: String, content: String) {
        val target = File(folder(folderName), fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        target.writeText(content, Charsets.UTF_8)
    }

    fun readSealedFile(folderName: String, fileName: String): String? {
        val target = File(folder(folderName), fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        return if (target.exists()) target.readText(Charsets.UTF_8) else null
    }

    fun deleteSealedFile(folderName: String, fileName: String) {
        val target = File(folder(folderName), fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        if (target.exists()) target.delete()
    }

    fun storageUsage(): List<StorageBreakdown> {
        ensureDirectories()
        val list = subdirs.map { name ->
            val dir = File(rootDir, name)
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            StorageBreakdown(
                folderName = name,
                bytes = files.sumOf { it.length() },
                fileCount = files.size
            )
        }.toMutableList()

        val dbFile = context.getDatabasePath("ghostline_local.db")
        val dbBytes = if (dbFile.exists()) dbFile.length() else 0L
        val idx = list.indexOfFirst { it.folderName == "database" }
        if (idx >= 0) {
            list[idx] = list[idx].copy(bytes = list[idx].bytes + dbBytes, fileCount = list[idx].fileCount + if (dbBytes > 0) 1 else 0)
        }
        return list
    }

    fun clearCache(): Long {
        val cacheDir = folder("cache")
        var freed = 0L
        cacheDir.walkTopDown().filter { it.isFile }.forEach { file ->
            freed += file.length()
            file.delete()
        }
        context.cacheDir?.walkTopDown()?.filter { it.isFile }?.forEach { file ->
            freed += file.length()
            file.delete()
        }
        return freed
    }

    fun totalBytes(): Long = storageUsage().sumOf { it.bytes }
}
