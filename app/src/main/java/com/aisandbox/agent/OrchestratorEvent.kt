package com.aisandbox.agent

sealed interface OrchestratorEvent {
    data class TurnStarted(val turn: Int) : OrchestratorEvent
    data class TextDelta(val delta: String) : OrchestratorEvent
    data class ToolCallStarted(val toolId: String, val argsJson: String) : OrchestratorEvent
    data class ToolCallFinished(val toolId: String, val success: Boolean, val durationMs: Long) : OrchestratorEvent
    data class Error(val message: String) : OrchestratorEvent
    data class Completed(val turns: Int) : OrchestratorEvent
}
