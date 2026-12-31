package com.aisandbox.agent

import android.content.Context
import android.util.Log
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.data.db.MessageEntity
import com.aisandbox.tools.builtin.UpdatePreferencesTool
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

/* What the distiller thinks the master preferences document should say now.
   It is only ever a PROPOSAL: nothing is written to user_preferences until the
   user accepts the card in the chat. */
@Serializable
data class PreferenceProposal(
    val proposedContent: String,
    val rationale: String = "",
)

/* End-of-chat distillation. The point is to notice the general, reusable
   preferences in a finished conversation (tone, format, length, habits) and
   offer to fold them into the one user_preferences row that the orchestrator
   injects into every system prompt. Deliberately NOT automatic: a finished run
   only shows an affordance in the chat, and the model is called when the user
   taps it. Same call shape as ContextCompactor (resolveDefaultProvider +
   streamChat + TextDelta), so there is one way to reach the model from outside
   the agent loop. */
class PreferenceDistiller(
    private val db: AppDatabase,
    private val context: Context,
) {
    /* Bounds on the input — one message, the whole transcript, how many
       messages, and the document we are willing to hand back. */
    private val perMessageCap = 2_000
    private val transcriptCap = 30_000
    private val maxMessages = 60
    private val documentCap = 12_000

    /* Proposes an updated master preferences document for one thread. A failure
       means nothing to say (NO_CHANGE, an empty answer, no default provider),
       so the caller can stay silent. Never throws — except cancellation. */
    suspend fun propose(threadId: String): Result<PreferenceProposal> {
        try {
            val transcript = transcript(db.messageDao().getByThread(threadId))
            if (transcript.isBlank()) {
                return Result.failure(IllegalStateException("nothing to distil"))
            }
            val current = db.userPreferenceDao()
                .getValue(UpdatePreferencesTool.MASTER_PREFERENCES_KEY)
                .orEmpty()
            val provider = resolveDefaultProvider(db, context)
                ?: return Result.failure(IllegalStateException("no default provider"))
            val (adapter, config, model) = provider
            val answer = ask(adapter, config, model, current, transcript)
                ?: return Result.failure(IllegalStateException("no answer from the model"))
            val proposal = parse(answer)
                ?: return Result.failure(IllegalStateException("nothing general was learned"))
            return Result.success(proposal)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "preference distil skipped: ${t.message}")
            return Result.failure(t)
        }
    }

    /* One non-streaming-visible call: the deltas are collected and thrown away,
       exactly like the compactor's summariser. */
    private suspend fun ask(
        adapter: AgentProvider,
        config: ProviderConfig,
        model: String,
        current: String,
        transcript: String,
    ): String? {
        val sb = StringBuilder()
        var failure: String? = null
        try {
            adapter.streamChat(
                config,
                model,
                listOf(
                    ChatMessage(ChatMessage.Role.SYSTEM, DISTILLER_PROMPT),
                    ChatMessage(ChatMessage.Role.USER, userPrompt(current, transcript)),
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
            Log.w(TAG, "distiller failed: ${t.message}")
            return null
        }
        if (failure != null) {
            Log.w(TAG, "distiller reported failure: $failure")
            return null
        }
        return sb.toString().trim().takeIf { it.isNotBlank() }
    }

    private fun userPrompt(current: String, transcript: String): String = buildString {
        appendLine("Current preferences document:")
        appendLine(if (current.isBlank()) "(none yet)" else current.take(documentCap))
        appendLine()
        appendLine("Conversation:")
        append(transcript)
    }

    /* The answer is a two-part reply so the card can show both the document and
       why the model thinks it is worth keeping. A model that ignores the shape
       still yields a usable document. */
    private fun parse(answer: String): PreferenceProposal? {
        val trimmed = answer.trim()
        if (trimmed.equals(NO_CHANGE, ignoreCase = true)) return null
        val at = trimmed.indexOf("DOCUMENT:", ignoreCase = true)
        if (at < 0) {
            if (trimmed.isEmpty()) return null
            return PreferenceProposal(trimmed.take(documentCap), "")
        }
        val head = trimmed.take(at).trim()
            .replaceFirst(Regex("(?i)^RATIONALE:"), "")
            .trim()
        val doc = trimmed.substring(at + "DOCUMENT:".length).trim().take(documentCap)
        if (doc.isBlank() || doc.equals(NO_CHANGE, ignoreCase = true)) return null
        return PreferenceProposal(doc, head)
    }

    /* Only what the two sides actually said: tool output is noise here, and the
       [auto] Continue nudges are not the user's words. The newest turns win
       when the transcript has to be cut, because that is where a correction
       usually lands. */
    private fun transcript(messages: List<MessageEntity>): String {
        val kept = ArrayList<String>()
        var used = 0
        for (m in messages.asReversed()) {
            if (m.role != "user" && m.role != "assistant") continue
            val body = m.content?.trim().orEmpty()
            if (body.isEmpty()) continue
            if (m.role == "user" && body.startsWith("[auto]")) continue
            val clipped =
                if (body.length <= perMessageCap) body else body.take(perMessageCap) + " …"
            val line = "[${m.role}] $clipped"
            if (kept.size >= maxMessages) break
            if (used + line.length + 1 > transcriptCap) break
            kept += line
            used += line.length + 1
        }
        return kept.asReversed().joinToString("\n")
    }

    companion object {
        private const val TAG = "Homunculi"
        private const val NO_CHANGE = "NO_CHANGE"

        private const val DISTILLER_PROMPT =
            "You maintain the user's standing preferences document for an Android coding agent. " +
                "You are given that document and a conversation that just finished. Propose an " +
                "updated version of the document that folds in general, reusable preferences you " +
                "notice in the conversation: tone, format, length, habits, anything the user asked " +
                "for more than once or corrected. Only add things that would apply to FUTURE chats " +
                "— never one-off task details, file paths or project state, and never a guess at " +
                "what the user might like. Keep the document short, and keep everything already in " +
                "it unless this conversation clearly contradicts it. If nothing general was " +
                "learned, reply exactly NO_CHANGE. Otherwise reply in exactly this shape and " +
                "nothing else:\nRATIONALE: <one or two sentences on what you folded in and why>\n" +
                "DOCUMENT:\n<the full updated document>"
    }
}
