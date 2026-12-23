package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FreefallDao {
    // Tasks
    @Query("SELECT * FROM tasks ORDER BY createdAt DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: Long): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Query("DELETE FROM tasks WHERE createdAt < :cutoffMs")
    suspend fun deleteTasksOlderThan(cutoffMs: Long)

    @Query("DELETE FROM tasks")
    suspend fun clearAllTasks()

    // Steps
    @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY stepIndex ASC")
    fun observeStepsForTask(taskId: Long): Flow<List<TaskStepEntity>>

    @Query("SELECT * FROM task_steps ORDER BY createdAt DESC LIMIT 100")
    fun observeRecentSteps(): Flow<List<TaskStepEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStep(step: TaskStepEntity): Long

    @Update
    suspend fun updateStep(step: TaskStepEntity)

    // Logs
    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeLogs(): Flow<List<ActionLogEntity>>

    @Insert
    suspend fun insertLog(log: ActionLogEntity)

    @Query("DELETE FROM action_logs WHERE timestamp < :cutoffMs")
    suspend fun deleteLogsOlderThan(cutoffMs: Long)

    @Query("DELETE FROM action_logs")
    suspend fun clearAllLogs()

    // Providers
    @Query("SELECT * FROM provider_configs ORDER BY CASE providerId WHEN 'gemini_builtin' THEN 0 WHEN 'demo' THEN 9 ELSE 1 END, displayName ASC")
    fun observeProviders(): Flow<List<ProviderConfigEntity>>

    @Query("SELECT * FROM provider_configs WHERE providerId = :providerId LIMIT 1")
    suspend fun getProvider(providerId: String): ProviderConfigEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProvidersIfMissing(providers: List<ProviderConfigEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProvider(provider: ProviderConfigEntity)

    @Query("UPDATE provider_configs SET totalTokensUsed = totalTokensUsed + :delta, updatedAt = :now WHERE providerId = :providerId")
    suspend fun incrementProviderTokens(providerId: String, delta: Int, now: Long = System.currentTimeMillis())

    // Exclusions
    @Query("SELECT * FROM excluded_apps ORDER BY appLabel ASC")
    fun observeExcludedApps(): Flow<List<ExcludedAppEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExcludedApp(app: ExcludedAppEntity)

    @Query("DELETE FROM excluded_apps WHERE packageName = :packageName")
    suspend fun removeExcludedApp(packageName: String)
}
