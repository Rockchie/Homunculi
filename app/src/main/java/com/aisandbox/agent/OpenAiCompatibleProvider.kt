package com.aisandbox.agent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OpenAiCompatibleProvider : AgentProvider {
    override val id = "openai-compatible"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun toApiName(internalId: String) = internalId.replace('.', '_')

    private fun toInternalName(apiName: String): String {
        val i = apiName.indexOf('_')
        return if (i < 0) apiName else apiName.substring(0, i) + "." + apiName.substring(i + 1)
    }

    override suspend fun streamChat(
        config: ProviderConfig,
        model: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        onEvent: (ProviderEvent) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val body = buildChatBody(model, messages, tools)
        val req = Request.Builder()
            .url(config.baseUrl.trimEnd('/') + "/chat/completions")
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("Content-Type", "application/json")
            .apply { config.extraHeaders.forEach { (k, v) -> header(k, v) } }
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        val toolAccum = sortedMapOf<Int, MutableToolCall>()

        suspendCancellableCoroutine<Unit> { cont ->
            var toolCallsEmitted = false

            fun emitToolCallsIfNeeded() {
                if (toolCallsEmitted) return
                toolCallsEmitted = true
                val calls = toolAccum.values.map { it.toToolCall() }
                if (calls.isNotEmpty()) onEvent(ProviderEvent.ToolCallsComplete(calls))
            }

            val listener = object : EventSourceListener() {
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    if (data == "[DONE]") {
                        emitToolCallsIfNeeded()
                        onEvent(ProviderEvent.Completed(null))
                        if (cont.isActive) cont.resume(Unit)
                        return
                    }
                    try {
                        handleChunk(data, toolAccum, onEvent)
                    } catch (t: Throwable) {
                        onEvent(ProviderEvent.Failed("chunk parse: ${t.message}"))
                    }
                }

                override fun onClosed(eventSource: EventSource) {
                    emitToolCallsIfNeeded()
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    val detail = try {
                        response?.body?.string()?.take(400)
                    } catch (_: Throwable) { null }
                    val msg = buildString {
                        append(t?.message ?: "network failure")
                        response?.let { append(" (HTTP ${it.code})") }
                        if (!detail.isNullOrBlank()) append(" — $detail")
                    }
                    try { onEvent(ProviderEvent.Failed(msg)) } catch (_: Throwable) {}
                    if (cont.isActive) cont.resumeWithException(IllegalStateException(msg))
                }
            }
            val es = EventSources.createFactory(client).newEventSource(req, listener)
            cont.invokeOnCancellation { es.cancel() }
        }
    }

    private fun buildChatBody(
        model: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
    ): String {
        val root = buildJsonObject {
            put("model", model)
            put("stream", true)
            put("messages", buildJsonArray {
                messages.forEach { m ->
                    add(buildJsonObject {
                        put("role", m.role.name.lowercase())
                        if (m.role == ChatMessage.Role.TOOL) {
                            put("content", m.content ?: "")
                            m.toolCallId?.let { put("tool_call_id", it) }
                        } else {
                            if (m.role == ChatMessage.Role.ASSISTANT && m.toolCalls.isNotEmpty()) {
                                put("content", m.content ?: "")
                            } else if (m.content != null) {
                                put("content", m.content)
                            }
                            if (m.toolCalls.isNotEmpty()) {
                                put("tool_calls", buildJsonArray {
                                    m.toolCalls.forEach { tc ->
                                        add(buildJsonObject {
                                            put("id", tc.id)
                                            put("type", "function")
                                            put("function", buildJsonObject {
                                                put("name", toApiName(tc.name))
                                                put("arguments", tc.argumentsJson)
                                            })
                                        })
                                    }
                                })
                            }
                        }
                    })
                }
            })
            if (tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    tools.forEach { t ->
                        add(buildJsonObject {
                            put("type", "function")
                            put("function", buildJsonObject {
                                put("name", toApiName(t.name))
                                put("description", t.description)
                                put("parameters", json.parseToJsonElement(t.parametersJson))
                            })
                        })
                    }
                })
                put("tool_choice", "auto")
            }
        }
        return root.toString()
    }

    private fun handleChunk(
        data: String,
        toolAccum: MutableMap<Int, MutableToolCall>,
        onEvent: (ProviderEvent) -> Unit,
    ) {
        val root = json.parseToJsonElement(data).jsonObject
        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return
        val delta = choice["delta"]?.jsonObject ?: return

        delta["reasoning_content"]?.jsonPrimitive?.contentOrNull?.let { text ->
            if (text.isNotEmpty()) onEvent(ProviderEvent.ReasoningDelta(text))
        }
        delta["content"]?.jsonPrimitive?.contentOrNull?.let { text ->
            if (text.isNotEmpty()) onEvent(ProviderEvent.TextDelta(text))
        }
        delta["tool_calls"]?.jsonArray?.forEach { el ->
            val tc = el.jsonObject
            val index = tc["index"]?.jsonPrimitive?.intOrNull ?: 0
            val slot = toolAccum.getOrPut(index) { MutableToolCall() }
            tc["id"]?.jsonPrimitive?.contentOrNull?.let { slot.id = it }
            tc["function"]?.jsonObject?.let { fn ->
                fn["name"]?.jsonPrimitive?.contentOrNull?.let { slot.name += it }
                fn["arguments"]?.jsonPrimitive?.contentOrNull?.let { slot.args += it }
            }
        }
    }

    private inner class MutableToolCall {
        var id: String = ""
        var name: String = ""
        var args: String = ""
        fun toToolCall(): ToolCall {
            val finalId = id.ifBlank {
                "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            }
            return ToolCall(
                id = finalId,
                name = toInternalName(name),
                argumentsJson = args.ifEmpty { "{}" },
            )
        }
    }

    override suspend fun listModels(config: ProviderConfig): List<String> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(config.baseUrl.trimEnd('/') + "/models")
            .header("Authorization", "Bearer ${config.apiKey}")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val body = resp.body?.string() ?: return@use emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            root["data"]?.jsonArray?.mapNotNull {
                it.jsonObject["id"]?.jsonPrimitive?.contentOrNull
            } ?: emptyList()
        }
    }
}
