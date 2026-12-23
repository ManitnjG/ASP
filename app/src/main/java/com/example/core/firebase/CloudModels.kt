package com.example.core.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val providerId: String = "",
    val modelName: String = "",
    val executionMode: String = "DRY_RUN",
    val status: String = "RUNNING",
    val summary: String? = null,
    val simulated: Boolean = false,
    val totalTokens: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudExclusion(
    @DocumentId val id: String = "",
    val userId: String = "",
    val packageName: String = "",
    val appLabel: String = "",
    val excludeCapture: Boolean = true,
    val maskContent: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val executionMode: String = "DRY_RUN",
    val languageCode: String = "en",
    val voiceInputMode: String = "TAP_TO_TALK",
    val ttsEnabled: Boolean = true,
    val privateMode: Boolean = false,
    val retentionDays: Int = 14,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
