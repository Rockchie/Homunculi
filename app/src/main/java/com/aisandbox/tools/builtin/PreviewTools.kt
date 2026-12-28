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
