package com.aisandbox.tools.builtin

import com.aisandbox.data.db.MessageEntity
import com.aisandbox.data.db.ThreadEntity
import com.aisandbox.data.db.ThreadKind
import com.aisandbox.data.db.ThreadStatus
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
import java.util.UUID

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
    override val version = "1.1"
    override val description = "Spawn a sub-task in a fresh context window. Creates a new WORKER thread visible in the Threads list, runs the agent loop for it, and returns the worker's final report. Use this to delegate a self-contained task (research, plan, long file work) without bloating the current conversation. The worker has its own messages, its own tool-call history, and returns only its report to you."
    override val capability = Capability.NONE
    override val parametersJson = """{"type":"object","properties":{"task":{"type":"string","description":"The task for the worker to complete. Be specific."},"title":{"type":"string","description":"Short title shown in the Threads list (defaults to first 60 chars of task)"}},"required":["task"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val task = args["task"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("missing task")
        val title = args["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: task.take(60)

        val workerId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val worker = ThreadEntity(
            id = workerId,
            projectId = ctx.projectId,
            title = title,
            kind = ThreadKind.WORKER,
            parentThreadId = ctx.threadId,
            parentMessageId = null,
            task = task,
            status = ThreadStatus.IDLE,
            report = null,
            createdAt = now,
            updatedAt = now,
        )
        ctx.db.threadDao().insert(worker)

        ctx.db.messageDao().insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                threadId = workerId,
                role = "user",
                content = task,
                toolCallId = null,
                toolCallsJson = null,
                parentMessageId = null,
                taskId = ctx.taskId,
                seq = 1,
                createdAt = now,
            )
        )

        return try {
            ctx.runWorker(workerId)
            val updated = ctx.db.threadDao().getById(workerId)
            val report = updated?.report
            val status = updated?.status
            if (report.isNullOrBlank()) {
                ToolResult.Success(
                    "Worker finished (status=$status) but returned no report. The worker's messages are visible in the Threads list under '$title' (id=$workerId)."
                )
            } else {
                ToolResult.Success(
                    "Worker finished (status=$status). Its full messages are visible in Threads under '$title' (id=$workerId). Report:\n\n$report",
                    mapOf("worker_thread_id" to workerId, "worker_status" to (status?.name ?: ""))
                )
            }
        } catch (t: Throwable) {
            ToolResult.Error("worker failed: ${t.message}")
        }
    }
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
