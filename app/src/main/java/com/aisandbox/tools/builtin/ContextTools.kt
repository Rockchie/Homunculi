package com.aisandbox.tools.builtin

import com.aisandbox.agent.CompactionStore
import com.aisandbox.agent.ContextCompactor
import com.aisandbox.agent.resolveDefaultProvider
import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/* Compaction also happens on its own once a thread grows long. This tool is
   for doing it right now — after a huge tool result, say — with the same
   summariser call the orchestrator makes, so the record it writes is the one
   the next turn reads. */
class CompactContextTool : Tool {
    override val id = "core.compact_context"
    override val version = "1.0"
    override val description = "Compress the older turns of the current thread into one rolling summary right now, keeping the most recent turns verbatim. Context compaction also happens automatically once a thread grows long; call this only when you want the older history folded away immediately."
    override val capability = Capability.NONE
    override val parametersJson = """{"type":"object","properties":{"force":{"type":"boolean","description":"Compact now even if the thread is still short (default true)."}}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val force = args["force"]?.jsonPrimitive?.contentOrNull?.toBoolean() ?: true
        val resolved = resolveDefaultProvider(ctx.db, ctx.appContext)
            ?: return ToolResult.Error(
                "cannot compact: no default agent, provider or API key available to summarise with"
            )
        val (adapter, config, model) = resolved

        val count = ContextCompactor(ctx.db, CompactionStore(ctx.appContext)).compact(
            threadId = ctx.threadId,
            taskId = ctx.taskId,
            adapter = adapter,
            config = config,
            model = model,
            force = force,
        )
        return if (count > 0) {
            ToolResult.Success(
                "Context compacted: $count earlier messages were summarised and will be replaced " +
                    "by that summary in the next turn. The most recent turns stay verbatim."
            )
        } else {
            ToolResult.Success(
                "Nothing to compact yet: the thread is too short (or the summariser call failed). " +
                    "Compaction also happens automatically once a thread grows long."
            )
        }
    }
}
