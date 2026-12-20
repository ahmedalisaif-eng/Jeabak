package com.example.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthActionResult {
    data class Success(val user: FirebaseUser) : AuthActionResult
    data object Cancelled : AuthActionResult
    data class Error(val message: String) : AuthActionResult
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    null -> null
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    trySend(currentUser)
    awaitClose { removeAuthStateListener(listener) }
}

class GoogleAuthManager(
    private val firebaseAuth: FirebaseAuth = Firebase.auth
) {
    companion object {
        private const val TAG = "JeebakAuth"
    }

    suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {
        firebaseAuth.currentUser?.let { return it }
        val activity = context.findActivity() ?: return null
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setServerClientId(activity.getString(R.string.default_web_client_id))
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = CredentialManager.create(activity).getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authResult = firebaseAuth.signInWithCredential(firebaseCred).await()
                authResult.user
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No authorized Google credential cached for auto sign-in", e)
            null
        } catch (e: GetCredentialCancellationException) {
            Log.d(TAG, "Auto sign-in cancelled", e)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Auto sign-in unavailable", e)
            null
        }
    }

    suspend fun signInWithGoogle(context: Context): AuthActionResult {
        val activity = context.findActivity()
            ?: return AuthActionResult.Error("Unable to resolve an active screen for Google Sign-In.")
        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(
                activity.getString(R.string.default_web_client_id)
            ).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = CredentialManager.create(activity).getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authResult = firebaseAuth.signInWithCredential(firebaseCred).await()
                val signedInUser = authResult.user
                    ?: return AuthActionResult.Error("Google sign-in completed without a user profile.")
                AuthActionResult.Success(signedInUser)
            } else {
                AuthActionResult.Error("Unsupported credential type returned by Google Identity.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google sign-in cancelled by user", e)
            AuthActionResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account available on device", e)
            AuthActionResult.Error("No Google account found on this device. Add a Google account in device settings and try again.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager sign-in error", e)
            AuthActionResult.Error(e.errorMessage?.toString() ?: "Google sign-in failed.")
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Google sign-in error", e)
            AuthActionResult.Error(e.localizedMessage ?: "Authentication error occurred.")
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state on sign-out", e)
            }
            firebaseAuth.signOut()
        }
    }
}
