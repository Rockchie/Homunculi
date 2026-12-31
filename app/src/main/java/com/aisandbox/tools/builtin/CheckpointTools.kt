package com.aisandbox.tools.builtin

import com.aisandbox.agent.CheckpointStore
import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/* A checkpoint is a snapshot of the project folder taken before each run, so a
   bad turn can be undone. Listing is read-only; restoring writes the snapshot
   back over the folder, so it needs files.write and the user's approval. */
class ListCheckpointsTool : Tool {
    override val id = "core.list_checkpoints"
    override val version = "1.0"
    override val description = "List this project's checkpoints — snapshots of the project folder taken before each run, newest first. Use core_restore_checkpoint with an id to roll the folder back."
    override val capability = Capability.FILES_READ
    override val parametersJson = """{"type":"object","properties":{}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val list = CheckpointStore(ctx.appContext).list(ctx.projectId)
        if (list.isEmpty()) return ToolResult.Success("No checkpoints yet for this project.")
        val now = System.currentTimeMillis()
        val text = list.joinToString("\n") { cp ->
            val minutes = ((now - cp.createdAt) / 60_000L).coerceAtLeast(0L)
            val age = when {
                minutes < 1L -> "just now"
                minutes < 60L -> "${minutes}m ago"
                minutes < 1440L -> "${minutes / 60}h ago"
                else -> "${minutes / 1440}d ago"
            }
            val label = cp.label.ifBlank { "(no label)" }
            "- ${cp.id} · $age · ${cp.fileCount} files · ${cp.totalBytes} bytes · $label"
        }
        return ToolResult.Success(text)
    }
}

class RestoreCheckpointTool : Tool {
    override val id = "core.restore_checkpoint"
    override val version = "1.0"
    override val description = "Write one checkpoint's snapshot back into the project folder, undoing everything written since it was taken. Files created after the snapshot are left in place. Call core_list_checkpoints first to get an id."
    override val capability = Capability.FILES_WRITE
    override val approvalRequired = true
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string","description":"Checkpoint id from core_list_checkpoints"}},"required":["id"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("missing id")
        val folderUri = ctx.folderUri ?: return ToolResult.Error("no project folder granted")
        val result = CheckpointStore(ctx.appContext).restore(id, folderUri, ctx.safBroker)
        return result.fold(
            onSuccess = { written ->
                ToolResult.Success("restored checkpoint $id: $written files written back into the project folder")
            },
            onFailure = { t -> ToolResult.Error(t.message ?: "restore failed") },
        )
    }
}
