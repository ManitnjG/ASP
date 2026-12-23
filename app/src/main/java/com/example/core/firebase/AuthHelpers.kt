package com.example.core.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"
private const val WEB_CLIENT_ID_RES = "default_web_client_id"

private fun resolveWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(WEB_CLIENT_ID_RES, "string", context.packageName)
    if (resId == 0) return null
    return context.getString(resId).takeIf { it.isNotBlank() }
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun attemptAutoSignIn(
    context: Context,
    auth: FirebaseAuth = Firebase.auth
): FirebaseUser? {
    auth.currentUser?.let { return it }
    val activity = context.findActivity() ?: return null
    val webClientId = resolveWebClientId(context) ?: run {
        Log.w(AUTH_TAG, "default_web_client_id resource not found; skipping silent sign-in.")
        return null
    }
    val credentialManager = CredentialManager.create(activity)
    val option = GetGoogleIdOption.Builder()
        .setServerClientId(webClientId)
        .setFilterByAuthorizedAccounts(true)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()

    return try {
        val response = credentialManager.getCredential(activity, request)
        signInWithGoogleCredentialResponse(response, auth)
    } catch (e: CancellationException) {
        throw e
    } catch (e: NoCredentialException) {
        Log.i(AUTH_TAG, "No authorized Google credential for silent sign-in.")
        null
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "Silent sign-in cancelled.", e)
        null
    } catch (e: Exception) {
        Log.w(AUTH_TAG, "Silent sign-in skipped: ${e.message}")
        null
    }
}

suspend fun onGoogleSignInClicked(
    context: Context,
    auth: FirebaseAuth = Firebase.auth
): Result<FirebaseUser> {
    val activity = context.findActivity()
        ?: return Result.failure(IllegalStateException("Unable to open sign-in without an Activity context."))
    val webClientId = resolveWebClientId(context)
        ?: return Result.failure(
            IllegalStateException("Google Sign-In is not configured. Add app/google-services.json and rebuild.")
        )
    val credentialManager = CredentialManager.create(activity)
    val option = GetSignInWithGoogleOption.Builder(webClientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()

    return try {
        val response = credentialManager.getCredential(activity, request)
        val user = signInWithGoogleCredentialResponse(response, auth)
            ?: return Result.failure(IllegalStateException("Google Sign-In did not return a Firebase user."))
        Result.success(user)
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "User cancelled Google Sign-In.", e)
        Result.failure(e)
    } catch (e: NoCredentialException) {
        Log.w(AUTH_TAG, "No Google account available on device.", e)
        Result.failure(IllegalStateException("No Google account found on this device. Add a Google account in Settings and try again.", e))
    } catch (e: GetCredentialException) {
        Log.e(AUTH_TAG, "Credential Manager error: ${e.message}", e)
        Result.failure(IllegalStateException("Google Sign-In failed: ${e.message}", e))
    } catch (e: GoogleIdTokenParsingException) {
        Log.e(AUTH_TAG, "Invalid Google ID token.", e)
        Result.failure(IllegalStateException("Could not verify Google credentials.", e))
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Firebase Google sign-in failed.", e)
        Result.failure(e)
    }
}

private suspend fun signInWithGoogleCredentialResponse(
    response: GetCredentialResponse,
    auth: FirebaseAuth
): FirebaseUser? {
    val credential = response.credential
    if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
        return auth.signInWithCredential(firebaseCredential).await().user
    }
    throw IllegalStateException("Unsupported credential type: ${credential.type}")
}

suspend fun signOut(
    context: Context,
    auth: FirebaseAuth = Firebase.auth
) {
    withContext(NonCancellable) {
        try {
            val credentialManager = CredentialManager.create(context)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            Log.w(AUTH_TAG, "Could not clear credential state: ${e.message}")
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Credential clear warning: ${e.message}")
        } finally {
            auth.signOut()
        }
    }
}
