package com.aisandbox.agent

import kotlinx.serialization.Serializable

@Serializable
data class ChatMessage(
    val role: Role,
    val content: String? = null,
    val toolCallId: String? = null,
    val toolCalls: List<ToolCall> = emptyList(),
) {
    enum class Role { SYSTEM, USER, ASSISTANT, TOOL }
}

@Serializable
data class ToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

@Serializable
data class ToolSchema(
    val name: String,
    val description: String,
    val parametersJson: String,
)

data class ProviderConfig(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val apiKey: String,
    val defaultModel: String,
    val extraHeaders: Map<String, String> = emptyMap(),
)

sealed interface ProviderEvent {
    data class TextDelta(val delta: String) : ProviderEvent
    data class ReasoningDelta(val delta: String) : ProviderEvent
    data class ToolCallDelta(val index: Int, val id: String?, val nameDelta: String?, val argsDelta: String?) : ProviderEvent
    data class ToolCallsComplete(val calls: List<ToolCall>) : ProviderEvent
    data class Completed(val finishReason: String?) : ProviderEvent
    data class Failed(val error: String) : ProviderEvent
}

interface AgentProvider {
    val id: String
    suspend fun streamChat(
        config: ProviderConfig,
        model: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        onEvent: (ProviderEvent) -> Unit,
    )
    suspend fun listModels(config: ProviderConfig): List<String>
}
