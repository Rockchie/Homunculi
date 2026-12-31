package com.aisandbox.agent

import android.content.Context
import android.util.Log
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.data.db.MessageEntity
import com.aisandbox.security.CredentialStore
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/* What was already folded away in a thread: every message with seq <= coveredSeq is no longer sent, and `summary` stands in for all of them. One JSON file per thread beside the other app-private data — no DB migration. */
@Serializable
data class CompactionRecord(
    val coveredSeq: Long,
    val summary: String,
)

class CompactionStore(context: Context) {
    private val rootDir = File(context.filesDir, "compaction").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun get(threadId: String): CompactionRecord? {
        val file = fileFor(threadId)
        if (!file.isFile) return null
        return try {
            json.decodeFromString<CompactionRecord>(file.readText())
        } catch (_: Throwable) {
            null
        }
    }

    /* A failed write only means this thread compacts again next turn. */
    fun set(threadId: String, rec: CompactionRecord) {
        try {
            fileFor(threadId).writeText(json.encodeToString(rec))
        } catch (_: Throwable) {
            // ignore
        }
    }

    fun clear(threadId: String) {
        try {
            fileFor(threadId).delete()
        } catch (_: Throwable) {
            // ignore
        }
    }

    private fun fileFor(threadId: String) = File(rootDir, safeName(threadId) + ".json")

    private fun safeName(threadId: String) = threadId.replace(Regex("[^A-Za-z0-9._-]"), "_")
}

/* The rolling summary. Long chats used to resend every turn with only per-message truncation; instead the older turns are compressed into one summary once the uncovered history gets big, and the newest turns stay verbatim. Shared by the orchestrator (automatic) and core.compact_context (on demand) so both write the same record the same way. */
class ContextCompactor(
    private val db: AppDatabase,
    private val store: CompactionStore,
) {
    /* The history that is NOT covered yet must be both long and chatty. After a successful compaction the covered seq jumps to the last summarised message, which drops the uncovered size below the threshold again — so it cannot retrigger on every turn. */
    private val triggerChars = 40_000
    private val triggerMessages = 12
    private val keepRecent = 8

    /* Bounds for the summariser's own context: one message, the whole transcript, and the summary it is asked to extend. */
    private val perMessageCap = 4_000
    private val transcriptCap = 60_000
    private val previousSummaryCap = 8_000

    /* Returns how many messages were folded away, 0 when nothing happened. Never throws (except cancellation): compaction is an optimisation and must not be able to break a normal run. */
    suspend fun compact(
        threadId: String,
        taskId: String?,
        adapter: AgentProvider,
        config: ProviderConfig,
        model: String,
        force: Boolean = false,
    ): Int {
        try {
            val record = store.get(threadId)
            val covered = record?.coveredSeq ?: 0L
            val uncovered = db.messageDao().getByThread(threadId).filter { it.seq > covered }
            if (uncovered.isEmpty()) return 0

            val chars = uncovered.sumOf { (it.content?.length ?: 0) + (it.reasoning?.length ?: 0) }
            val triggered = uncovered.size >= triggerMessages && chars >= triggerChars
            if (!force && !triggered) return 0

            /* Always keep a tail verbatim: the newest turns are what the model is actually working on. */
            val keep = if (force) 1 else keepRecent
            if (uncovered.size <= keep) return 0

            val target = uncovered.dropLast(keep)
            val transcript = transcript(target, record?.summary)
            if (transcript.isBlank()) return 0

            val summary = summarise(adapter, config, model, transcript) ?: return 0

            store.set(threadId, CompactionRecord(coveredSeq = target.last().seq, summary = summary))
            insertMarker(threadId, taskId, target.size)
            Log.i(
                TAG,
                "compacted thread=$threadId messages=${target.size} " +
                    "coveredSeq=${target.last().seq} chars=$chars summary=${summary.length}",
            )
            return target.size
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "compaction skipped: ${t.message}")
            return 0
        }
    }

    private suspend fun summarise(
        adapter: AgentProvider,
        config: ProviderConfig,
        model: String,
        transcript: String,
    ): String? {
        val sb = StringBuilder()
        var failure: String? = null
        try {
            adapter.streamChat(
                config,
                model,
                listOf(
                    ChatMessage(ChatMessage.Role.SYSTEM, SUMMARISER_PROMPT),
                    ChatMessage(ChatMessage.Role.USER, transcript),
                ),
                emptyList(),
            ) { event ->
                when (event) {
                    is ProviderEvent.TextDelta -> sb.append(event.delta)
                    is ProviderEvent.Failed -> failure = event.error
                    else -> Unit
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "summariser failed: ${t.message}")
            return null
        }
        if (failure != null) {
            Log.w(TAG, "summariser reported failure: $failure")
            return null
        }
        return sb.toString().trim().takeIf { it.isNotBlank() }
    }

    private fun transcript(messages: List<MessageEntity>, previous: String?): String {
        val sb = StringBuilder()
        if (!previous.isNullOrBlank()) {
            sb.appendLine("Summary of everything before this point:")
            sb.appendLine(
                if (previous.length <= previousSummaryCap) previous
                else previous.take(previousSummaryCap) + " …"
            )
            sb.appendLine()
        }
        sb.appendLine("New messages to fold in:")
        for (m in messages) {
            val body = m.content?.trim().orEmpty()
            if (body.isEmpty()) continue
            val clipped =
                if (body.length <= perMessageCap) body else body.take(perMessageCap) + " …"
            val line = "[${m.role}] $clipped"
            if (sb.length + line.length + 1 > transcriptCap) break
            sb.appendLine(line)
        }
        return sb.toString().trim()
    }

    /* Same shape as the orchestrator's insertVisibleReport: an assistant message so the user can see that the older turns were folded away. */
    private suspend fun insertMarker(threadId: String, taskId: String?, count: Int) {
        db.messageDao().insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                threadId = threadId,
                role = "assistant",
                content = "♻︎ Context compacted — earlier turns summarised ($count messages)",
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

    companion object {
        private const val TAG = "Homunculi"

        private const val SUMMARISER_PROMPT =
            "You compress conversations. You are given the older part of a chat between a user " +
                "and an Android coding agent that has tools for files, previews and modules. " +
                "Rewrite it as compact notes the agent can rely on later: what the user asked for, " +
                "decisions made, files created or edited (with paths), tool results that still " +
                "matter, open questions and next steps. Keep concrete names, paths, ids and " +
                "numbers. Drop greetings, repetition and dead ends. Write plain prose and short " +
                "bullets, no preamble, and do not invent anything that is not in the transcript."
    }
}

/* The wiring AgentOrchestrator does, so a tool can reach the model without a reference to the orchestrator (ToolContext carries no provider factory). */
suspend fun resolveDefaultProvider(
    db: AppDatabase,
    context: Context,
): Triple<AgentProvider, ProviderConfig, String>? {
    val agent = db.agentDao().getDefault() ?: return null
    val provider = db.providerConfigDao().getById(agent.providerId) ?: return null
    val apiKey = CredentialStore(context).get(provider.apiKeyRef) ?: return null
    val adapter = try {
        ProviderFactory().create(provider.providerType)
    } catch (_: Throwable) {
        return null
    }
    val config = ProviderConfig(
        id = provider.id,
        displayName = provider.displayName,
        baseUrl = provider.baseUrl,
        apiKey = apiKey,
        defaultModel = provider.defaultModel,
        extraHeaders = parseExtraHeaders(provider.extraHeadersJson),
    )
    return Triple(adapter, config, agent.model)
}

private fun parseExtraHeaders(s: String?): Map<String, String> {
    if (s.isNullOrBlank()) return emptyMap()
    return try {
        Json { ignoreUnknownKeys = true }
            .decodeFromString<Map<String, String>>(s)
    } catch (_: Throwable) {
        emptyMap()
    }
}
