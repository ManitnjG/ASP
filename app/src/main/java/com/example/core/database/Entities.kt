package com.example.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prompt: String,
    val providerId: String,
    val modelName: String,
    val executionMode: String,
    val status: String, // RUNNING, COMPLETED, FAILED, CANCELLED, AWAITING_CONFIRMATION
    val summary: String = "",
    val isSimulated: Boolean = false,
    val totalTokens: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "task_steps",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId")]
)
data class TaskStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val stepIndex: Int,
    val commandRaw: String,
    val commandSummary: String,
    val decisionVerdict: String,
    val riskCategory: String,
    val status: String, // PLANNED, EXECUTING, VERIFIED, SKIPPED, BLOCKED, FAILED, CANCELLED
    val verificationNote: String = "",
    val latencyMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long? = null,
    val level: String, // INFO, WARN, ERROR, SAFETY
    val category: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "provider_configs")
data class ProviderConfigEntity(
    @PrimaryKey val providerId: String,
    val displayName: String,
    val baseUrl: String,
    val plannerModel: String,
    val decisionModel: String,
    val encryptedApiKey: String = "",
    val enabled: Boolean = true,
    val lastTestStatus: String = "UNTESTED", // UNTESTED, OK, FAILED
    val lastTestMessage: String = "",
    val lastLatencyMs: Long = 0L,
    val totalTokensUsed: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "excluded_apps")
data class ExcludedAppEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val excludeCapture: Boolean = true,
    val maskContent: Boolean = true,
    val addedAt: Long = System.currentTimeMillis()
)
