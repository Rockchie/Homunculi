package com.aisandbox.tools.builtin

import android.net.Uri
import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.zip.ZipInputStream

private fun JsonObject.str(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull
private fun JsonObject.reqStr(name: String): String = str(name) ?: error("missing required argument: $name")
private fun JsonObject.intOr(name: String, default: Int): Int = this[name]?.jsonPrimitive?.intOrNull ?: default
private fun cleanPath(p: String?): String {
    val t = (p ?: "").trim().trim('/')
    return if (t.isEmpty() || t == "." || t == "./") "" else t
}

class ListFilesTool : Tool {
    override val id = "core.list_files"
    override val version = "1.3"
    override val description = "List files and directories. path may be \"\" or \".\" for root. Set recursive=true for a full tree."
    override val capability = Capability.FILES_READ
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"},"recursive":{"type":"boolean"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = cleanPath(args.str("path"))
        val recursive = args.str("recursive")?.toBoolean() ?: false
        val out = mutableListOf<String>()
        listRec(ctx, uri, path, recursive, out, 0, 500)
        return ToolResult.Success(
            out.joinToString("\n").ifEmpty { "(empty)" },
            mapOf("count" to out.size.toString()),
        )
    }

    private suspend fun listRec(
        ctx: ToolContext, uri: Uri, path: String, recursive: Boolean,
        out: MutableList<String>, depth: Int, maxEntries: Int,
    ) {
        if (out.size >= maxEntries || depth > 8) return
        val entries = ctx.safBroker.listFiles(uri, path)
        for (entry in entries) {
            if (out.size >= maxEntries) return
            val isDir = entry.endsWith("/")
            val name = entry.trimEnd('/')
            out += "  ".repeat(depth) + entry
            if (isDir && recursive) {
                val childPath = if (path.isEmpty()) name else "$path/$name"
                listRec(ctx, uri, childPath, recursive, out, depth + 1, maxEntries)
            }
        }
    }
}

class ReadFileTool : Tool {
    override val id = "core.read_file"
    override val version = "1.1"
    override val description = "Read a UTF-8 text file. For files larger than the limit, use offset/limit to page through in chunks."
    override val capability = Capability.FILES_READ
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"},"offset":{"type":"integer","description":"Char offset to start (default 0)"},"limit":{"type":"integer","description":"Max chars (default 20000, max 50000)"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = cleanPath(args.reqStr("path"))
        if (path.isEmpty()) return ToolResult.Error("path is a directory, not a file")
        val offset = args.intOr("offset", 0).coerceAtLeast(0)
        val limit = args.intOr("limit", 20000).coerceIn(1, 50000)
        val bytes = ctx.safBroker.readFile(uri, path, maxBytes = 10 * 1024 * 1024)
            ?: return ToolResult.Error("File not found, binary, or too large (>10 MB): $path")
        if (bytes.contains(0.toByte())) return ToolResult.Error("Refusing to read binary file: $path")
        val full = String(bytes, Charsets.UTF_8)
        val total = full.length
        if (offset >= total) return ToolResult.Error("Offset $offset beyond end of file (length $total)")
        val end = minOf(offset + limit, total)
        val slice = full.substring(offset, end)
        val header = if (offset == 0 && end == total) "Full file ($total chars):"
        else "Showing chars $offset..$end of $total (use offset=$end for next chunk):"
        return ToolResult.Success("$header\n$slice")
    }
}

class SearchFilesTool : Tool {
    override val id = "core.search_files"
    override val version = "1.2"
    override val description = "Search for a substring or regex in text files. path may be empty or \".\" for root, a folder to recurse into, or a specific file to search only that file."
    override val capability = Capability.FILES_READ
    override val parametersJson = """{"type":"object","properties":{"pattern":{"type":"string"},"path":{"type":"string"},"regex":{"type":"boolean"},"max_results":{"type":"integer"}},"required":["pattern"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val pattern = args.reqStr("pattern")
        val rawPath = args.str("path") ?: ""
        val path = cleanPath(rawPath)
        val useRegex = args.str("regex")?.toBoolean() ?: false
        val max = args.intOr("max_results", 50).coerceIn(1, 200)
        val matcher: (String) -> Boolean = if (useRegex) {
            val re = try { Regex(pattern) } catch (t: Throwable) { return ToolResult.Error("bad regex: ${t.message}") }
            { re.containsMatchIn(it) }
        } else { { it.contains(pattern) } }
        val hits = mutableListOf<String>()

        if (path.isNotEmpty()) {
            val direct = ctx.safBroker.readFile(uri, path, maxBytes = 4 * 1024 * 1024)
            if (direct != null) {
                if (!direct.contains(0.toByte())) {
                    val text = String(direct, Charsets.UTF_8)
                    text.lines().forEachIndexed { i, line ->
                        if (hits.size < max && matcher(line)) {
                            hits += "$path:${i + 1}: ${line.take(200)}"
                        }
                    }
                }
                return ToolResult.Success(
                    if (hits.isEmpty()) "(no matches)" else hits.joinToString("\n"),
                    mapOf("count" to hits.size.toString(), "scope" to "file:$path"),
                )
            }
        }

        searchRec(ctx, uri, path, matcher, hits, max)
        return ToolResult.Success(
            if (hits.isEmpty()) "(no matches)" else hits.joinToString("\n"),
            mapOf("count" to hits.size.toString(), "scope" to "dir:${path.ifEmpty { "/" }}"),
        )
    }

    private suspend fun searchRec(
        ctx: ToolContext, uri: Uri, path: String,
        matcher: (String) -> Boolean, hits: MutableList<String>, max: Int,
    ) {
        if (hits.size >= max) return
        val entries = ctx.safBroker.listFiles(uri, path)
        for (entry in entries) {
            if (hits.size >= max) return
            val isDir = entry.endsWith("/")
            val name = entry.trimEnd('/')
            val childPath = if (path.isEmpty()) name else "$path/$name"
            if (isDir) {
                searchRec(ctx, uri, childPath, matcher, hits, max)
            } else {
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext in setOf("zip","png","jpg","jpeg","gif","webp","glb","gltf","wasm","jar","apk","so")) continue
                val bytes = ctx.safBroker.readFile(uri, childPath, maxBytes = 2 * 1024 * 1024) ?: continue
                if (bytes.contains(0.toByte())) continue
                val text = String(bytes, Charsets.UTF_8)
                text.lines().forEachIndexed { i, line ->
                    if (hits.size >= max) return
                    if (matcher(line)) hits += "$childPath:${i + 1}: ${line.take(200)}"
                }
            }
        }
    }
}

class UnzipTool : Tool {
    override val id = "core.unzip"
    override val version = "1.0"
    override val description = "Extract a ZIP archive from the project folder to a destination folder. Max 50 MB archive, 5 MB per entry."
    override val capability = Capability.FILES_WRITE
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"},"dest":{"type":"string","description":"Destination folder (default: zip path without .zip)"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val zipPath = cleanPath(args.reqStr("path"))
        val dest = args.str("dest") ?: zipPath.removeSuffix(".zip")
        val bytes = ctx.safBroker.readFile(uri, zipPath, maxBytes = 50 * 1024 * 1024)
            ?: return ToolResult.Error("ZIP not found or > 50 MB: $zipPath")
        var count = 0
        var skipped = 0
        try {
            ZipInputStream(bytes.inputStream()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val cleanName = entry.name.replace("..", "_").trimStart('/')
                    val outPath = if (dest.isEmpty()) cleanName else "$dest/$cleanName"
                    val data = zis.readBytes()
                    if (data.size > 5 * 1024 * 1024) { skipped++; continue }
                    ctx.safBroker.writeFile(uri, outPath, data)
                    count++
                }
            }
        } catch (t: Throwable) {
            return ToolResult.Error("unzip failed after $count files: ${t.message}")
        }
        return ToolResult.Success("extracted $count files to $dest/ (skipped $skipped oversized entries)")
    }
}

class WriteFileTool : Tool {
    override val id = "core.write_file"
    override val version = "1.0"
    override val description = "Create or overwrite a UTF-8 text file. Creates parent directories as needed. To grow a large file, use core_append_file instead of calling this repeatedly."
    override val capability = Capability.FILES_WRITE
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"},"content":{"type":"string"}},"required":["path","content"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = cleanPath(args.reqStr("path"))
        if (path.isEmpty()) return ToolResult.Error("path cannot be empty")
        val content = args.reqStr("content")
        val ok = ctx.safBroker.writeFile(uri, path, content.toByteArray(Charsets.UTF_8))
        return if (ok) ToolResult.Success("wrote ${content.length} chars to $path")
        else ToolResult.Error("write failed for $path")
    }
}

class AppendFileTool : Tool {
    override val id = "core.append_file"
    override val version = "1.1"
    override val description = "Append UTF-8 text to the end of a file (creates it if missing). Keep each call under ~2000 characters to avoid model output-token truncation; call repeatedly in the same run to grow a file."
    override val capability = Capability.FILES_WRITE
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"},"content":{"type":"string"}},"required":["path","content"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = cleanPath(args.reqStr("path"))
        if (path.isEmpty()) return ToolResult.Error("path cannot be empty")
        val addition = args.reqStr("content")
        val existing = ctx.safBroker.readFile(uri, path, maxBytes = 10 * 1024 * 1024)
        val current = existing?.let { String(it, Charsets.UTF_8) } ?: ""
        val updated = current + addition
        val ok = ctx.safBroker.writeFile(uri, path, updated.toByteArray(Charsets.UTF_8))
        return if (ok) ToolResult.Success("appended ${addition.length} chars to $path (total ${updated.length})")
        else ToolResult.Error("append failed for $path")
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
        val path = cleanPath(args.reqStr("path"))
        val old = args.reqStr("old")
        val new = args.reqStr("new")
        val current = String(
            ctx.safBroker.readFile(uri, path) ?: return ToolResult.Error("File not found or too large: $path"),
            Charsets.UTF_8
        )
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
        val path = cleanPath(args.reqStr("path"))
        if (path.isEmpty()) return ToolResult.Success("root already exists")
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
        val path = cleanPath(args.reqStr("path"))
        if (path.isEmpty()) return ToolResult.Error("refusing to delete project root")
        return if (ctx.safBroker.deleteFile(uri, path)) ToolResult.Success("deleted $path")
        else ToolResult.Error("delete failed for $path")
    }
}
