package com.example.core.firebase

import android.content.Context
import com.example.R
import com.example.core.database.ExcludedAppEntity
import com.example.core.database.TaskEntity
import com.example.core.datastore.FreefallSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FreefallCloudRepository(
    private val firestore: FirebaseFirestore
) {
    private val allowedExecutionModes = setOf("GUIDE", "DRY_RUN", "BACKGROUND", "DRIVE")
    private val allowedStatuses = setOf("RUNNING", "COMPLETED", "FAILED", "CANCELLED", "AWAITING_CONFIRMATION")
    private val allowedLanguages = setOf("en", "ta", "hi", "te", "ml", "kn")
    private val allowedVoiceModes = setOf("TAP_TO_TALK", "HOLD_TO_TALK", "PUSH_TO_TALK", "LIVE_CONTINUOUS")

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Authentication required to sync with Firestore.")

    private fun tasksCollection(uid: String) =
        firestore.collection("users").document(uid).collection("tasks")

    private fun exclusionsCollection(uid: String) =
        firestore.collection("users").document(uid).collection("exclusions")

    private fun preferencesCollection(uid: String) =
        firestore.collection("users").document(uid).collection("preferences")

    fun observeTasks(uid: String): Flow<List<CloudTask>> {
        val path = "users/$uid/tasks"
        return tasksCollection(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(CloudTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { error ->
                val cause = if (error is CancellationException) error.cause else error
                if (cause is FirebaseFirestoreException) {
                    handleFirestoreError(cause, OperationType.LIST, path)
                } else if (error is CancellationException) {
                    throw error
                } else {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
            }
    }

    fun observeExclusions(uid: String): Flow<List<CloudExclusion>> {
        val path = "users/$uid/exclusions"
        return exclusionsCollection(uid)
            .limit(100)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(CloudExclusion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { error ->
                val cause = if (error is CancellationException) error.cause else error
                if (cause is FirebaseFirestoreException) {
                    handleFirestoreError(cause, OperationType.LIST, path)
                } else if (error is CancellationException) {
                    throw error
                } else {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
            }
    }

    suspend fun upsertTask(task: TaskEntity): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docId = sanitizeDocId("task_${task.id}")
        val path = "users/$uid/tasks/$docId"
        val docRef = tasksCollection(uid).document(docId)
        val safeStatus = task.status.takeIf { it in allowedStatuses } ?: "RUNNING"
        val safeSummary = task.summary.take(1000)
        val safeTokens = task.totalTokens.coerceIn(0, 10_000_000)

        try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeMode = task.executionMode.takeIf { it in allowedExecutionModes } ?: "DRY_RUN"
                val data = mapOf(
                    "userId" to uid,
                    "prompt" to task.prompt.trim().ifEmpty { "Freefall task" }.take(1000),
                    "providerId" to task.providerId.ifEmpty { "gemini_builtin" }.take(64),
                    "modelName" to task.modelName.ifEmpty { "gemini-4-hydrogen" }.take(128),
                    "executionMode" to safeMode,
                    "status" to safeStatus,
                    "summary" to safeSummary,
                    "simulated" to task.isSimulated,
                    "totalTokens" to safeTokens,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(data).await()
            } else if (existing.getString("status") != "COMPLETED") {
                val updates = mapOf(
                    "status" to safeStatus,
                    "summary" to safeSummary,
                    "totalTokens" to safeTokens,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun deleteTask(localTaskId: Long): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docId = sanitizeDocId("task_$localTaskId")
        val path = "users/$uid/tasks/$docId"
        try {
            tasksCollection(uid).document(docId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
        }
    }

    suspend fun saveExclusion(exclusion: ExcludedAppEntity): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docId = sanitizeDocId(exclusion.packageName)
        val path = "users/$uid/exclusions/$docId"
        val docRef = exclusionsCollection(uid).document(docId)
        val safePackage = exclusion.packageName.trim().ifEmpty { "unknown.app" }.take(200)
        val safeLabel = exclusion.appLabel.trim().ifEmpty { safePackage }.take(120)

        try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val data = mapOf(
                    "userId" to uid,
                    "packageName" to safePackage,
                    "appLabel" to safeLabel,
                    "excludeCapture" to exclusion.excludeCapture,
                    "maskContent" to exclusion.maskContent,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(data).await()
            } else {
                val updates = mapOf(
                    "appLabel" to safeLabel,
                    "excludeCapture" to exclusion.excludeCapture,
                    "maskContent" to exclusion.maskContent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun deleteExclusion(packageName: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docId = sanitizeDocId(packageName)
        val path = "users/$uid/exclusions/$docId"
        try {
            exclusionsCollection(uid).document(docId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
        }
    }

    suspend fun savePreferences(settings: FreefallSettings): Result<Unit> = runCatching {
        val uid = requireUserId()
        val docId = "default"
        val path = "users/$uid/preferences/$docId"
        val docRef = preferencesCollection(uid).document(docId)
        val safeMode = settings.executionMode.name.takeIf { it in allowedExecutionModes } ?: "DRY_RUN"
        val safeLang = settings.language.code.takeIf { it in allowedLanguages } ?: "en"
        val safeVoice = settings.voiceInputMode.name.takeIf { it in allowedVoiceModes } ?: "TAP_TO_TALK"
        val safeRetention = settings.retentionDays.coerceIn(1, 365)

        try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val data = mapOf(
                    "userId" to uid,
                    "executionMode" to safeMode,
                    "languageCode" to safeLang,
                    "voiceInputMode" to safeVoice,
                    "ttsEnabled" to settings.ttsEnabled,
                    "privateMode" to settings.privateMode,
                    "retentionDays" to safeRetention,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(data).await()
            } else {
                val updates = mapOf(
                    "executionMode" to safeMode,
                    "languageCode" to safeLang,
                    "voiceInputMode" to safeVoice,
                    "ttsEnabled" to settings.ttsEnabled,
                    "privateMode" to settings.privateMode,
                    "retentionDays" to safeRetention,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun fetchPreferences(uid: String): Result<CloudPreferences?> = runCatching {
        val path = "users/$uid/preferences/default"
        try {
            val snap = preferencesCollection(uid).document("default").get().await()
            if (!snap.exists()) null
            else snap.toObject(CloudPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
        }
    }

    companion object {
        fun sanitizeDocId(raw: String): String {
            val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
            return cleaned.ifEmpty { "doc" }.take(128)
        }

        fun create(context: Context): FreefallCloudRepository {
            val dbId = context.getString(R.string.firestore_database_id)
            return FreefallCloudRepository(FirebaseFirestore.getInstance(dbId))
        }
    }
}
