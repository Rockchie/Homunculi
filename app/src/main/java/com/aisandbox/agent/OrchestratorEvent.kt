package com.aisandbox.agent

/* A tool that needs the user's say-so before it runs. The run is suspended while this is outstanding and the approval card in the chat is up; resolveApproval on the orchestrator answers it. */
data class PendingApproval(
    val id: String,
    val toolId: String,
    val argsJson: String,
    val reason: String,
)

sealed interface OrchestratorEvent {
    data class TurnStarted(val turn: Int) : OrchestratorEvent
    data class TextDelta(val delta: String) : OrchestratorEvent
    data class ToolCallStarted(val toolId: String, val argsJson: String) : OrchestratorEvent
    data class ToolCallFinished(val toolId: String, val success: Boolean, val durationMs: Long) : OrchestratorEvent
    data class ApprovalRequested(val id: String, val toolId: String) : OrchestratorEvent
    data class ApprovalResolved(val id: String, val approved: Boolean) : OrchestratorEvent
    data class Error(val message: String) : OrchestratorEvent
    data class Completed(val turns: Int) : OrchestratorEvent
}
