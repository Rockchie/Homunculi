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

    @Query("SELECT * FROM threads WHERE projectId = :projectId ORDER BY createdAt ASC")
    fun observeAllForProject(projectId: String): Flow<List<ThreadEntity>>

    /* One thread, watched. The workspace screen used to read its thread once in
       init, so status (and the Done/Paused line) never updated live. */
    @Query("SELECT * FROM threads WHERE id = :id")
    fun observeById(id: String): Flow<ThreadEntity?>

    @Query("SELECT * FROM threads WHERE projectId = :projectId")
    suspend fun getAllForProject(projectId: String): List<ThreadEntity>

    @Query("SELECT * FROM threads WHERE id = :id")
    suspend fun getById(id: String): ThreadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(thread: ThreadEntity)

    @Query("UPDATE threads SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun updateStatus(id: String, status: ThreadStatus, now: Long = System.currentTimeMillis())

    @Query("UPDATE threads SET report = :report, updatedAt = :now WHERE id = :id")
    suspend fun updateReport(id: String, report: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE threads SET title = :title, updatedAt = :now WHERE id = :id")
    suspend fun updateTitle(id: String, title: String, now: Long = System.currentTimeMillis())

    @Delete suspend fun delete(thread: ThreadEntity)
}

@Dao
interface MessageDao {
    @Query(
        "SELECT id, threadId, role, substr(content, 1, 8000) AS content, " +
        "substr(reasoning, 1, 8000) AS reasoning, " +
        "toolCallId, substr(toolCallsJson, 1, 4000) AS toolCallsJson, " +
        "parentMessageId, taskId, seq, createdAt " +
        "FROM messages WHERE threadId = :threadId ORDER BY seq ASC"
    )
    fun observeByThread(threadId: String): Flow<List<MessageEntity>>

    @Query(
        "SELECT id, threadId, role, substr(content, 1, 100000) AS content, " +
        "substr(reasoning, 1, 100000) AS reasoning, " +
        "toolCallId, substr(toolCallsJson, 1, 200000) AS toolCallsJson, " +
        "parentMessageId, taskId, seq, createdAt " +
        "FROM messages WHERE threadId = :threadId ORDER BY seq ASC"
    )
    suspend fun getByThread(threadId: String): List<MessageEntity>

    @Query("SELECT COALESCE(MAX(seq), 0) + 1 FROM messages WHERE threadId = :threadId")
    suspend fun nextSeq(threadId: String): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(message: MessageEntity)

    @Query("DELETE FROM messages WHERE content IS NOT NULL AND length(content) > 500000")
    suspend fun deleteOversizedMessages()

    @Query("UPDATE messages SET toolCallsJson = NULL WHERE toolCallsJson IS NOT NULL AND length(toolCallsJson) > 200000")
    suspend fun clearHugeToolCalls()

    @Query("DELETE FROM messages WHERE role = 'tool' AND parentMessageId IN (SELECT id FROM messages WHERE role = 'assistant' AND toolCallsJson IS NULL)")
    suspend fun deleteOrphanToolMessages()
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
    @Query("SELECT * FROM agents")
    suspend fun getAllOnce(): List<AgentEntity>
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
