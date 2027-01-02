package com.example.data.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "GoogleAuth"
private const val GOOGLE_ID_TOKEN_MAX_AGE_MS = 45 * 60 * 1000L
private val tokenFetchMutex = Mutex()

@Volatile
var lastGoogleIdToken: String? = null

@Volatile
var lastGoogleIdTokenFetchedAtMs: Long = 0L

fun rememberGoogleIdToken(token: String) {
    lastGoogleIdToken = token
    lastGoogleIdTokenFetchedAtMs = System.currentTimeMillis()
}

fun clearRememberedGoogleIdToken() {
    lastGoogleIdToken = null
    lastGoogleIdTokenFetchedAtMs = 0L
}

fun isRememberedGoogleIdTokenStale(): Boolean {
    val token = lastGoogleIdToken
    val fetchedAt = lastGoogleIdTokenFetchedAtMs
    return token.isNullOrBlank() ||
        fetchedAt <= 0L ||
        (System.currentTimeMillis() - fetchedAt) > GOOGLE_ID_TOKEN_MAX_AGE_MS
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun googleServerClientId(context: Context): String? =
    runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }

private fun extractGoogleIdToken(credential: Credential): String? {
    if (credential !is CustomCredential) return null
    val isGoogleIdCredential = credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL ||
        credential.type == TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
    if (!isGoogleIdCredential) return null
    return runCatching { GoogleIdTokenCredential.createFrom(credential.data).idToken }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}

private fun isMisconfiguredAuthError(error: Throwable): Boolean {
    val raw = buildString {
        append(error.javaClass.simpleName)
        val message = error.message
        if (!message.isNullOrBlank()) {
            append(": ")
            append(message)
        }
        if (error is GetCredentialException) {
            val errMsg = error.errorMessage?.toString()
            if (!errMsg.isNullOrBlank()) {
                append(": ")
                append(errMsg)
            }
        }
    }.lowercase()
    return "developer_error" in raw ||
        "api exception: 10" in raw ||
        "apiexception: 10" in raw ||
        "status{statuscode=developer_error" in raw ||
        "28444" in raw ||
        "developer console is not set up" in raw ||
        "caller is not allowed" in raw
}

fun describeGoogleAuthError(error: Throwable): String {
    if (isMisconfiguredAuthError(error)) {
        return "Google Sign-In is misconfigured for this build (DEVELOPER_ERROR / 28444). " +
            "Register this build's signing certificate SHA-1 for package in.jobdedo.app in Firebase, " +
            "download the updated google-services.json, and rebuild."
    }
    return when (error) {
        is GetCredentialProviderConfigurationException ->
            "Google Play services / Credential Manager is unavailable or misconfigured on this device."
        is GetCredentialUnsupportedException ->
            "This device does not support Google Sign-In. Update Google Play services and try again."
        is GetCredentialInterruptedException ->
            "Google Sign-In was interrupted. Please try again."
        is GetCredentialException -> {
            val msg = error.errorMessage?.toString().orEmpty()
            msg.ifBlank { "Google Sign-In failed (${error.type}). Please try again." }
        }
        else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Sign in failed. Please try again."
    }
}

/**
 * Fetches a fresh Google ID token for an already-authorized account without showing UI.
 * Used to keep the owner Google Sheet sync working after app restarts and to refresh stale tokens.
 */
suspend fun fetchFreshGoogleIdToken(
    context: Context,
    credentialManager: CredentialManager,
    clientId: String? = googleServerClientId(context)
): String? {
    val resolvedClientId = clientId?.takeIf { it.isNotBlank() } ?: return null
    val credentialContext = context.findActivity() ?: context
    return tokenFetchMutex.withLock {
        if (!isRememberedGoogleIdTokenStale()) {
            return@withLock lastGoogleIdToken
        }
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(resolvedClientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        try {
            val cred = credentialManager.getCredential(credentialContext, request).credential
            val token = extractGoogleIdToken(cred)
            if (!token.isNullOrBlank()) {
                rememberGoogleIdToken(token)
                token
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Silent Google ID token refresh unavailable: ${describeGoogleAuthError(e)}")
            null
        }
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val clientId = googleServerClientId(context)
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        if (clientId != null) {
            // Refresh the Google ID token in the background so Sheet sync has a valid token
            // even when Firebase restored the session from disk on app launch.
            scope.launch {
                runCatching { fetchFreshGoogleIdToken(context, credentialManager, clientId) }
            }
        }
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            val token = extractGoogleIdToken(cred)
            if (!token.isNullOrBlank()) {
                rememberGoogleIdToken(token)
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: GetCredentialCancellationException) {
            onUnauthenticated()
        } catch (e: NoCredentialException) {
            onUnauthenticated()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Auto sign-in skipped: ${describeGoogleAuthError(e)}")
            onUnauthenticated()
        }
    }
}

private suspend fun requestInteractiveGoogleToken(
    activity: Activity,
    credentialManager: CredentialManager,
    clientId: String
): String? {
    try {
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        val cred = credentialManager.getCredential(activity, request).credential
        val token = extractGoogleIdToken(cred)
        if (!token.isNullOrBlank()) return token
        Log.w(AUTH_TAG, "GetSignInWithGoogleOption returned an unexpected credential; falling back to GetGoogleIdOption")
    } catch (e: GetCredentialCancellationException) {
        if (isMisconfiguredAuthError(e)) {
            Log.w(AUTH_TAG, "GetSignInWithGoogleOption misconfigured, trying GetGoogleIdOption: ${describeGoogleAuthError(e)}", e)
        } else {
            throw e
        }
    } catch (e: NoCredentialException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(AUTH_TAG, "GetSignInWithGoogleOption failed, trying GetGoogleIdOption: ${describeGoogleAuthError(e)}", e)
    }

    val fallbackOption = GetGoogleIdOption.Builder()
        .setServerClientId(clientId)
        .setFilterByAuthorizedAccounts(false)
        .setAutoSelectEnabled(false)
        .build()
    val fallbackRequest = GetCredentialRequest.Builder()
        .addCredentialOption(fallbackOption)
        .build()
    val cred = credentialManager.getCredential(activity, fallbackRequest).credential
    return extractGoogleIdToken(cred)
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context")
        return
    }
    val clientId = googleServerClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    scope.launch {
        try {
            val token = requestInteractiveGoogleToken(activity, credentialManager, clientId)
            if (token.isNullOrBlank()) {
                onAuthError("Unexpected credential type returned by Google Sign-In.")
                return@launch
            }
            rememberGoogleIdToken(token)
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            onAuthSuccess()
        } catch (e: GetCredentialCancellationException) {
            if (isMisconfiguredAuthError(e)) {
                Log.e(AUTH_TAG, "Google Sign-In failed with configuration error wrapped in cancellation", e)
                onAuthError(describeGoogleAuthError(e))
            } else {
                Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            }
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credential available on device", e)
            onAuthError("No Google account found on this device. Add one in Settings and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(describeGoogleAuthError(e))
        }
    }
}

/**
 * Asks Google to confirm the signed-in account right before deleting it. Stores a fresh ID token in
 * [lastGoogleIdToken] (used by the repository to re-authenticate) without switching the Firebase user.
 * Refuses when the chosen Google account differs from the account that is signed in.
 */
fun confirmGoogleAccountForDeletion(
    context: Context,
    credentialManager: CredentialManager,
    onConfirmed: () -> Unit,
    onError: (String) -> Unit,
    scope: CoroutineScope
) {
    val activity = context.findActivity() ?: run {
        onError("Unable to open Google confirmation without an Activity context")
        return
    }
    val clientId = googleServerClientId(context) ?: run {
        onError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signedInEmail = Firebase.auth.currentUser?.email
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId = clientId).build())
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            val google = if (cred is CustomCredential &&
                (cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL || cred.type == TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL)
            ) {
                GoogleIdTokenCredential.createFrom(cred.data)
            } else {
                null
            }
            if (google == null) {
                onError("Unexpected credential type returned by Google. Your account was not deleted.")
            } else if (!signedInEmail.isNullOrBlank() && !google.id.equals(signedInEmail, ignoreCase = true)) {
                onError("Choose the Google account you are signed in with ($signedInEmail) to confirm deletion.")
            } else {
                rememberGoogleIdToken(google.idToken)
                onConfirmed()
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Deletion confirmation cancelled: ${e.message}", e)
            onError("Deletion cancelled. Your account was not deleted.")
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credential available for deletion confirmation", e)
            onError("No Google account found on this device. Your account was not deleted.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Deletion confirmation failed", e)
            onError(describeGoogleAuthError(e))
        }
    }
}

fun signOutGoogle(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                clearRememberedGoogleIdToken()
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
