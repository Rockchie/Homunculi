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
    override val version = "1.1"
    override val description = "Start the preview server. Auto-detects an entry index.html (root, dist, build, etc.) if entry is omitted. If the root has no index.html, the preview shows a directory listing. Pass entry (e.g. 'build/index.html') to load a specific file."
    override val capability = Capability.PREVIEW_CONTROL
    override val parametersJson = """{"type":"object","properties":{"entry":{"type":"string","description":"Optional relative path to the HTML file to load (e.g. dist/index.html)"}}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val uri = ctx.folderUri ?: return ToolResult.Error("No project folder granted")
        val entry = args["entry"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        return ctx.previewManager.startPreview(ctx.projectId, uri.toString(), entry).fold(
            onSuccess = { url -> ToolResult.Success("preview running at $url — WebView will load it", mapOf("url" to url)) },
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
            ToolResult.Success("preview entry set to $path")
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
