package com.aisandbox.agent

import android.content.Context
import android.net.Uri
import android.util.Log
import com.aisandbox.data.ProjectMemoryRepository
import com.aisandbox.data.ToolUsageRepository
import com.aisandbox.data.db.*
import com.aisandbox.fs.SafBroker
import com.aisandbox.modules.ModuleLogStore
import com.aisandbox.modules.ModuleRegistry
import com.aisandbox.preview.PreviewManager
import com.aisandbox.security.CredentialStore
import com.aisandbox.tools.Capability
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolRegistry
import com.aisandbox.tools.ToolResult
import com.aisandbox.tools.asText
import com.aisandbox.tools.builtin.WorkerReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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
    private val moduleRegistry: ModuleRegistry,
    private val moduleLogStore: ModuleLogStore,
    private val appContext: Context,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _runStates = MutableStateFlow<Map<String, RunState>>(emptyMap())
    val runStates: StateFlow<Map<String, RunState>> = _runStates

    /* Snapshots of the project folder, one per run (see takeCheckpoint). */
    private val checkpoints = CheckpointStore(appContext)

    /* The rolling summary of the older turns, one JSON file per thread. It is
       read on every turn build and written when a compaction succeeds. */
    private val compactionStore = CompactionStore(appContext)
    private val compactor = ContextCompactor(db, compactionStore)

    /* The approval gate. A tool with approvalRequired does not run until the
       user says yes: the request waits here for the card in the chat, while the
       loop itself suspends on a CompletableDeferred keyed by the approval id. */
    private val _pendingApprovals = MutableStateFlow<Map<String, PendingApproval>>(emptyMap())
    val pendingApprovals: StateFlow<Map<String, PendingApproval>> = _pendingApprovals
    private val approvalWaiters = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    /* Answers an outstanding request: the card goes away and the suspended
       executeTool resumes with the user's decision. Safe to call twice, or for
       an id that is already gone. */
    fun resolveApproval(id: String, approved: Boolean) {
        _pendingApprovals.update { it - id }
        approvalWaiters.remove(id)?.complete(approved)
    }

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

    private suspend fun injectAuto(threadId: String, taskId: String, message: String) {
        db.messageDao().insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                threadId = threadId,
                role = "user",
                content = "[auto] $message",
                toolCallId = null,
                toolCallsJson = null,
                parentMessageId = null,
                taskId = taskId,
                seq = db.messageDao().nextSeq(threadId),
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun insertVisibleReport(threadId: String, taskId: String, reportJson: String) {
        val visible = try {
            val r = json.decodeFromString<WorkerReport>(reportJson)
            buildString {
                val mark = if (r.success) "✓" else "✗"
                appendLine("$mark ${r.summary}")
                if (r.filesChanged.isNotEmpty()) {
                    appendLine()
                    appendLine("Files changed:")
                    r.filesChanged.forEach { appendLine("• $it") }
                }
                if (r.decisions.isNotEmpty()) {
                    appendLine()
                    appendLine("Decisions:")
                    r.decisions.forEach { appendLine("• $it") }
                }
                if (r.openQuestions.isNotEmpty()) {
                    appendLine()
                    appendLine("Open questions:")
                    r.openQuestions.forEach { appendLine("• $it") }
                }
            }.trim()
        } catch (_: Throwable) {
            "✓ Task complete:\n$reportJson"
        }
        db.messageDao().insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                threadId = threadId,
                role = "assistant",
                content = visible,
                reasoning = null,
                toolCallId = null,
                toolCallsJson = null,
                parentMessageId = null,
                taskId = taskId,
                seq = db.messageDao().nextSeq(threadId),
                createdAt = System.currentTimeMillis(),
            )
        )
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

        /* One snapshot per run, taken before the loop can write anything, so a
           bad turn has something to roll back to. Best effort: a checkpoint that
           fails is logged and the run carries on. */
        takeCheckpoint(project.id, folderUri, thread.title)

        setRunState(threadId, RunState(threadId, taskId, true, 0, null))
        db.threadDao().updateStatus(threadId, ThreadStatus.RUNNING)

        try {
            var turnsInBatch = 0
            var totalTurns = 0
            var batch = 0
            var finished = false
            var textOnlyTurns = 0
            val maxBatches = 5
            val turnsPerBatch = agent.maxTurns.coerceAtLeast(10)

            while (!finished && batch < maxBatches) {
                currentCoroutineContext().ensureActive()

                if (turnsInBatch >= turnsPerBatch) {
                    batch++
                    turnsInBatch = 0
                    if (batch >= maxBatches) break
                    injectAuto(
                        threadId, taskId,
                        "You've reached this run's turn budget. Continue the task."
                    )
                    continue
                }

                turnsInBatch++
                totalTurns++
                setRunState(threadId, RunState(threadId, taskId, true, totalTurns, null))
                onEvent(OrchestratorEvent.TurnStarted(totalTurns))

                /* Older turns get folded into one rolling summary before the
                   list is built, so a long thread stays coherent without
                   resending everything. A failure here never blocks the run. */
                compactor.compact(threadId, taskId, adapter, providerConfig, agent.model)
                val messages = buildMessageList(
                    threadId, project, agent, grantedCapabilities,
                    compactionStore.get(threadId),
                )
                val toolSchemas = tools.schemasFor(grantedCapabilities)
                val textBuffer = StringBuilder()
                val reasoningBuffer = StringBuilder()
                val toolCalls = mutableListOf<ToolCall>()
                var streamFailure: String? = null

                try {
                    adapter.streamChat(providerConfig, agent.model, messages, toolSchemas) { event ->
                        when (event) {
                            is ProviderEvent.TextDelta -> textBuffer.append(event.delta)
                            is ProviderEvent.ReasoningDelta -> reasoningBuffer.append(event.delta)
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
                val reasoning = reasoningBuffer.toString()
                val seen = mutableSetOf<String>()
                val normalizedCalls = toolCalls.map { tc ->
                    val id = if (tc.id.isBlank() || !seen.add(tc.id)) {
                        "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    } else tc.id
                    tc.copy(id = id)
                }

                val assistantContent = text.takeIf { it.isNotBlank() }?.let { truncate(it, 100_000) }
                val assistantReasoning = reasoning.takeIf { it.isNotBlank() }?.let { truncate(it, 100_000) }
                val shouldPersistAssistant = assistantContent != null || assistantReasoning != null || normalizedCalls.isNotEmpty()
                val assistantId = if (shouldPersistAssistant) {
                    val id = UUID.randomUUID().toString()
                    db.messageDao().insert(
                        MessageEntity(
                            id = id,
                            threadId = threadId,
                            role = "assistant",
                            content = assistantContent,
                            reasoning = assistantReasoning,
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
                    textOnlyTurns++
                    val body = assistantContent ?: reasoning
                    val asksQuestion = body.trimEnd().endsWith("?")
                    val looksDone = Regex(
                        "\\b(done|complete|finished|all set|that's it)\\b",
                        RegexOption.IGNORE_CASE,
                    ).containsMatchIn(body)
                    val wantsContinue = Regex(
                        "\\b(continue|next|then|let me|let's|I'll|I will|now |step )\\b",
                        RegexOption.IGNORE_CASE,
                    ).containsMatchIn(body)

                    val treatAsComplete =
                        asksQuestion || (looksDone && !wantsContinue) || textOnlyTurns >= 5

                    if (treatAsComplete) {
                        finished = true
                        continue
                    }
                    injectAuto(
                        threadId, taskId,
                        "Continue. If more work remains, call the next tool. If the task is complete, call core_finish_task."
                    )
                    continue
                }
                textOnlyTurns = 0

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
                            reasoning = null,
                            toolCallId = tc.id,
                            toolCallsJson = null,
                            parentMessageId = assistantId,
                            taskId = taskId,
                            seq = db.messageDao().nextSeq(threadId),
                            createdAt = System.currentTimeMillis(),
                        )
                    )
                    if (tc.name == "core.finish_task" && result.isSuccess) {
                        val reportJson = result.asText()
                        db.threadDao().updateReport(threadId, truncate(reportJson, 20_000))
                        insertVisibleReport(threadId, taskId, reportJson)
                        finished = true
                        break
                    }
                }
            }
            val finalStatus = if (finished) ThreadStatus.DONE else ThreadStatus.WAITING_ON_YOU
            db.threadDao().updateStatus(threadId, finalStatus)
            setRunState(threadId, RunState(threadId, taskId, false, totalTurns, null))
            onEvent(OrchestratorEvent.Completed(totalTurns))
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

        /* The gate: a tool that changes things for real waits here for the user.
           The loop is suspended — isRunning stays true — until the card in the
           chat answers. The finally drops the request on every exit path, so a
           cancelled run cannot leave a card behind, and CancellationException
           propagates out of withTimeoutOrNull as it should. */
        if (tool.approvalRequired) {
            val approvalId = UUID.randomUUID().toString()
            val waiter = CompletableDeferred<Boolean>()
            approvalWaiters[approvalId] = waiter
            _pendingApprovals.update {
                it + (
                    approvalId to PendingApproval(
                        id = approvalId,
                        toolId = tool.id,
                        argsJson = truncate(tc.argumentsJson, 400),
                        reason = "This tool writes to your project folder and needs your approval first.",
                    )
                )
            }
            onEvent(OrchestratorEvent.ApprovalRequested(approvalId, tool.id))
            val approved: Boolean? = try {
                withTimeoutOrNull(APPROVAL_TIMEOUT_MS) { waiter.await() }
            } finally {
                approvalWaiters.remove(approvalId)
                _pendingApprovals.update { it - approvalId }
            }
            onEvent(OrchestratorEvent.ApprovalResolved(approvalId, approved == true))
            if (approved != true) {
                onEvent(OrchestratorEvent.ToolCallFinished(tool.id, false, 0L))
                return ToolResult.Error(
                    if (approved == null) "approval timed out for ${tool.id}"
                    else "user denied: ${tool.id}"
                )
            }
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
            moduleRegistry = moduleRegistry,
            moduleLogStore = moduleLogStore,
            appContext = appContext,
            runWorker = { workerId -> run(workerId) { } },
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
        compaction: CompactionRecord? = null,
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
            appendLine("# Autonomy")
            appendLine("- Work autonomously. Do not stop between steps to ask \"should I continue?\" — just continue.")
            appendLine("- Only stop by calling core_finish_task (task complete) or by asking a specific question the user must answer. If asking, do NOT call core_finish_task.")
            appendLine("- IMPORTANT: you MUST call core_finish_task when the task is complete. Without it the user sees your last text message and no completion marker. The finish_task report is what the user sees as the answer.")
            appendLine("- If a file is too large for one message, call core_append_file repeatedly in the same run (~5,000 chars per call is safe).")
            appendLine("- The app may nudge you with \"[auto] Continue.\" if you paused without finishing — pick up where you left off or call core_finish_task.")
            appendLine()
            appendLine("# Threads and workers")
            appendLine("- You can delegate a self-contained subtask to a fresh context window with core_spawn_worker. It creates a WORKER thread that runs its own agent loop with its own messages, then returns a report to you (you never see its message history, only its report).")
            appendLine("- Use a worker when: (a) the subtask would flood your context (long file reads, many tool calls), (b) you want to try a plan and report back, or (c) the subtask is separable. Workers see the same project folder and tools you do.")
            appendLine("- The user can open any worker thread from the Threads list and add comments — this is how they steer a worker that went the wrong way or ask it a follow-up. When you get a report from a worker, the user may reply in that worker's thread later, which re-runs the worker with the comment appended.")
            appendLine("- Do NOT use spawn_worker for trivial tasks (one tool call). Overhead is real: a worker has a full LLM loop and its own messages. Use your own tools for anything you can do in 1–3 calls.")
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
            appendLine("# Building modules")
            appendLine("You can build small HTML/CSS/JS modules that the user opens in the Modules tab.")
            appendLine("Workflow:")
            appendLine("1. core_create_module(id) — creates modules/<id>/ in app storage. id must be lowercase, e.g. hello, notes, timer.")
            appendLine("2. core_write_module_file(id, path, content) — write manifest.json, interface.html, main.js, and any CSS/assets.")
            appendLine("3. core_install_module(id) — validates manifest + entry, installs it. It appears in the Modules tab immediately.")
            appendLine("4. core_test_module(id, wait_ms) — REQUIRED before telling the user it's done: loads the entry in a headless WebView, returns every console line and network error. Run this and fix any errors until the output looks clean.")
            appendLine("5. core_get_module_logs(id, tail) — after the user opens a module and reports issues, read what the live WebView logged (console.log/error/warn, network load errors, Harness.log).")
            appendLine("6. core_read_module_file(id, path) / core_list_module_files(id) — inspect what was written, check for empty files.")
            appendLine("7. core_uninstall_module(id) — clean slate if a module is broken beyond repair.")
            appendLine()
            appendLine("manifest.json schema: {\"manifestVersion\":1, \"id\":\"hello\", \"name\":\"Hello\", \"version\":\"1.0.0\", \"description\":\"...\", \"entry\":\"interface.html\", \"permissions\":[\"ui.toast\",\"storage.read\",\"storage.write\",\"agent.chat\"]}")
            appendLine("Allowed permissions: ui.toast (Android Toast), storage.read / storage.write (per-module key-value store), agent.chat (ask the LLM for a reply — the API key never leaves the host).")
            appendLine("Bridge available as window.Harness inside the module WebView:")
            appendLine("  Harness.moduleId() -> string")
            appendLine("  Harness.hasPermission(p) -> boolean")
            appendLine("  Harness.log(msg) — always available, goes to logcat and to the module log store")
            appendLine("  Harness.toast(msg) -> boolean — needs ui.toast")
            appendLine("  Harness.storageGet(key) -> string|null — needs storage.read")
            appendLine("  Harness.storageSet(key, value) -> boolean — needs storage.write")
            appendLine("  Harness.agentChat(prompt, requestId) -> void — needs agent.chat; reply arrives asynchronously via window.onHarnessAgentReply(requestId, ok, text)")
            appendLine()
            appendLine("Module HTML should use <script src=\"main.js\"></script> and reference assets with relative paths. Use plain HTML/CSS/JS (no build step, no npm, no bare imports).")
            appendLine("A module WebView has FULL network access via JavaScript fetch() and XMLHttpRequest — no extra permission is needed. GitHub API calls work directly: fetch('https://api.github.com/repos/...', { headers: { 'Authorization': 'token <token>' } }). CORS is enforced by the WebView; api.github.com and most public APIs accept cross-origin requests from http://127.0.0.1.")
            appendLine("Security note: do NOT put API keys or auth tokens in files inside the module folder — those files are user-visible and not secret. Store credentials via Harness.storageSet('key', value).")
            appendLine("Before finishing a module task, ALWAYS run core_test_module and inspect its output. If it says the page loaded but logged nothing, double-check interface.html is non-empty and that main.js (if any) has no syntax errors (a common cause: unmatched braces). Read the file with core_read_module_file if unsure.")
            appendLine()
            appendLine("# Three.js")
            appendLine("Use ES modules from CDN:")
            appendLine("<script type=\"module\">import * as THREE from 'https://unpkg.com/three@0.160.0/build/three.module.js';</script>")
            appendLine("Do NOT use build/three.min.js (removed in r160).")
            appendLine("If using OrbitControls, add an importmap mapping 'three' and 'three/addons/' to https://unpkg.com/three@0.160.0/.")
            appendLine("Always size the renderer to window.innerWidth/innerHeight and update on resize.")
            appendLine()
            appendLine("# Finishing")
            appendLine("When done, call core_finish_task with a concise report. The report's summary is what the user sees as your answer, so write it as a complete short answer, not a pointer.")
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
            val masterPreferences = prefs.firstOrNull { it.key == "master_preferences" }?.value
            if (!masterPreferences.isNullOrBlank()) {
                appendLine("# What the user wants from you (their standing preferences)")
                appendLine(masterPreferences)
                appendLine()
                appendLine("If the user states a preference that contradicts this document, ASK the user whether to update the master preference before changing it; do not silently rewrite it. Only call core_update_preferences after they agree.")
                appendLine()
            }
            val otherPreferences = prefs.filter { it.key != "master_preferences" }
            if (otherPreferences.isNotEmpty()) {
                appendLine("# User preferences")
                otherPreferences.forEach { appendLine("- ${it.key}: ${it.value}") }
                appendLine()
            }
            appendLine("# Available tools (call these exact underscore names)")
            appendLine(toolListText)
        }

        val raw = mutableListOf(ChatMessage(ChatMessage.Role.SYSTEM, systemPrompt))
        /* The turns already folded into the rolling summary are dropped: the
           summary stands in for them. It goes in before the tool-call repair
           below, which passes SYSTEM messages through untouched. */
        if (compaction != null) {
            raw += ChatMessage(
                ChatMessage.Role.SYSTEM,
                "# Earlier in this conversation (summary by you)\n" + compaction.summary,
            )
        }
        history.forEach { m ->
            if (compaction != null && m.seq <= compaction.coveredSeq) return@forEach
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

        val sanitized = ArrayList<ChatMessage>(raw.size)
        var i = 0
        while (i < raw.size) {
            val m = raw[i]
            when (m.role) {
                ChatMessage.Role.TOOL -> {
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

    /* Best effort: snapshotting the folder must never be the reason a run fails. */
    private suspend fun takeCheckpoint(projectId: String, folderUri: Uri?, label: String) {
        if (folderUri == null) return
        try {
            val result = checkpoints.create(
                projectId = projectId,
                folderUri = folderUri,
                safBroker = safBroker,
                label = label.ifBlank { "before this turn" },
            )
            result.onFailure { Log.w(TAG, "checkpoint skipped: ${it.message}") }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "checkpoint skipped: ${t.message}")
        }
    }

    companion object {
        private const val TAG = "Homunculi"

        /* Five minutes for the user to answer an approval card before the tool
           is given up on, so an approval nobody taps cannot hang the run. */
        private const val APPROVAL_TIMEOUT_MS = 5 * 60 * 1000L
    }
}
