#!/usr/bin/env bash
set -euo pipefail

mkdir -p app/src/main/java/com/aisandbox/{data/db,security,agent}

cat > app/src/main/java/com/aisandbox/AiSandboxApp.kt <<'EOF'
package com.aisandbox

import android.app.Application

class AiSandboxApp : Application()
EOF

cat > app/src/main/java/com/aisandbox/MainActivity.kt <<'EOF'
package com.aisandbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Homunculi bootstrap")
                    }
                }
            }
        }
    }
}
EOF

cat > app/src/main/java/com/aisandbox/data/db/Entities.kt <<'EOF'
package com.aisandbox.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ThreadKind { ROOT, CHANNEL, WORKER }
enum class ThreadStatus { IDLE, RUNNING, WAITING_ON_YOU, DONE, FAILED, CANCELLED }

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val instructions: String,
    val folderUri: String?,
    val rootThreadId: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "threads",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class, parentColumns = ["id"],
        childColumns = ["projectId"], onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("projectId"), Index("parentThreadId")],
)
data class ThreadEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val kind: ThreadKind,
    val parentThreadId: String?,
    val parentMessageId: String?,
    val task: String?,
    val status: ThreadStatus,
    val report: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(
        entity = ThreadEntity::class, parentColumns = ["id"],
        childColumns = ["threadId"], onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("threadId")],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val role: String,
    val content: String?,
    val toolCallId: String?,
    val toolCallsJson: String?,
    val parentMessageId: String?,
    val taskId: String?,
    val seq: Long,
    val createdAt: Long,
)

@Entity(tableName = "providers")
data class ProviderConfigEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val providerType: String,
    val baseUrl: String,
    val apiKeyRef: String,
    val defaultModel: String,
    val extraHeadersJson: String?,
    val enabled: Boolean,
    val createdAt: Long,
)

@Entity(
    tableName = "agents",
    foreignKeys = [ForeignKey(
        entity = ProviderConfigEntity::class, parentColumns = ["id"],
        childColumns = ["providerId"], onDelete = ForeignKey.RESTRICT,
    )],
    indices = [Index("providerId")],
)
data class AgentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val providerId: String,
    val model: String,
    val systemPrompt: String,
    val temperature: Float?,
    val allowedCapabilitiesJson: String,
    val contextLimit: Int?,
    val maxTurns: Int,
    val isDefault: Boolean,
    val createdAt: Long,
)

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long,
)

@Entity(tableName = "project_memory")
data class ProjectMemoryEntity(
    @PrimaryKey val projectId: String,
    val content: String,
    val updatedAt: Long,
)

@Entity(tableName = "tool_usage_events", indices = [Index("taskId"), Index("toolId")])
data class ToolUsageEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: String,
    val threadId: String,
    val projectId: String,
    val agentId: String,
    val toolId: String,
    val argsJson: String,
    val durationMs: Long,
    val success: Boolean,
    val error: String?,
    val createdAt: Long,
)
EOF

cat > app/src/main/java/com/aisandbox/data/db/Daos.kt <<'EOF'
package com.aisandbox.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProjectEntity>>
    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getById(id: String): ProjectEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(project: ProjectEntity)
    @Update suspend fun update(project: ProjectEntity)
    @Delete suspend fun delete(project: ProjectEntity)
}

@Dao
interface ThreadDao {
    @Query("SELECT * FROM threads WHERE projectId = :projectId AND kind != 'WORKER' ORDER BY updatedAt DESC")
    fun observeVisibleForProject(projectId: String): Flow<List<ThreadEntity>>
    @Query("SELECT * FROM threads WHERE projectId = :projectId")
    suspend fun getAllForProject(projectId: String): List<ThreadEntity>
    @Query("SELECT * FROM threads WHERE id = :id")
    suspend fun getById(id: String): ThreadEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(thread: ThreadEntity)
    @Query("UPDATE threads SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun updateStatus(id: String, status: ThreadStatus, now: Long = System.currentTimeMillis())
    @Query("UPDATE threads SET report = :report, updatedAt = :now WHERE id = :id")
    suspend fun updateReport(id: String, report: String, now: Long = System.currentTimeMillis())
    @Delete suspend fun delete(thread: ThreadEntity)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE threadId = :threadId ORDER BY seq ASC")
    fun observeByThread(threadId: String): Flow<List<MessageEntity>>
    @Query("SELECT * FROM messages WHERE threadId = :threadId ORDER BY seq ASC")
    suspend fun getByThread(threadId: String): List<MessageEntity>
    @Query("SELECT COALESCE(MAX(seq), 0) + 1 FROM messages WHERE threadId = :threadId")
    suspend fun nextSeq(threadId: String): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(message: MessageEntity)
}

@Dao
interface ProviderConfigDao {
    @Query("SELECT * FROM providers ORDER BY displayName ASC")
    fun observeAll(): Flow<List<ProviderConfigEntity>>
    @Query("SELECT * FROM providers WHERE id = :id")
    suspend fun getById(id: String): ProviderConfigEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(provider: ProviderConfigEntity)
    @Delete suspend fun delete(provider: ProviderConfigEntity)
}

@Dao
interface AgentDao {
    @Query("SELECT * FROM agents ORDER BY name ASC")
    fun observeAll(): Flow<List<AgentEntity>>
    @Query("SELECT * FROM agents WHERE id = :id")
    suspend fun getById(id: String): AgentEntity?
    @Query("SELECT * FROM agents WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): AgentEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(agent: AgentEntity)
    @Delete suspend fun delete(agent: AgentEntity)
}

@Dao
interface UserPreferenceDao {
    @Query("SELECT * FROM user_preferences") suspend fun getAll(): List<UserPreferenceEntity>
    @Query("SELECT value FROM user_preferences WHERE `key` = :key") suspend fun getValue(key: String): String?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(pref: UserPreferenceEntity)
    @Query("DELETE FROM user_preferences WHERE `key` = :key") suspend fun delete(key: String)
}

@Dao
interface ProjectMemoryDao {
    @Query("SELECT * FROM project_memory WHERE projectId = :projectId")
    suspend fun get(projectId: String): ProjectMemoryEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(memory: ProjectMemoryEntity)
}

@Dao
interface ToolUsageDao {
    @Insert suspend fun insert(event: ToolUsageEventEntity)
}
EOF

cat > app/src/main/java/com/aisandbox/data/db/AppDatabase.kt <<'EOF'
package com.aisandbox.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter fun threadKindToString(v: ThreadKind): String = v.name
    @TypeConverter fun stringToThreadKind(v: String): ThreadKind = ThreadKind.valueOf(v)
    @TypeConverter fun threadStatusToString(v: ThreadStatus): String = v.name
    @TypeConverter fun stringToThreadStatus(v: String): ThreadStatus = ThreadStatus.valueOf(v)
}

@Database(
    entities = [
        ProjectEntity::class, ThreadEntity::class, MessageEntity::class,
        ProviderConfigEntity::class, AgentEntity::class,
        UserPreferenceEntity::class, ProjectMemoryEntity::class, ToolUsageEventEntity::class,
    ],
    version = 1, exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun threadDao(): ThreadDao
    abstract fun messageDao(): MessageDao
    abstract fun providerConfigDao(): ProviderConfigDao
    abstract fun agentDao(): AgentDao
    abstract fun userPreferenceDao(): UserPreferenceDao
    abstract fun projectMemoryDao(): ProjectMemoryDao
    abstract fun toolUsageDao(): ToolUsageDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "homunculi.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
EOF

cat > app/src/main/java/com/aisandbox/data/Repositories.kt <<'EOF'
package com.aisandbox.data

import com.aisandbox.data.db.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ProjectRepository(private val db: AppDatabase) {
    fun observeAll(): Flow<List<ProjectEntity>> = db.projectDao().observeAll()
    suspend fun getById(id: String): ProjectEntity? = db.projectDao().getById(id)

    suspend fun create(name: String, instructions: String): ProjectEntity {
        val now = System.currentTimeMillis()
        val projectId = UUID.randomUUID().toString()
        val rootThreadId = UUID.randomUUID().toString()
        val project = ProjectEntity(
            id = projectId, name = name, instructions = instructions,
            folderUri = null, rootThreadId = rootThreadId, createdAt = now, updatedAt = now,
        )
        val rootThread = ThreadEntity(
            id = rootThreadId, projectId = projectId, title = name,
            kind = ThreadKind.ROOT, parentThreadId = null, parentMessageId = null,
            task = null, status = ThreadStatus.IDLE, report = null,
            createdAt = now, updatedAt = now,
        )
        db.projectDao().insert(project)
        db.threadDao().insert(rootThread)
        return project
    }

    suspend fun setFolder(projectId: String, folderUri: String) {
        val p = db.projectDao().getById(projectId) ?: return
        db.projectDao().update(p.copy(folderUri = folderUri, updatedAt = System.currentTimeMillis()))
    }
}

class ThreadRepository(private val db: AppDatabase) {
    fun observeVisible(projectId: String) = db.threadDao().observeVisibleForProject(projectId)
    suspend fun getById(id: String) = db.threadDao().getById(id)
}

class ProjectMemoryRepository(private val db: AppDatabase) {
    suspend fun get(projectId: String): ProjectMemoryEntity? = db.projectMemoryDao().get(projectId)
    suspend fun set(projectId: String, content: String) {
        db.projectMemoryDao().upsert(ProjectMemoryEntity(projectId, content, System.currentTimeMillis()))
    }
}

class ToolUsageRepository(private val db: AppDatabase) {
    suspend fun log(
        taskId: String, threadId: String, projectId: String, agentId: String,
        toolId: String, argsJson: String, durationMs: Long, success: Boolean, error: String?,
    ) {
        db.toolUsageDao().insert(ToolUsageEventEntity(
            taskId = taskId, threadId = threadId, projectId = projectId, agentId = agentId,
            toolId = toolId, argsJson = argsJson, durationMs = durationMs,
            success = success, error = error, createdAt = System.currentTimeMillis(),
        ))
    }
}
EOF

cat > app/src/main/java/com/aisandbox/security/CredentialStore.kt <<'EOF'
package com.aisandbox.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class CredentialStore(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context, "homunculi_credentials", masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun put(ref: String, value: String) = prefs.edit().putString(ref, value).apply()
    fun get(ref: String): String? = prefs.getString(ref, null)
    fun delete(ref: String) = prefs.edit().remove(ref).apply()
    fun has(ref: String): Boolean = prefs.contains(ref)
}
EOF

cat > app/src/main/java/com/aisandbox/agent/AgentProvider.kt <<'EOF'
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
EOF

cat > app/src/main/java/com/aisandbox/agent/OpenAiCompatibleProvider.kt <<'EOF'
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
            val listener = object : EventSourceListener() {
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    if (data == "[DONE]") {
                        val calls = toolAccum.values.map { it.toToolCall() }
                        if (calls.isNotEmpty()) onEvent(ProviderEvent.ToolCallsComplete(calls))
                        onEvent(ProviderEvent.Completed(null))
                        if (cont.isActive) cont.resume(Unit)
                        return
                    }
                    try { handleChunk(data, toolAccum, onEvent) }
                    catch (t: Throwable) { onEvent(ProviderEvent.Failed("chunk parse: ${t.message}")) }
                }
                override fun onClosed(eventSource: EventSource) {
                    val calls = toolAccum.values.map { it.toToolCall() }
                    if (calls.isNotEmpty()) onEvent(ProviderEvent.ToolCallsComplete(calls))
                    if (cont.isActive) cont.resume(Unit)
                }
                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    val msg = buildString {
                        append(t?.message ?: "network failure")
                        response?.let { append(" (HTTP ${it.code})") }
                    }
                    onEvent(ProviderEvent.Failed(msg))
                    if (cont.isActive) cont.resumeWithException(IllegalStateException(msg))
                }
            }
            val es = EventSources.createFactory(client).newEventSource(req, listener)
            cont.invokeOnCancellation { es.cancel() }
        }
    }

    private fun buildChatBody(model: String, messages: List<ChatMessage>, tools: List<ToolSchema>): String {
        val root = buildJsonObject {
            put("model", model)
            put("stream", true)
            put("messages", buildJsonArray {
                messages.forEach { m ->
                    add(buildJsonObject {
                        put("role", m.role.name.lowercase())
                        m.content?.let { put("content", it) }
                        if (m.toolCallId != null) put("tool_call_id", m.toolCallId)
                        if (m.toolCalls.isNotEmpty()) {
                            put("tool_calls", buildJsonArray {
                                m.toolCalls.forEach { tc ->
                                    add(buildJsonObject {
                                        put("id", tc.id)
                                        put("type", "function")
                                        put("function", buildJsonObject {
                                            put("name", tc.name)
                                            put("arguments", tc.argumentsJson)
                                        })
                                    })
                                }
                            })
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
                                put("name", t.name)
                                put("description", t.description)
                                put("parameters", json.parseToJsonElement(t.parametersJson))
                            })
                        })
                    }
                })
            }
        }
        return root.toString()
    }

    private fun handleChunk(data: String, toolAccum: MutableMap<Int, MutableToolCall>, onEvent: (ProviderEvent) -> Unit) {
        val root = json.parseToJsonElement(data).jsonObject
        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return
        val delta = choice["delta"]?.jsonObject ?: return

        delta["content"]?.jsonPrimitive?.contentOrNull?.let { text ->
            if (text.isNotEmpty()) onEvent(ProviderEvent.TextDelta(text))
        }
        delta["tool_calls"]?.jsonArray?.forEach { el ->
            val tc = el.jsonObject
            val index = tc["index"]?.jsonPrimitive?.int ?: return@forEach
            val slot = toolAccum.getOrPut(index) { MutableToolCall() }
            tc["id"]?.jsonPrimitive?.contentOrNull?.let { slot.id = it }
            tc["function"]?.jsonObject?.let { fn ->
                fn["name"]?.jsonPrimitive?.contentOrNull?.let { slot.name += it }
                fn["arguments"]?.jsonPrimitive?.contentOrNull?.let { slot.args += it }
            }
        }
    }

    private class MutableToolCall {
        var id: String = ""
        var name: String = ""
        var args: String = ""
        fun toToolCall() = ToolCall(
            id = id.ifEmpty { "call_${name}_${args.hashCode()}" },
            name = name,
            argumentsJson = args.ifEmpty { "{}" },
        )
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
EOF

cat > app/src/main/java/com/aisandbox/agent/ProviderFactory.kt <<'EOF'
package com.aisandbox.agent

class ProviderFactory {
    private val openAiCompatible = OpenAiCompatibleProvider()
    fun create(providerType: String): AgentProvider = when (providerType) {
        "openai-compatible", "openrouter", "9router", "openai" -> openAiCompatible
        else -> throw IllegalArgumentException("Unknown provider type: $providerType")
    }
}
EOF

cat > app/src/main/java/com/aisandbox/agent/OrchestratorEvent.kt <<'EOF'
package com.aisandbox.agent

sealed interface OrchestratorEvent {
    data class TurnStarted(val turn: Int) : OrchestratorEvent
    data class TextDelta(val delta: String) : OrchestratorEvent
    data class ToolCallStarted(val toolId: String, val argsJson: String) : OrchestratorEvent
    data class ToolCallFinished(val toolId: String, val success: Boolean, val durationMs: Long) : OrchestratorEvent
    data class Error(val message: String) : OrchestratorEvent
    data class Completed(val turns: Int) : OrchestratorEvent
}
EOF

echo "bootstrap-2 complete."
