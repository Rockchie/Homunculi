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
    val reasoning: String? = null,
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
