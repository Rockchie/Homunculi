#!/usr/bin/env bash
set -euo pipefail

mkdir -p app/src/main/java/com/aisandbox/{fs,server,preview,tools/builtin}

cat > app/src/main/java/com/aisandbox/fs/SafBroker.kt <<'EOF'
package com.aisandbox.fs

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SafBroker(private val context: Context) {
    private val prefs = context.getSharedPreferences("saf_grants", Context.MODE_PRIVATE)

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
            val dir = resolve(treeUri, relativePath) ?: return@withContext emptyList()
            dir.listFiles().map { it.name + if (it.isDirectory) "/" else "" }
        }

    suspend fun readFile(treeUri: Uri, relativePath: String): ByteArray? =
        withContext(Dispatchers.IO) {
            val file = resolve(treeUri, relativePath) ?: return@withContext null
            if (!file.isFile) return@withContext null
            context.contentResolver.openInputStream(file.uri)?.use { it.readBytes() }
        }

    suspend fun writeFile(treeUri: Uri, relativePath: String, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            val (parent, name) = resolveParentAndName(treeUri, relativePath)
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
            resolve(treeUri, relativePath)?.delete() ?: false
        }

    suspend fun ensureDirectory(treeUri: Uri, relativePath: String): Boolean =
        withContext(Dispatchers.IO) {
            ensureDirectorySync(treeUri, relativePath)
        }

    private fun resolve(treeUri: Uri, relativePath: String): DocumentFile? {
        var current = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        relativePath.split('/').filter { it.isNotEmpty() }.forEach { segment ->
            if (segment == "..") return null
            current = current.findFile(segment) ?: return null
        }
        return current
    }

    private fun resolveParentAndName(treeUri: Uri, relativePath: String): Pair<DocumentFile, String>? {
        val parts = relativePath.split('/').filter { it.isNotEmpty() }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        val name = parts.last()
        val parentPath = parts.dropLast(1).joinToString("/")
        if (parentPath.isNotEmpty() && !ensureDirectorySync(treeUri, parentPath)) return null
        val parent = resolve(treeUri, parentPath) ?: return null
        return parent to name
    }

    private fun ensureDirectorySync(treeUri: Uri, relativePath: String): Boolean {
        var current = DocumentFile.fromTreeUri(context, treeUri) ?: return false
        relativePath.split('/').filter { it.isNotEmpty() }.forEach { segment ->
            val next = current.findFile(segment) ?: current.createDirectory(segment)
            if (next == null || !next.isDirectory) return false
            current = next
        }
        return true
    }
}
EOF

cat > app/src/main/java/com/aisandbox/server/LocalWebServer.kt <<'EOF'
package com.aisandbox.server

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.net.URLDecoder

class LocalWebServer(
    private val rootDir: File,
    port: Int = 0,
) : NanoHTTPD("127.0.0.1", port) {

    fun urlFor(path: String = "/"): String =
        "http://127.0.0.1:${listeningPort}$path"

    override fun serve(session: IHTTPSession): Response {
        val rawPath = URLDecoder.decode(session.uri, "UTF-8").trimStart('/')
        val target = File(rootDir, rawPath).canonicalFile
        if (!target.path.startsWith(rootDir.canonicalPath)) {
            return newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "Forbidden")
        }
        val file = if (target.isDirectory) File(target, "index.html") else target
        if (!file.exists() || !file.isFile) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found: $rawPath")
        }
        return newChunkedResponse(Response.Status.OK, mimeTypeFor(file.name), file.inputStream())
    }

    private fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "")) {
        "html", "htm" -> "text/html"
        "js", "mjs" -> "application/javascript"
        "css" -> "text/css"
        "json" -> "application/json"
        "wasm" -> "application/wasm"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "svg" -> "image/svg+xml"
        "glb" -> "model/gltf-binary"
        "gltf" -> "model/gltf+json"
        else -> "application/octet-stream"
    }
}
EOF

cat > app/src/main/java/com/aisandbox/preview/PreviewManager.kt <<'EOF'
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
EOF

cat > app/src/main/java/com/aisandbox/tools/Tool.kt <<'EOF'
package com.aisandbox.tools

import android.net.Uri
import com.aisandbox.agent.ToolSchema
import com.aisandbox.data.ProjectMemoryRepository
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.fs.SafBroker
import com.aisandbox.preview.PreviewManager
import kotlinx.serialization.json.JsonObject

object Capability {
    const val FILES_READ = "project.files.read"
    const val FILES_WRITE = "project.files.write"
    const val FILES_DELETE = "project.files.delete"
    const val PREVIEW_CONTROL = "preview.control"
    const val PREVIEW_READ = "preview.read"
    const val PREFERENCES_WRITE = "preferences.write"
    const val MODULE_READ = "module.read"
    const val MODULE_WRITE = "module.write"
    const val NONE = "core.none"
}

interface Tool {
    val id: String
    val version: String
    val description: String
    val capability: String
    val parametersJson: String
    val approvalRequired: Boolean get() = false

    suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult

    fun toSchema() = ToolSchema(
        name = id,
        description = "$description [v$version | capability=$capability]",
        parametersJson = parametersJson,
    )
}

data class ToolContext(
    val taskId: String,
    val threadId: String,
    val projectId: String,
    val agentId: String,
    val folderUri: Uri?,
    val grantedCapabilities: Set<String>,
    val safBroker: SafBroker,
    val db: AppDatabase,
    val memory: ProjectMemoryRepository,
    val previewManager: PreviewManager,
)

sealed interface ToolResult {
    val isSuccess: Boolean

    data class Success(val content: String, val metadata: Map<String, String> = emptyMap()) : ToolResult {
        override val isSuccess = true
    }
    data class Error(val message: String, val retryable: Boolean = false) : ToolResult {
        override val isSuccess = false
    }
    data class NeedsApproval(val reason: String) : ToolResult {
        override val isSuccess = false
    }
}

fun ToolResult.asText(): String = when (this) {
    is ToolResult.Success -> content
    is ToolResult.Error -> "ERROR: $message"
    is ToolResult.NeedsApproval -> "NEEDS_APPROVAL: $reason"
}
EOF

cat > app/src/main/java/com/aisandbox/tools/ToolRegistry.kt <<'EOF'
package com.aisandbox.tools

import com.aisandbox.agent.ToolSchema

class ToolRegistry {
    private val tools = LinkedHashMap<String, Tool>()

    fun register(tool: Tool) {
        require(tool.id.contains('.')) { "Tool id must be namespaced: ${tool.id}" }
        tools[tool.id] = tool
    }

    fun unregister(id: String) { tools.remove(id) }
    fun byId(id: String): Tool? = tools[id]
    fun all(): List<Tool> = tools.values.toList()

    fun visibleTo(capabilities: Set<String>): List<Tool> =
        tools.values.filter { it.capability == Capability.NONE || it.capability in capabilities }

    fun schemasFor(capabilities: Set<String>): List<ToolSchema> =
        visibleTo(capabilities).map { it.toSchema() }
}
EOF

cat > app/src/main/java/com/aisandbox/tools/builtin/FileTools.kt <<'EOF'
package com.aisandbox.tools.builtin

import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private fun JsonObject.str(name: String): String? =
    this[name]?.jsonPrimitive?.contentOrNull

private fun JsonObject.reqStr(name: String): String =
    str(name) ?: error("missing required argument: $name")

class ListFilesTool : Tool {
    override val id = "core.list_files"
    override val version = "1.0"
    override val description = "List files and directories at a path inside the project folder."
    override val capability = Capability.FILES_READ
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = args.str("path") ?: ""
        val entries = ctx.safBroker.listFiles(uri, path)
        return ToolResult.Success(
            entries.joinToString("\n").ifEmpty { "(empty)" },
            mapOf("count" to entries.size.toString()),
        )
    }
}

class ReadFileTool : Tool {
    override val id = "core.read_file"
    override val version = "1.0"
    override val description = "Read a UTF-8 text file inside the project folder."
    override val capability = Capability.FILES_READ
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = args.reqStr("path")
        val bytes = ctx.safBroker.readFile(uri, path) ?: return ToolResult.Error("File not found: $path")
        return ToolResult.Success(String(bytes, Charsets.UTF_8))
    }
}

class WriteFileTool : Tool {
    override val id = "core.write_file"
    override val version = "1.0"
    override val description = "Create or overwrite a UTF-8 text file. Creates parent directories as needed."
    override val capability = Capability.FILES_WRITE
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"},"content":{"type":"string"}},"required":["path","content"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = args.reqStr("path")
        val content = args.reqStr("content")
        val ok = ctx.safBroker.writeFile(uri, path, content.toByteArray(Charsets.UTF_8))
        return if (ok) ToolResult.Success("wrote ${content.length} chars to $path")
        else ToolResult.Error("write failed for $path")
    }
}

class EditFileTool : Tool {
    override val id = "core.edit_file"
    override val version = "1.0"
    override val description = "Replace an exact substring in a text file. Fails if old is missing or ambiguous."
    override val capability = Capability.FILES_WRITE
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"},"old":{"type":"string"},"new":{"type":"string"}},"required":["path","old","new"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = args.reqStr("path")
        val old = args.reqStr("old")
        val new = args.reqStr("new")
        val current = String(ctx.safBroker.readFile(uri, path) ?: return ToolResult.Error("File not found: $path"), Charsets.UTF_8)
        val occurrences = Regex(Regex.escape(old)).findAll(current).count()
        return when (occurrences) {
            0 -> ToolResult.Error("old string not found in $path")
            1 -> {
                val updated = current.replaceFirst(old, new)
                if (ctx.safBroker.writeFile(uri, path, updated.toByteArray(Charsets.UTF_8)))
                    ToolResult.Success("edited $path")
                else ToolResult.Error("write failed")
            }
            else -> ToolResult.Error("old appears $occurrences times; provide more context")
        }
    }
}

class CreateDirectoryTool : Tool {
    override val id = "core.create_directory"
    override val version = "1.0"
    override val description = "Create a directory (and parents) inside the project folder."
    override val capability = Capability.FILES_WRITE
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = args.reqStr("path")
        return if (ctx.safBroker.ensureDirectory(uri, path)) ToolResult.Success("created $path")
        else ToolResult.Error("failed to create $path")
    }
}

class DeleteFileTool : Tool {
    override val id = "core.delete_file"
    override val version = "1.0"
    override val description = "Delete a file or directory inside the project folder."
    override val capability = Capability.FILES_DELETE
    override val approvalRequired = true
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = args.reqStr("path")
        return if (ctx.safBroker.deleteFile(uri, path)) ToolResult.Success("deleted $path")
        else ToolResult.Error("delete failed for $path")
    }
}
EOF

cat > app/src/main/java/com/aisandbox/tools/builtin/SystemTools.kt <<'EOF'
package com.aisandbox.tools.builtin

import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class WorkerReport(
    val summary: String,
    val filesChanged: List<String> = emptyList(),
    val decisions: List<String> = emptyList(),
    val openQuestions: List<String> = emptyList(),
    val artifacts: List<String> = emptyList(),
    val success: Boolean = true,
)

class FinishTaskTool : Tool {
    override val id = "core.finish_task"
    override val version = "1.0"
    override val description = "Call when the task is complete. Provide a concise report."
    override val capability = Capability.NONE
    override val parametersJson = """{"type":"object","properties":{"summary":{"type":"string"},"files_changed":{"type":"array","items":{"type":"string"}},"decisions":{"type":"array","items":{"type":"string"}},"open_questions":{"type":"array","items":{"type":"string"}},"success":{"type":"boolean"}},"required":["summary","success"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val json = Json { ignoreUnknownKeys = true }
        val report = WorkerReport(
            summary = args["summary"]?.jsonPrimitive?.contentOrNull ?: "(no summary)",
            filesChanged = args.arrayOfStrings("files_changed"),
            decisions = args.arrayOfStrings("decisions"),
            openQuestions = args.arrayOfStrings("open_questions"),
            success = args["success"]?.jsonPrimitive?.contentOrNull?.toBoolean() ?: true,
        )
        return ToolResult.Success(
            content = json.encodeToString(report),
            metadata = mapOf("__finish__" to "true"),
        )
    }

    private fun JsonObject.arrayOfStrings(name: String): List<String> =
        (this[name] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
}

class SpawnWorkerTool : Tool {
    override val id = "core.spawn_worker"
    override val version = "1.0"
    override val description = "Spawn a sub-task in a fresh context window. Returns only the final report."
    override val capability = Capability.NONE
    override val parametersJson = """{"type":"object","properties":{"task":{"type":"string"},"allowed_capabilities":{"type":"array","items":{"type":"string"}},"max_turns":{"type":"integer"}},"required":["task"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult =
        ToolResult.Error("Worker spawning is enabled in v0.2. Work on the current thread for now.")
}

class RememberTool : Tool {
    override val id = "core.remember"
    override val version = "1.0"
    override val description = "Store a durable user preference the agent should recall later."
    override val capability = Capability.PREFERENCES_WRITE
    override val parametersJson = """{"type":"object","properties":{"key":{"type":"string"},"value":{"type":"string"}},"required":["key","value"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val key = args["key"]?.jsonPrimitive?.contentOrNull ?: return ToolResult.Error("missing key")
        val value = args["value"]?.jsonPrimitive?.contentOrNull ?: return ToolResult.Error("missing value")
        ctx.db.userPreferenceDao().upsert(
            com.aisandbox.data.db.UserPreferenceEntity(key, value, System.currentTimeMillis())
        )
        return ToolResult.Success("remembered: $key = $value")
    }
}
EOF

cat > app/src/main/java/com/aisandbox/tools/builtin/PreviewTools.kt <<'EOF'
package com.aisandbox.tools.builtin

import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

class RunPreviewTool : Tool {
    override val id = "core.run_preview"
    override val version = "1.0"
    override val description = "Start the preview server. Mirrors project files, serves on localhost, WebView loads it."
    override val capability = Capability.PREVIEW_CONTROL
    override val parametersJson = """{"type":"object","properties":{}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        return ctx.previewManager.startPreview(ctx.projectId, uri.toString()).fold(
            onSuccess = { url -> ToolResult.Success("preview running at $url — WebView will load it", mapOf("url" to url)) },
            onFailure = { ToolResult.Error("preview start failed: ${it.message}") },
        )
    }
}

class StopPreviewTool : Tool {
    override val id = "core.stop_preview"
    override val version = "1.0"
    override val description = "Stop the preview server for this project."
    override val capability = Capability.PREVIEW_CONTROL
    override val parametersJson = """{"type":"object","properties":{}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        ctx.previewManager.stopPreview(ctx.projectId)
        return ToolResult.Success("preview stopped")
    }
}

class RefreshPreviewTool : Tool {
    override val id = "core.refresh_preview"
    override val version = "1.0"
    override val description = "Re-sync project files into the preview mirror and reload the WebView."
    override val capability = Capability.PREVIEW_CONTROL
    override val parametersJson = """{"type":"object","properties":{}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val ok = ctx.previewManager.refreshPreview(ctx.projectId, uri.toString())
        return if (ok) ToolResult.Success("preview refreshed")
        else ToolResult.Error("no active preview to refresh")
    }
}

class GetConsoleLogsTool : Tool {
    override val id = "core.get_console_logs"
    override val version = "1.0"
    override val description = "Read console.log/error/warn from the running preview WebView. clear=true empties the buffer."
    override val capability = Capability.PREVIEW_READ
    override val parametersJson = """{"type":"object","properties":{"clear":{"type":"boolean"}}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val clear = args["clear"]?.jsonPrimitive?.contentOrNull?.toBoolean() ?: false
        val logs = ctx.previewManager.getConsoleLogs(ctx.projectId, clear)
        return ToolResult.Success(logs.joinToString("\n").ifEmpty { "(no console output)" })
    }
}
EOF

echo "bootstrap-3 complete."
