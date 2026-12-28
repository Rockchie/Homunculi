package com.aisandbox.agent

class ProviderFactory {
    private val openAiCompatible = OpenAiCompatibleProvider()
    fun create(providerType: String): AgentProvider = when (providerType) {
        "openai-compatible", "openrouter", "9router", "openai" -> openAiCompatible
        else -> throw IllegalArgumentException("Unknown provider type: $providerType")
    }
}
