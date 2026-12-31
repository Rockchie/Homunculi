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
    fun observeById(id: String) = db.threadDao().observeById(id)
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
