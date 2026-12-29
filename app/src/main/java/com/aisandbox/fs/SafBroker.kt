package com.aisandbox.fs

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class FileEntry(
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val relativePath: String,
    val lastModified: Long,
)

class SafBroker(private val context: Context) {
    private val prefs = context.getSharedPreferences("saf_grants", Context.MODE_PRIVATE)

    private fun normalize(relativePath: String): String {
        val p = relativePath.trim().trim('/').trim('.')
        return if (p.isEmpty() || p == ".") "" else relativePath.trim().trim('/')
    }

    fun persistGrant(treeUri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        prefs.edit().putString(treeUri.toString(), treeUri.toString()).apply()
    }

    fun revokeGrant(treeUri: Uri) {
        context.contentResolver.releasePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        prefs.edit().remove(treeUri.toString()).apply()
    }

    suspend fun listFiles(treeUri: Uri, relativePath: String = ""): List<String> =
        withContext(Dispatchers.IO) {
            val dir = resolve(treeUri, normalize(relativePath)) ?: return@withContext emptyList()
            dir.listFiles().mapNotNull { f ->
                val name = f.name ?: return@mapNotNull null
                name + if (f.isDirectory) "/" else ""
            }
        }

    suspend fun listFilesDetailed(treeUri: Uri, relativePath: String = ""): List<FileEntry> =
        withContext(Dispatchers.IO) {
            val base = normalize(relativePath)
            val dir = resolve(treeUri, base) ?: return@withContext emptyList()
            dir.listFiles().mapNotNull { f ->
                val name = f.name ?: return@mapNotNull null
                val child = if (base.isEmpty()) name else "$base/$name"
                FileEntry(
                    name = name,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isFile) f.length() else 0L,
                    relativePath = child,
                    lastModified = f.lastModified(),
                )
            }
        }

    suspend fun readFile(
        treeUri: Uri,
        relativePath: String,
        maxBytes: Int = 4 * 1024 * 1024,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val file = resolve(treeUri, normalize(relativePath)) ?: return@withContext null
        if (!file.isFile) return@withContext null
        val declared = file.length()
        if (declared > maxBytes) return@withContext null
        val input = context.contentResolver.openInputStream(file.uri) ?: return@withContext null
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) return@withContext null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }

    suspend fun exportFile(sourceUri: Uri, relativePath: String, destUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val bytes = readFile(sourceUri, relativePath, maxBytes = 100 * 1024 * 1024) ?: return@withContext false
            try {
                context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                    out.write(bytes)
                }
                true
            } catch (_: Throwable) {
                false
            }
        }

    suspend fun writeFile(treeUri: Uri, relativePath: String, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            val (parent, name) = resolveParentAndName(treeUri, normalize(relativePath))
                ?: return@withContext false
            val existing = parent.findFile(name)
            val target = existing ?: parent.createFile("application/octet-stream", name)
            target?.let {
                context.contentResolver.openOutputStream(it.uri, "wt")?.use { out ->
                    out.write(bytes)
                }
                true
            } ?: false
        }

    suspend fun deleteFile(treeUri: Uri, relativePath: String): Boolean =
        withContext(Dispatchers.IO) {
            resolve(treeUri, normalize(relativePath))?.delete() ?: false
        }

    suspend fun ensureDirectory(treeUri: Uri, relativePath: String): Boolean =
        withContext(Dispatchers.IO) {
            ensureDirectorySync(treeUri, normalize(relativePath))
        }

    private fun resolve(treeUri: Uri, relativePath: String): DocumentFile? {
        var current = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        val p = normalize(relativePath)
        if (p.isEmpty()) return current
        p.split('/').filter { it.isNotEmpty() }.forEach { segment ->
            if (segment == "..") return null
            current = current.findFile(segment) ?: return null
        }
        return current
    }

    private fun resolveParentAndName(treeUri: Uri, relativePath: String): Pair<DocumentFile, String>? {
        val parts = normalize(relativePath).split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        val name = parts.last()
        val parentPath = parts.dropLast(1).joinToString("/")
        if (parentPath.isNotEmpty() && !ensureDirectorySync(treeUri, parentPath)) return null
        val parent = resolve(treeUri, parentPath) ?: return null
        return parent to name
    }

    private fun ensureDirectorySync(treeUri: Uri, relativePath: String): Boolean {
        var current = DocumentFile.fromTreeUri(context, treeUri) ?: return false
        val p = normalize(relativePath)
        if (p.isEmpty()) return true
        p.split('/').filter { it.isNotEmpty() }.forEach { segment ->
            val next = current.findFile(segment) ?: current.createDirectory(segment)
            if (next == null || !next.isDirectory) return false
            current = next
        }
        return true
    }
}
