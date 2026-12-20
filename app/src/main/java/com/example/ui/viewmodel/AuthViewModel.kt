package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.security.AuthActionResult
import com.example.security.GoogleAuthManager
import com.example.security.authStateFlow
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AuthViewModel(
    private val authManager: GoogleAuthManager = GoogleAuthManager()
) : ViewModel() {

    private val resolvedAuth = authManager.getFirebaseAuth()

    val currentUser: StateFlow<FirebaseUser?> = (
        resolvedAuth?.authStateFlow() ?: flowOf(null)
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = runCatching { resolvedAuth?.currentUser }.getOrNull()
    )

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private var silentSignInAttempted = false

    fun attemptSilentSignInOnce(context: Context, localOnlyMode: Boolean = false) {
        if (silentSignInAttempted || localOnlyMode || currentUser.value != null) return
        silentSignInAttempted = true
        viewModelScope.launch {
            authManager.attemptAutoSignIn(context)
        }
    }

    fun signInWithGoogle(context: Context, isArabic: Boolean = true) {
        if (_authBusy.value) return
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            when (val result = authManager.signInWithGoogle(context, isArabic)) {
                is AuthActionResult.Success -> _authError.value = null
                AuthActionResult.Cancelled -> Unit
                is AuthActionResult.Error -> _authError.value = result.message
            }
            _authBusy.value = false
        }
    }

    fun dismissError() {
        _authError.value = null
    }

    fun signOut(context: Context) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            authManager.signOut(context)
            _authBusy.value = false
        }
    }
}
