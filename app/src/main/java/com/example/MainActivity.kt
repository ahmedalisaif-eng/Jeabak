package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.example.ui.JeebakAppRoot
import com.example.widgets.WidgetDeepLinks
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : FragmentActivity() {

    private val pendingDeepLinkRoute = MutableStateFlow<String?>(null)
    private val lastBackgroundAtMillis = MutableStateFlow(0L)
    private val resumeSignal = MutableStateFlow(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(applicationContext)
            }
        }
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            JeebakAppRoot(
                pendingDeepLinkRoute = pendingDeepLinkRoute,
                lastBackgroundAtMillis = lastBackgroundAtMillis,
                resumeSignal = resumeSignal,
                onApplyPrivacyScreenProtection = { enabled -> applyFlagSecure(enabled) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        lastBackgroundAtMillis.value = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        resumeSignal.value = System.currentTimeMillis()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val route = WidgetDeepLinks.sanitizeRoute(intent?.getStringExtra(WidgetDeepLinks.EXTRA_ROUTE))
        if (route != null) {
            pendingDeepLinkRoute.value = route
            intent?.removeExtra(WidgetDeepLinks.EXTRA_ROUTE)
        }
    }

    private fun applyFlagSecure(enabled: Boolean) {
        runCatching {
            if (enabled) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}
