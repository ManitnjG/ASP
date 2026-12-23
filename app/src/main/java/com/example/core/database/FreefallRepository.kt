package com.example.core.database

import com.example.core.model.ProviderType
import com.example.core.security.KeyVault
import kotlinx.coroutines.flow.Flow

class FreefallRepository(
    private val dao: FreefallDao,
    private val keyVault: KeyVault
) {
    val tasks: Flow<List<TaskEntity>> = dao.observeTasks()
    val recentSteps: Flow<List<TaskStepEntity>> = dao.observeRecentSteps()
    val logs: Flow<List<ActionLogEntity>> = dao.observeLogs()
    val providers: Flow<List<ProviderConfigEntity>> = dao.observeProviders()
    val excludedApps: Flow<List<ExcludedAppEntity>> = dao.observeExcludedApps()

    fun observeStepsForTask(taskId: Long): Flow<List<TaskStepEntity>> =
        dao.observeStepsForTask(taskId)

    suspend fun ensureDefaultsSeeded() {
        val defaultProviders = ProviderType.entries.map { type ->
            ProviderConfigEntity(
                providerId = type.id,
                displayName = type.displayName,
                baseUrl = type.defaultBaseUrl,
                plannerModel = type.defaultPlannerModel,
                decisionModel = type.defaultDecisionModel,
                enabled = true,
                lastTestStatus = if (type == ProviderType.DEMO) "OK" else "UNTESTED",
                lastTestMessage = if (type == ProviderType.DEMO) "Offline sandbox ready" else ""
            )
        }
        dao.insertProvidersIfMissing(defaultProviders)
    }

    suspend fun seedInitialExclusionsIfNeeded(alreadySeeded: Boolean) {
        if (alreadySeeded) return
        dao.upsertExcludedApp(
            ExcludedAppEntity("com.google.android.apps.walletnfcrel", "Google Wallet", true, true)
        )
        dao.upsertExcludedApp(
            ExcludedAppEntity("com.android.keychain", "Android Keychain", true, true)
        )
    }

    suspend fun createTask(task: TaskEntity): Long = dao.insertTask(task)
    suspend fun updateTask(task: TaskEntity) = dao.updateTask(task)
    suspend fun getTask(id: Long): TaskEntity? = dao.getTaskById(id)
    suspend fun deleteTask(id: Long) = dao.deleteTaskById(id)

    suspend fun addStep(step: TaskStepEntity): Long = dao.insertStep(step)
    suspend fun updateStep(step: TaskStepEntity) = dao.updateStep(step)

    suspend fun log(level: String, category: String, message: String, taskId: Long? = null) {
        dao.insertLog(
            ActionLogEntity(
                taskId = taskId,
                level = level,
                category = category,
                message = message
            )
        )
    }

    suspend fun getProvider(providerId: String): ProviderConfigEntity? =
        dao.getProvider(providerId)

    suspend fun saveProvider(
        provider: ProviderConfigEntity,
        plainApiKeyUpdate: String? = null
    ) {
        val finalEncryptedKey = when {
            plainApiKeyUpdate == null -> provider.encryptedApiKey
            plainApiKeyUpdate.isBlank() -> ""
            else -> keyVault.encrypt(plainApiKeyUpdate.trim())
        }
        dao.upsertProvider(
            provider.copy(
                encryptedApiKey = finalEncryptedKey,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun decryptApiKey(provider: ProviderConfigEntity): String =
        keyVault.decrypt(provider.encryptedApiKey)

    suspend fun recordTokenUsage(providerId: String, tokens: Int) {
        if (tokens > 0) dao.incrementProviderTokens(providerId, tokens)
    }

    suspend fun addExcludedApp(packageName: String, label: String, excludeCapture: Boolean = true, maskContent: Boolean = true) {
        dao.upsertExcludedApp(
            ExcludedAppEntity(
                packageName = packageName.trim(),
                appLabel = label.trim().ifEmpty { packageName.trim() },
                excludeCapture = excludeCapture,
                maskContent = maskContent
            )
        )
    }

    suspend fun removeExcludedApp(packageName: String) = dao.removeExcludedApp(packageName)

    suspend fun applyRetentionPolicy(retentionDays: Int) {
        if (retentionDays <= 0) return
        val cutoff = System.currentTimeMillis() - (retentionDays * 86_400_000L)
        dao.deleteTasksOlderThan(cutoff)
        dao.deleteLogsOlderThan(cutoff)
    }

    suspend fun clearHistory() {
        dao.clearAllTasks()
        dao.clearAllLogs()
    }
}
