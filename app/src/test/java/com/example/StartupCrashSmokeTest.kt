package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.security.BiometricAuthHelper
import com.example.security.GoogleAuthManager
import com.example.security.LocalSecretCipher
import com.example.security.SecureStorageManager
import com.example.ui.viewmodel.AuthViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StartupCrashSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivity_coldStart_andEnterLocalOnlyMode_doesNotCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Verify google-services plugin provides real web client ID, not TEMPORARY_WEB_CLIENT_ID
        val clientId = context.getString(R.string.default_web_client_id)
        assertTrue(
            "Expected real OAuth web client ID from google-services.json, got: $clientId",
            clientId.contains(".apps.googleusercontent.com")
        )

        // Welcome screen should render cleanly even if Firebase / Play Services are unavailable in JVM
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("local_only_continue_button").fetchSemanticsNodes().isNotEmpty()
        }

        // Entering Local-Only mode should open AuthenticatedLedgerShell + Room + Dashboard without crashing
        composeRule.onNodeWithTag("local_only_continue_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun authViewModel_andFirestoreErrorHandler_safeWithoutFirebaseInit() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = AuthViewModel(GoogleAuthManager(firebaseAuthOverride = null, appContext = context))
        assertNotNull(vm.currentUser)
        // Must never throw even if FirebaseApp isn't initialized
        val json = handleFirestoreError(RuntimeException("network"), OperationType.GET, "users/test")
        assertTrue(json.contains("RuntimeException"))
    }

    @Test
    fun secureStorage_andBiometricHelper_safeWhenKeystoreThrows() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("startup_smoke_broken_keystore", Context.MODE_PRIVATE)
        prefs.edit().putString("pin_verifier", "corrupted:blob").apply()

        val brokenCipher = object : LocalSecretCipher {
            override fun encrypt(plaintext: String): String = throw SecurityException("Keystore dead")
            override fun decrypt(ciphertext: String): String? = throw SecurityException("Keystore dead")
        }

        val storage = SecureStorageManager(prefs, brokenCipher)
        assertFalse(storage.hasPinConfigured())
        assertEquals(0L, storage.getLockoutUntilMillis())
        assertEquals(0, storage.getFailedAttempts())
        assertTrue(storage.saveNewPin("4829".toCharArray()).isFailure)
        storage.clearPin()

        // Must never throw on Robolectric / budget devices
        assertNotNull(BiometricAuthHelper.checkAvailability(context))
        assertNull(prefs.getString("pin_verifier", null))
    }
}
