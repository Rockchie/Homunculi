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
        val consoleLogs: MutableList<String>,
        val reloadNonce: Int,
    )

    private val _sessions = MutableStateFlow<Map<String, PreviewSession>>(emptyMap())
    val sessions: StateFlow<Map<String, PreviewSession>> = _sessions

    suspend fun startPreview(projectId: String, folderUri: String): Result<String> = runCatching {
        stopPreview(projectId)
        val mirror = File(context.filesDir, "preview/$projectId").apply {
            deleteRecursively()
            mkdirs()
        }
        syncDirectory(Uri.parse(folderUri), "", mirror)

        val server = LocalWebServer(mirror)
        server.start()
        val url = server.urlFor("/")
        val session = PreviewSession(
            projectId = projectId, mirrorDir = mirror, server = server,
            url = url, consoleLogs = mutableListOf(), reloadNonce = 0,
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
        _sessions.value = _sessions.value + (projectId to session.copy(reloadNonce = session.reloadNonce + 1))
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
                safBroker.readFile(uri, childRelative)?.let { childFile.writeBytes(it) }
            }
        }
    }
}
