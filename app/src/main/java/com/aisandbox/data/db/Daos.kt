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
