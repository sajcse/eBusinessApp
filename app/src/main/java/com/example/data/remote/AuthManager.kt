package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

enum class FirebaseSessionStatus {
    VALID,
    REVOKED_OR_DELETED,
    NETWORK_ERROR
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val authListener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    val tokenListener = FirebaseAuth.IdTokenListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(authListener)
    addIdTokenListener(tokenListener)
    awaitClose {
        removeAuthStateListener(authListener)
        removeIdTokenListener(tokenListener)
    }
}

/**
 * Forces a server-side check via `reload()` and `getIdToken(true)` so accounts deleted or
 * disabled from Firebase Console are kicked out immediately instead of waiting for the
 * 1-hour cached ID token to expire. Offline/network errors never force sign-out.
 */
suspend fun verifyFirebaseUserStillValid(user: FirebaseUser): FirebaseSessionStatus {
    return try {
        user.reload().await()
        user.getIdToken(true).await()
        FirebaseSessionStatus.VALID
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        Log.w(AUTH_TAG, "Firebase user no longer valid (${e.errorCode}): ${e.message}")
        FirebaseSessionStatus.REVOKED_OR_DELETED
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        Log.w(AUTH_TAG, "Firebase user credentials revoked (${e.errorCode}): ${e.message}")
        FirebaseSessionStatus.REVOKED_OR_DELETED
    } catch (e: FirebaseNetworkException) {
        Log.d(AUTH_TAG, "Network unavailable during auth validation; preserving session.")
        FirebaseSessionStatus.NETWORK_ERROR
    } catch (e: FirebaseAuthException) {
        val code = e.errorCode.uppercase()
        if (code in setOf(
                "ERROR_USER_NOT_FOUND",
                "ERROR_USER_DISABLED",
                "ERROR_USER_TOKEN_EXPIRED",
                "ERROR_INVALID_USER_TOKEN",
                "USER_NOT_FOUND"
            )
        ) {
            Log.w(AUTH_TAG, "Firebase auth rejected ($code): ${e.message}")
            FirebaseSessionStatus.REVOKED_OR_DELETED
        } else {
            FirebaseSessionStatus.NETWORK_ERROR
        }
    } catch (_: Exception) {
        FirebaseSessionStatus.NETWORK_ERROR
    }
}

/**
 * Silent auto sign-in on startup using a single GetGoogleIdOption per request (API 36 safe).
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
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
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In using GetSignInWithGoogleOption exclusively (one option per request).
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val activity = context as? Activity
                ?: throw IllegalStateException("Activity context required for Google Sign-In")
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

/**
 * Re-authenticates the currently signed-in Firebase user with Google via Credential Manager
 * so sensitive actions like permanent account deletion never fail with RecentLoginRequired.
 */
suspend fun reauthenticateWithGoogle(
    context: Context,
    credentialManager: CredentialManager
): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("No signed-in user found."))
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        return Result.failure(IllegalStateException("Google Sign-In configuration missing."))
    }
    return try {
        val activity = context as? Activity
            ?: return Result.failure(IllegalStateException("Activity context required to verify your Google account."))
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            user.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Unexpected Google credential received."))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: GetCredentialCancellationException) {
        Result.failure(IllegalStateException("Verification cancelled. Your account was not deleted."))
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Google re-authentication failed", e)
        Result.failure(
            IllegalStateException(
                "Please verify using the same Google account (${user.email.orEmpty()}) to confirm permanent deletion."
            )
        )
    }
}

/**
 * Signs out of Firebase Auth immediately and clears Credential Manager state inside NonCancellable,
 * guaranteeing clean logout even if the calling screen unmounts immediately.
 */
suspend fun finalizeAccountSignOutAndClearCredentials(credentialManager: CredentialManager) {
    withContext(NonCancellable) {
        Firebase.auth.signOut()
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
        }
    }
}

/**
 * Sign-out with immediate Firebase Auth signOut and NonCancellable credential clearing.
 */
fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    Firebase.auth.signOut()
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
