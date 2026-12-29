package com.aisandbox.tools.builtin

import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

class RunPreviewTool : Tool {
    override val id = "core.run_preview"
    override val version = "1.1"
    override val description = "Start the preview server. Auto-detects an entry index.html (root, dist, build, etc.) if entry is omitted. If the root has no index.html, the preview shows a directory listing. Pass entry (e.g. 'build/index.html') to load a specific file."
    override val capability = Capability.PREVIEW_CONTROL
    override val parametersJson = """{"type":"object","properties":{"entry":{"type":"string","description":"Optional relative path to the HTML file to load (e.g. dist/index.html)"}}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val entry = args["entry"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        return ctx.previewManager.startPreview(ctx.projectId, uri.toString(), entry).fold(
            onSuccess = { url ->
                ToolResult.Success(
                    "preview running at $url — WebView will load it. Give the WebView a moment before reading logs; use core_get_console_logs with wait_ms=1500 if the first read is empty.",
                    mapOf("url" to url),
                )
            },
            onFailure = { ToolResult.Error("preview start failed: ${it.message}") },
        )
    }
}

class SetPreviewEntryTool : Tool {
    override val id = "core.set_preview_entry"
    override val version = "1.0"
    override val description = "Point the running preview at a specific HTML file inside the project (e.g. 'build/index.html'). Use this if the game entry is in a subfolder and auto-detection didn't pick it."
    override val capability = Capability.PREVIEW_CONTROL
    override val parametersJson = """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val path = args["path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("missing path")
        return if (ctx.previewManager.setEntry(ctx.projectId, path)) {
            ToolResult.Success("preview entry set to $path — reload may take a moment")
        } else {
            ToolResult.Error("could not set entry: file not found or preview not running")
        }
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
    override val description = "Re-sync project files into the preview mirror and reload the WebView. Re-detects the entry index.html if the old one disappeared."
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
    override val version = "1.2"
    override val description = "Read console.log/error/warn from the running preview WebView. If empty and wait_ms>0, waits that long and re-reads — useful right after core_run_preview. clear=true empties the buffer after reading."
    override val capability = Capability.PREVIEW_READ
    override val parametersJson = """{"type":"object","properties":{"clear":{"type":"boolean"},"wait_ms":{"type":"integer","description":"If logs are empty, wait this many ms (max 5000) then re-read"}}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val clear = args["clear"]?.jsonPrimitive?.contentOrNull?.toBoolean() ?: false
        val waitMs = (args["wait_ms"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 5000)
        var logs = ctx.previewManager.getConsoleLogs(ctx.projectId, false)
        if (logs.isEmpty() && waitMs > 0) {
            delay(waitMs.toLong())
            logs = ctx.previewManager.getConsoleLogs(ctx.projectId, false)
        }
        if (clear && logs.isNotEmpty()) {
            ctx.previewManager.getConsoleLogs(ctx.projectId, true)
        }
        return ToolResult.Success(
            logs.joinToString("\n").ifEmpty { "(no console output yet — WebView may still be loading or the page may not have logged anything)" },
            mapOf("count" to logs.size.toString()),
        )
    }
}

class GetPreviewStatusTool : Tool {
    override val id = "core.get_preview_status"
    override val version = "1.0"
    override val description = "One-call snapshot of the preview: whether it's running, the URL, the entry path, the log count, and the last 5 console lines. Use this before core_get_console_logs to see what state the preview is in."
    override val capability = Capability.PREVIEW_READ
    override val parametersJson = """{"type":"object","properties":{}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val session = ctx.previewManager.sessions.value[ctx.projectId]
        if (session == null) {
            return ToolResult.Success("preview: NOT RUNNING. Call core_run_preview to start it.")
        }
        val logs = ctx.previewManager.getConsoleLogs(ctx.projectId, false)
        val tail = logs.takeLast(5).joinToString("\n")
        val content = buildString {
            appendLine("preview: RUNNING")
            appendLine("url: ${session.url}")
            appendLine("entry: ${session.entryPath.ifEmpty { "(directory listing)" }}")
            appendLine("reloadNonce: ${session.reloadNonce}")
            appendLine("log_count: ${logs.size}")
            if (tail.isNotEmpty()) {
                appendLine("last_logs:")
                appendLine(tail)
            } else {
                appendLine("last_logs: (none yet — WebView may still be loading)")
            }
        }
        return ToolResult.Success(content, mapOf("log_count" to logs.size.toString()))
    }
}
