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
    override val description = "Read a UTF-8 text file inside the project folder (max 4 MB, text only)."
    override val capability = Capability.FILES_READ
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val path = args.reqStr("path")
        val bytes = ctx.safBroker.readFile(uri, path)
            ?: return ToolResult.Error("File not found, binary, or too large (limit 4 MB): $path")
        if (bytes.contains(0.toByte())) {
            return ToolResult.Error("Refusing to read binary file: $path")
        }
        var text = String(bytes, Charsets.UTF_8)
        if (text.length > 100_000) {
            text = text.take(100_000) + "\n... [truncated]"
        }
        return ToolResult.Success(text)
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
