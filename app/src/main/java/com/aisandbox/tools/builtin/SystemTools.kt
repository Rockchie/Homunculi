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
