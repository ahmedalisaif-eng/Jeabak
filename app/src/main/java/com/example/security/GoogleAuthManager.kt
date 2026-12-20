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
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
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
    private val firebaseAuthOverride: FirebaseAuth? = null,
    private val appContext: Context? = null
) {
    companion object {
        private const val TAG = "JeebakAuth"

        fun resolveFirebaseAuth(context: Context?): FirebaseAuth? {
            return runCatching {
                if (context != null && FirebaseApp.getApps(context.applicationContext).isEmpty()) {
                    FirebaseApp.initializeApp(context.applicationContext)
                }
                Firebase.auth
            }.onFailure { err ->
                Log.w(TAG, "FirebaseAuth unavailable: ${err.javaClass.simpleName}")
            }.getOrNull()
        }
    }

    fun getFirebaseAuth(context: Context? = appContext): FirebaseAuth? =
        firebaseAuthOverride ?: resolveFirebaseAuth(context)

    private fun resolveWebClientId(context: Context): String? {
        val raw = runCatching { context.getString(R.string.default_web_client_id).trim() }.getOrNull()
        return raw?.takeIf { it.isNotBlank() && it.contains(".apps.googleusercontent.com") }
    }

    suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {
        val auth = getFirebaseAuth(context) ?: return null
        auth.currentUser?.let { return it }
        val activity = context.findActivity() ?: return null
        val clientId = resolveWebClientId(activity) ?: return null
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setServerClientId(clientId)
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
                val authResult = auth.signInWithCredential(firebaseCred).await()
                authResult.user
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            null
        } catch (_: GetCredentialCancellationException) {
            null
        } catch (e: Exception) {
            Log.w(TAG, "Auto sign-in unavailable: ${e.javaClass.simpleName}")
            null
        }
    }

    suspend fun signInWithGoogle(context: Context, isArabic: Boolean = true): AuthActionResult {
        val auth = getFirebaseAuth(context)
            ?: return AuthActionResult.Error(
                if (isArabic) "خدمات تسجيل الدخول السحابي غير مهيأة في هذه النسخة. يمكنك المتابعة في الوضع المحلي بأمان."
                else "Cloud sign-in is not configured in this build. You can continue safely in local-only mode."
            )
        val activity = context.findActivity()
            ?: return AuthActionResult.Error(
                if (isArabic) "تعذر فتح شاشة تسجيل الدخول. أعد فتح التطبيق وحاول مجددًا."
                else "Unable to resolve an active screen for Google Sign-In."
            )
        val clientId = resolveWebClientId(activity)
            ?: return AuthActionResult.Error(
                if (isArabic) "إعداد تسجيل الدخول بحساب Google غير مكتمل. يمكنك المتابعة في الوضع المحلي حاليًا."
                else "Google Sign-In configuration is missing. You can continue in local-only mode."
            )
        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(clientId).build()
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
                val authResult = auth.signInWithCredential(firebaseCred).await()
                val signedInUser = authResult.user
                    ?: return AuthActionResult.Error(
                        if (isArabic) "اكتمل تسجيل الدخول دون بيانات مستخدم. حاول مرة أخرى."
                        else "Google sign-in completed without a user profile."
                    )
                AuthActionResult.Success(signedInUser)
            } else {
                AuthActionResult.Error(
                    if (isArabic) "نوع بيانات الاعتماد غير مدعوم من خدمات Google."
                    else "Unsupported credential type returned by Google Identity."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            AuthActionResult.Cancelled
        } catch (_: NoCredentialException) {
            AuthActionResult.Error(
                if (isArabic) "لا يوجد حساب Google متاح على هذا الجهاز. أضف حسابًا من إعدادات الجهاز ثم أعد المحاولة."
                else "No Google account found on this device. Add a Google account in device settings and try again."
            )
        } catch (_: GetCredentialUnsupportedException) {
            AuthActionResult.Error(
                if (isArabic) "خدمات Google Play غير مدعومة أو تحتاج تحديثًا على هذا الجهاز. يمكنك استخدام الوضع المحلي."
                else "Google Play services are unsupported or need updating on this device. You can use local-only mode."
            )
        } catch (_: FirebaseNetworkException) {
            AuthActionResult.Error(
                if (isArabic) "تعذر الاتصال بالإنترنت. تحقق من الشبكة أو تابع في الوضع المحلي."
                else "Network connection unavailable. Check your connection or continue locally."
            )
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "Firebase auth failed: code=${e.errorCode}")
            AuthActionResult.Error(
                if (isArabic) "تعذر التحقق من حساب Google (${e.errorCode}). حاول مرة أخرى."
                else "Unable to verify Google account (${e.errorCode}). Please try again."
            )
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Credential Manager error: type=${e.type}")
            AuthActionResult.Error(
                if (isArabic) "تعذر إتمام تسجيل الدخول بحساب Google. تأكد من تحديث خدمات Google Play وحاول مجددًا."
                else (e.errorMessage?.toString() ?: "Google sign-in failed. Please try again.")
            )
        } catch (e: Exception) {
            Log.e(TAG, "Sign-in error: ${e.javaClass.simpleName}")
            AuthActionResult.Error(
                if (isArabic) "حدث خطأ أثناء تسجيل الدخول. حاول مرة أخرى أو تابع في الوضع المحلي."
                else "Authentication error occurred. Please try again or continue locally."
            )
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state on sign-out: ${e.javaClass.simpleName}")
            }
            runCatching { getFirebaseAuth(context)?.signOut() }
        }
    }
}
