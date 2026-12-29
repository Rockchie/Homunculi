package com.aisandbox.modules

import com.aisandbox.agent.ChatMessage
import com.aisandbox.agent.ProviderConfig
import com.aisandbox.agent.ProviderEvent
import com.aisandbox.agent.ProviderFactory
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.security.CredentialStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class ModuleAgentProxy(
    private val db: AppDatabase,
    private val credentials: CredentialStore,
    private val providerFactory: ProviderFactory,
    private val scope: CoroutineScope,
) {
    fun chat(prompt: String, onDone: (ok: Boolean, text: String) -> Unit) {
        scope.launch {
            try {
                val agent = db.agentDao().getDefault()
                if (agent == null) { onDone(false, "no default agent configured"); return@launch }
                val provider = db.providerConfigDao().getById(agent.providerId)
                if (provider == null) { onDone(false, "provider not found"); return@launch }
                val apiKey = credentials.get(provider.apiKeyRef)
                if (apiKey == null) { onDone(false, "API key missing"); return@launch }
                val adapter = providerFactory.create(provider.providerType)
                val config = ProviderConfig(
                    id = provider.id,
                    displayName = provider.displayName,
                    baseUrl = provider.baseUrl,
                    apiKey = apiKey,
                    defaultModel = provider.defaultModel,
                    extraHeaders = emptyMap(),
                )
                val messages = listOf(
                    ChatMessage(
                        ChatMessage.Role.SYSTEM,
                        "You are answering a question from a small module running inside an Android AI harness. Reply in plain text. Be concise."
                    ),
                    ChatMessage(ChatMessage.Role.USER, prompt),
                )
                val sb = StringBuilder()
                var failure: String? = null
                adapter.streamChat(config, agent.model, messages, emptyList()) { ev ->
                    when (ev) {
                        is ProviderEvent.TextDelta -> sb.append(ev.delta)
                        is ProviderEvent.Failed -> failure = ev.error
                        else -> {}
                    }
                }
                if (failure != null) onDone(false, failure!!) else onDone(true, sb.toString())
            } catch (t: Throwable) {
                onDone(false, t.message ?: "chat failed")
            }
        }
    }
}
