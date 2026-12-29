package com.aisandbox.preview

import android.content.Context
import android.net.Uri
import com.aisandbox.fs.SafBroker
import com.aisandbox.server.LocalWebServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

class PreviewManager(
    private val context: Context,
    private val safBroker: SafBroker,
) {
    data class PreviewSession(
        val projectId: String,
        val mirrorDir: File,
        val server: LocalWebServer,
        val url: String,
        val entryPath: String,
        val consoleLogs: MutableList<String>,
        val reloadNonce: Int,
    )

    private val _sessions = MutableStateFlow<Map<String, PreviewSession>>(emptyMap())
    val sessions: StateFlow<Map<String, PreviewSession>> = _sessions

    suspend fun startPreview(
        projectId: String,
        folderUri: String,
        entry: String? = null,
    ): Result<String> = runCatching {
        stopPreview(projectId)
        val mirror = File(context.filesDir, "preview/$projectId").apply {
            deleteRecursively()
            mkdirs()
        }
        syncDirectory(Uri.parse(folderUri), "", mirror)

        val server = LocalWebServer(mirror)
        server.start()
        val resolved = entry?.trim('/') ?: detectEntry(mirror)
        val url = if (resolved.isNullOrEmpty()) server.urlFor("/") else server.urlFor("/$resolved")
        val session = PreviewSession(
            projectId = projectId,
            mirrorDir = mirror,
            server = server,
            url = url,
            entryPath = resolved ?: "",
            consoleLogs = mutableListOf(),
            reloadNonce = 0,
        )
        _sessions.value = _sessions.value + (projectId to session)
        url
    }

    fun stopPreview(projectId: String) {
        val session = _sessions.value[projectId] ?: return
        session.server.stop()
        _sessions.value = _sessions.value - projectId
    }

    suspend fun refreshPreview(projectId: String, folderUri: String): Boolean {
        val session = _sessions.value[projectId] ?: return false
        session.mirrorDir.deleteRecursively()
        session.mirrorDir.mkdirs()
        syncDirectory(Uri.parse(folderUri), "", session.mirrorDir)
        val entryPath = if (session.entryPath.isNotEmpty() && File(session.mirrorDir, session.entryPath).exists()) {
            session.entryPath
        } else {
            detectEntry(session.mirrorDir) ?: ""
        }
        val newUrl = if (entryPath.isEmpty()) session.server.urlFor("/") else session.server.urlFor("/$entryPath")
        _sessions.value = _sessions.value + (
            projectId to session.copy(
                url = newUrl,
                entryPath = entryPath,
                reloadNonce = session.reloadNonce + 1,
            )
        )
        return true
    }

    fun setEntry(projectId: String, path: String): Boolean {
        val session = _sessions.value[projectId] ?: return false
        val normalized = path.trim().trimStart('/')
        val target = if (normalized.isEmpty()) null else File(session.mirrorDir, normalized)
        if (target != null && (!target.exists() || !target.isFile)) return false
        val newUrl = if (normalized.isEmpty()) session.server.urlFor("/") else session.server.urlFor("/$normalized")
        _sessions.value = _sessions.value + (
            projectId to session.copy(
                url = newUrl,
                entryPath = normalized,
                reloadNonce = session.reloadNonce + 1,
            )
        )
        return true
    }

    fun appendConsoleLog(projectId: String, line: String) {
        val session = _sessions.value[projectId] ?: return
        synchronized(session.consoleLogs) {
            session.consoleLogs.add(line)
            if (session.consoleLogs.size > 500) session.consoleLogs.removeAt(0)
        }
    }

    fun getConsoleLogs(projectId: String, clear: Boolean): List<String> {
        val session = _sessions.value[projectId] ?: return emptyList()
        return synchronized(session.consoleLogs) {
            val copy = session.consoleLogs.toList()
            if (clear) session.consoleLogs.clear()
            copy
        }
    }

    private suspend fun syncDirectory(uri: Uri, relativePath: String, targetDir: File) {
        val entries = safBroker.listFiles(uri, relativePath)
        for (entry in entries) {
            val isDir = entry.endsWith("/")
            val name = entry.trimEnd('/')
            val childRelative = if (relativePath.isEmpty()) name else "$relativePath/$name"
            val childFile = File(targetDir, name)
            if (isDir) {
                childFile.mkdirs()
                syncDirectory(uri, childRelative, childFile)
            } else {
                safBroker.readFile(uri, childRelative, maxBytes = 50 * 1024 * 1024)?.let {
                    childFile.writeBytes(it)
                }
            }
        }
    }

    private fun detectEntry(mirror: File): String? {
        val preferred = listOf(
            "index.html",
            "dist/index.html",
            "build/index.html",
            "public/index.html",
            "www/index.html",
            "app/index.html",
            "site/index.html",
        )
        for (p in preferred) {
            val f = File(mirror, p)
            if (f.exists() && f.isFile) return p
        }
        return findFirstIndex(mirror, "", 0)
    }

    private fun findFirstIndex(dir: File, rel: String, depth: Int): String? {
        if (depth > 4) return null
        val children = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: return null
        for (child in children) {
            if (!child.isDirectory) {
                if (child.name.equals("index.html", ignoreCase = true)) {
                    return if (rel.isEmpty()) child.name else "$rel/${child.name}"
                }
            }
        }
        for (child in children) {
            if (child.isDirectory && !shouldSkipDir(child.name)) {
                val nextRel = if (rel.isEmpty()) child.name else "$rel/${child.name}"
                val found = findFirstIndex(child, nextRel, depth + 1)
                if (found != null) return found
            }
        }
        return null
    }

    private fun shouldSkipDir(name: String): Boolean {
        val n = name.lowercase()
        return n == "node_modules" || n == ".git" || n == ".idea" || n == "__macosx"
    }
}
