package com.aisandbox.agent

import android.net.Uri
import com.aisandbox.data.ProjectMemoryRepository
import com.aisandbox.data.ToolUsageRepository
import com.aisandbox.data.db.*
import com.aisandbox.fs.SafBroker
import com.aisandbox.preview.PreviewManager
import com.aisandbox.security.CredentialStore
import com.aisandbox.tools.Capability
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolRegistry
import com.aisandbox.tools.ToolResult
import com.aisandbox.tools.asText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.util.UUID

data class RunState(
    val threadId: String,
    val taskId: String,
    val isRunning: Boolean,
    val turn: Int,
    val error: String?,
) {
    companion object {
        fun idle(threadId: String) = RunState(threadId, "", false, 0, null)
    }
}

class AgentOrchestrator(
    private val db: AppDatabase,
    private val tools: ToolRegistry,
    private val providerFactory: ProviderFactory,
    private val credentials: CredentialStore,
    private val safBroker: SafBroker,
    private val memoryRepo: ProjectMemoryRepository,
    private val usageRepo: ToolUsageRepository,
    private val previewManager: PreviewManager,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _runStates = MutableStateFlow<Map<String, RunState>>(emptyMap())
    val runStates: StateFlow<Map<String, RunState>> = _runStates

    private fun truncate(s: String, max: Int): String =
        if (s.length <= max) s else s.take(max) + "\n... [truncated]"

    private fun apiToolName(id: String): String = id.replace('.', '_')

    suspend fun submitUserMessage(
        threadId: String,
        text: String,
        onEvent: suspend (OrchestratorEvent) -> Unit = {},
    ) {
        db.messageDao().insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                threadId = threadId,
                role = "user",
                content = truncate(text, 100_000),
                toolCallId = null,
                toolCallsJson = null,
                parentMessageId = null,
                taskId = null,
                seq = db.messageDao().nextSeq(threadId),
                createdAt = System.currentTimeMillis(),
            )
        )
        run(threadId, onEvent)
    }

    suspend fun run(
        threadId: String,
        onEvent: suspend (OrchestratorEvent) -> Unit = {},
    ) = coroutineScope {
        val thread = db.threadDao().getById(threadId) ?: error("Thread not found: $threadId")
        val project = db.projectDao().getById(thread.projectId) ?: error("Project not found")
        val agent = db.agentDao().getDefault() ?: error("No default agent configured")
        val provider = db.providerConfigDao().getById(agent.providerId) ?: error("Provider not found")
        val apiKey = credentials.get(provider.apiKeyRef) ?: error("API key missing")
        val adapter = providerFactory.create(provider.providerType)

        val providerConfig = ProviderConfig(
            id = provider.id,
            displayName = provider.displayName,
            baseUrl = provider.baseUrl,
            apiKey = apiKey,
            defaultModel = provider.defaultModel,
            extraHeaders = parseHeaders(provider.extraHeadersJson),
        )

        val taskId = UUID.randomUUID().toString()
        val grantedCapabilities = parseCapabilities(agent.allowedCapabilitiesJson)
        val folderUri = project.folderUri?.let(Uri::parse)

        setRunState(threadId, RunState(threadId, taskId, true, 0, null))
        db.threadDao().updateStatus(threadId, ThreadStatus.RUNNING)

        try {
            var turns = 0
            var finished = false
            while (!finished && turns < agent.maxTurns) {
                currentCoroutineContext().ensureActive()
                turns++
                setRunState(threadId, RunState(threadId, taskId, true, turns, null))
                onEvent(OrchestratorEvent.TurnStarted(turns))

                val messages = buildMessageList(threadId, project, agent, grantedCapabilities)
                val toolSchemas = tools.schemasFor(grantedCapabilities)
                val textBuffer = StringBuilder()
                val toolCalls = mutableListOf<ToolCall>()
                var streamFailure: String? = null

                try {
                    adapter.streamChat(providerConfig, agent.model, messages, toolSchemas) { event ->
                        when (event) {
                            is ProviderEvent.TextDelta -> textBuffer.append(event.delta)
                            is ProviderEvent.ToolCallsComplete -> toolCalls.addAll(event.calls)
                            is ProviderEvent.Completed -> Unit
                            is ProviderEvent.Failed -> streamFailure = event.error
                            is ProviderEvent.ToolCallDelta -> Unit
                        }
                    }
                    streamFailure?.let { throw RuntimeException(it) }
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    onEvent(OrchestratorEvent.Error(t.message ?: "provider failure"))
                    throw t
                }

                val text = textBuffer.toString()
                val seen = mutableSetOf<String>()
                val normalizedCalls = toolCalls.map { tc ->
                    val id = if (tc.id.isBlank() || !seen.add(tc.id)) {
                        "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    } else tc.id
                    tc.copy(id = id)
                }

                val assistantContent = text.takeIf { it.isNotBlank() }?.let { truncate(it, 100_000) }
                val assistantId = if (assistantContent != null || normalizedCalls.isNotEmpty()) {
                    val id = UUID.randomUUID().toString()
                    db.messageDao().insert(
                        MessageEntity(
                            id = id,
                            threadId = threadId,
                            role = "assistant",
                            content = assistantContent,
                            toolCallId = null,
                            toolCallsJson = if (normalizedCalls.isNotEmpty())
                                json.encodeToString(normalizedCalls) else null,
                            parentMessageId = null,
                            taskId = taskId,
                            seq = db.messageDao().nextSeq(threadId),
                            createdAt = System.currentTimeMillis(),
                        )
                    )
                    id
                } else null

                if (normalizedCalls.isEmpty()) {
                    finished = true
                    continue
                }

                for (tc in normalizedCalls) {
                    currentCoroutineContext().ensureActive()
                    val result = executeTool(
                        tc, threadId, project, agent, taskId, grantedCapabilities, folderUri, onEvent
                    )
                    db.messageDao().insert(
                        MessageEntity(
                            id = UUID.randomUUID().toString(),
                            threadId = threadId,
                            role = "tool",
                            content = truncate(result.asText(), 20_000),
                            toolCallId = tc.id,
                            toolCallsJson = null,
                            parentMessageId = assistantId,
                            taskId = taskId,
                            seq = db.messageDao().nextSeq(threadId),
                            createdAt = System.currentTimeMillis(),
                        )
                    )
                    if (tc.name == "core.finish_task" && result.isSuccess) {
                        db.threadDao().updateReport(threadId, truncate(result.asText(), 20_000))
                        finished = true
                    }
                }
            }
            db.threadDao().updateStatus(threadId, ThreadStatus.DONE)
            setRunState(threadId, RunState(threadId, taskId, false, turns, null))
            onEvent(OrchestratorEvent.Completed(turns))
        } catch (c: CancellationException) {
            db.threadDao().updateStatus(threadId, ThreadStatus.CANCELLED)
            setRunState(threadId, RunState(threadId, taskId, false, 0, "cancelled"))
            throw c
        } catch (t: Throwable) {
            db.threadDao().updateStatus(threadId, ThreadStatus.FAILED)
            setRunState(threadId, RunState(threadId, taskId, false, 0, t.message))
            onEvent(OrchestratorEvent.Error(t.message ?: "unknown error"))
            throw t
        }
    }

    private suspend fun executeTool(
        tc: ToolCall,
        threadId: String,
        project: ProjectEntity,
        agent: AgentEntity,
        taskId: String,
        grantedCapabilities: Set<String>,
        folderUri: Uri?,
        onEvent: suspend (OrchestratorEvent) -> Unit,
    ): ToolResult {
        onEvent(OrchestratorEvent.ToolCallStarted(tc.name, tc.argumentsJson))
        val tool = tools.byId(tc.name) ?: return ToolResult.Error("unknown tool: ${tc.name}")
        if (tool.capability != Capability.NONE && tool.capability !in grantedCapabilities) {
            return ToolResult.Error("capability '${tool.capability}' not granted to agent '${agent.name}'")
        }

        val args: JsonObject = try {
            json.parseToJsonElement(tc.argumentsJson).jsonObject
        } catch (t: Throwable) {
            return ToolResult.Error("invalid args JSON: ${t.message}")
        }

        val ctx = ToolContext(
            taskId = taskId,
            threadId = threadId,
            projectId = project.id,
            agentId = agent.id,
            folderUri = folderUri,
            grantedCapabilities = grantedCapabilities,
            safBroker = safBroker,
            db = db,
            memory = memoryRepo,
            previewManager = previewManager,
        )

        val start = System.currentTimeMillis()
        val result = try {
            tool.execute(args, ctx)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            ToolResult.Error("tool threw: ${t.message ?: t::class.simpleName}")
        }
        val duration = System.currentTimeMillis() - start

        usageRepo.log(
            taskId, threadId, project.id, agent.id, tc.name,
            truncate(tc.argumentsJson, 4_000),
            duration, result.isSuccess, (result as? ToolResult.Error)?.message,
        )
        onEvent(OrchestratorEvent.ToolCallFinished(tc.name, result.isSuccess, duration))
        return result
    }

    private suspend fun buildMessageList(
        threadId: String,
        project: ProjectEntity,
        agent: AgentEntity,
        grantedCapabilities: Set<String>,
    ): List<ChatMessage> {
        val history = db.messageDao().getByThread(threadId)
        val memory = memoryRepo.get(project.id)
        val prefs = db.userPreferenceDao().getAll()
        val visibleTools = tools.visibleTo(grantedCapabilities)

        val toolListText = visibleTools.joinToString("\n") { t ->
            "- ${apiToolName(t.id)}: ${t.description}"
        }

        val systemPrompt = buildString {
            appendLine("You are working inside an Android AI harness called Homunculi.")
            appendLine("You have tools that operate inside the user's granted project folder.")
            appendLine("Prefer using tools over describing what you would do.")
            appendLine("Tool names in calls MUST use underscores, not dots (e.g. core_unzip, core_read_file, core_list_files).")
            appendLine()
            appendLine("# How to handle large files")
            appendLine("- core_read_file returns a chunk by default (20K chars). For larger files, call it repeatedly with offset=20000, offset=40000, etc. The response tells you the total length.")
            appendLine("- core_search_files finds text without reading whole files. Search first, then read the hits.")
            appendLine("- core_list_files with recursive=true shows the full project tree.")
            appendLine("- Never call core_read_file on binary files (.zip, .png, .jpg, .glb, .gltf, .wasm). It refuses binary. Use core_unzip on ZIP archives.")
            appendLine()
            appendLine("# Working with archives")
            appendLine("If the user gives you a ZIP: (1) call core_unzip with its path. (2) call core_list_files with recursive=true on the extracted folder. (3) read the README/handoff file first. (4) read source files one at a time; chunk large ones with offset/limit. Never read the archive itself.")
            appendLine()
            appendLine("# Three.js")
            appendLine("Use ES modules from CDN:")
            appendLine("<script type=\"module\">import * as THREE from 'https://unpkg.com/three@0.160.0/build/three.module.js';</script>")
            appendLine("Do NOT use build/three.min.js (removed in r160).")
            appendLine("If using OrbitControls, add an importmap mapping 'three' and 'three/addons/' to https://unpkg.com/three@0.160.0/.")
            appendLine("Always size the renderer to window.innerWidth/innerHeight and update on resize.")
            appendLine()
            appendLine("# Finishing")
            appendLine("When done, call core_finish_task with a concise report.")
            appendLine("Keep the final user-facing reply to 1–3 sentences. Don't narrate intermediate steps.")
            appendLine("After writing a web app or game, call core_run_preview so the user sees it.")
            appendLine()
            if (project.instructions.isNotBlank()) {
                appendLine("# Project instructions")
                appendLine(project.instructions)
                appendLine()
            }
            if (agent.systemPrompt.isNotBlank()) {
                appendLine("# Agent instructions")
                appendLine(agent.systemPrompt)
                appendLine()
            }
            if (memory?.content?.isNotBlank() == true) {
                appendLine("# Project memory")
                appendLine(memory.content)
                appendLine()
            }
            if (prefs.isNotEmpty()) {
                appendLine("# User preferences")
                prefs.forEach { appendLine("- ${it.key}: ${it.value}") }
                appendLine()
            }
            appendLine("# Available tools (call these exact underscore names)")
            appendLine(toolListText)
        }

        val raw = mutableListOf(ChatMessage(ChatMessage.Role.SYSTEM, systemPrompt))
        history.forEach { m ->
            val role = when (m.role) {
                "system" -> ChatMessage.Role.SYSTEM
                "user" -> ChatMessage.Role.USER
                "assistant" -> ChatMessage.Role.ASSISTANT
                "tool" -> ChatMessage.Role.TOOL
                else -> ChatMessage.Role.USER
            }
            val parsedCalls = m.toolCallsJson?.let {
                try { json.decodeFromString<List<ToolCall>>(it) } catch (_: Throwable) { emptyList() }
            } ?: emptyList()
            val content = m.content?.let { c ->
                if (m.role == "tool") truncate(c, 20_000) else truncate(c, 100_000)
            }
            raw += ChatMessage(
                role = role,
                content = content,
                toolCallId = m.toolCallId,
                toolCalls = parsedCalls,
            )
        }

        // Rebuild strictly valid tool-call sequence:
        // - Assistant with toolCalls is immediately followed by exactly one TOOL per call.
        // - Missing results get a synthetic error TOOL message.
        // - Orphan TOOL messages are dropped.
        // - Duplicate/blank tool_call IDs are repaired.
        val sanitized = ArrayList<ChatMessage>(raw.size)
        var i = 0
        while (i < raw.size) {
            val m = raw[i]
            when (m.role) {
                ChatMessage.Role.TOOL -> {
                    // Orphan tool message (no preceding assistant tool_calls) — drop.
                    i++
                }
                ChatMessage.Role.ASSISTANT -> {
                    if (m.toolCalls.isEmpty()) {
                        if (!m.content.isNullOrBlank()) sanitized.add(m)
                        i++
                    } else {
                        val seen = HashSet<String>()
                        val normalizedCalls = m.toolCalls.mapIndexed { idx, tc ->
                            val fixedId = if (tc.id.isBlank() || !seen.add(tc.id)) {
                                "call_repaired_${i}_${idx}_${UUID.randomUUID().toString().take(8)}"
                            } else tc.id
                            tc.copy(id = fixedId)
                        }

                        // Collect contiguous TOOL messages immediately after this assistant message.
                        val followingTools = mutableListOf<ChatMessage>()
                        var j = i + 1
                        while (j < raw.size && raw[j].role == ChatMessage.Role.TOOL) {
                            followingTools.add(raw[j])
                            j++
                        }

                        val unused = followingTools.toMutableList()
                        val orderedTools = mutableListOf<ChatMessage>()
                        normalizedCalls.forEach { tc ->
                            val exact = unused.firstOrNull { it.toolCallId == tc.id }
                            if (exact != null) {
                                unused.remove(exact)
                                orderedTools.add(exact)
                            } else {
                                val fallback = unused.firstOrNull()
                                if (fallback != null) {
                                    unused.remove(fallback)
                                    orderedTools.add(fallback.copy(toolCallId = tc.id))
                                } else {
                                    orderedTools.add(
                                        ChatMessage(
                                            role = ChatMessage.Role.TOOL,
                                            content = "ERROR: tool result unavailable (interrupted or cleaned up)",
                                            toolCallId = tc.id,
                                        )
                                    )
                                }
                            }
                        }

                        sanitized.add(
                            m.copy(
                                content = m.content?.takeIf { it.isNotBlank() },
                                toolCalls = normalizedCalls,
                            )
                        )
                        sanitized.addAll(orderedTools)
                        i = j
                    }
                }
                else -> {
                    sanitized.add(m)
                    i++
                }
            }
        }
        return sanitized
    }

    private fun setRunState(threadId: String, state: RunState) {
        _runStates.value = _runStates.value + (threadId to state)
    }

    private fun parseCapabilities(s: String): Set<String> = try {
        json.decodeFromString<List<String>>(s).toSet()
    } catch (_: Throwable) { emptySet() }

    private fun parseHeaders(s: String?): Map<String, String> {
        if (s.isNullOrBlank()) return emptyMap()
        return try { json.decodeFromString<Map<String, String>>(s) } catch (_: Throwable) { emptyMap() }
    }
}
