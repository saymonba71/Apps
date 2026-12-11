package com.smfta.appsbuild.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<ProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("UPDATE projects SET name = :newName WHERE id = :id")
    suspend fun rename(id: String, newName: String)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface BuildDao {
    @Query("SELECT * FROM builds ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<BuildEntity>>

    @Query("SELECT * FROM builds ORDER BY startedAt DESC")
    suspend fun getAllOnce(): List<BuildEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(build: BuildEntity)

    @Query("UPDATE builds SET status = :status, logs = :logs, errorSummary = :errorSummary, completedAt = :completedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, logs: String, errorSummary: String, completedAt: Long)
}

@Dao
interface ArtifactDao {
    @Query("SELECT * FROM artifacts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ArtifactEntity>>

    @Query("SELECT * FROM artifacts ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<ArtifactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(artifact: ArtifactEntity)

    @Query("DELETE FROM artifacts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<NotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: NotificationEntity)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllRead()
}

@Dao
interface BuildQueueDao {
    @Query("SELECT * FROM build_queue ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<BuildQueueEntity>>

    @Query("SELECT * FROM build_queue WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BuildQueueEntity?

    @Query("SELECT * FROM build_queue ORDER BY createdAt ASC")
    suspend fun getAllOnce(): List<BuildQueueEntity>

    @Query("SELECT * FROM build_queue WHERE status = 'QUEUED' ORDER BY createdAt ASC LIMIT 1")
    suspend fun getNextQueued(): BuildQueueEntity?

    @Query("UPDATE build_queue SET status = 'SCHEDULED', errorMessage = '', updatedAt = :now WHERE id = :id AND status = 'QUEUED'")
    suspend fun claimForScheduling(id: String, now: Long = System.currentTimeMillis()): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: BuildQueueEntity)

    @Query("UPDATE build_queue SET status = :status, runId = :runId, errorMessage = :error, updatedAt = :now WHERE id = :id")
    suspend fun updateState(id: String, status: String, runId: Long, error: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM build_queue WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RepairPatchDao {
    @Query("SELECT * FROM repair_patches ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<RepairPatchEntity>>

    @Query("SELECT * FROM repair_patches ORDER BY createdAt DESC LIMIT 1")
    suspend fun latest(): RepairPatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RepairPatchEntity)
}

@Dao
interface AiProviderDao {
    @Query("SELECT * FROM ai_providers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AiProviderEntity>>

    @Query("SELECT * FROM ai_providers ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<AiProviderEntity>

    @Query("SELECT * FROM ai_providers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AiProviderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AiProviderEntity)

    @Query("DELETE FROM ai_providers WHERE id = :id")
    suspend fun deleteById(id: String)
}
