package com.droiddive

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.droiddive.overlay.FloatingMicService

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    DroidDiveScreen()
                }
            }
        }
    }

    @Composable
    private fun DroidDiveScreen() {
        // The only screen: a status line and an instruction to enable
        // accessibility + start the floating mic from the service.
        // All real interaction happens through the floating overlay button.
    }

    override fun onResume() {
        super.onResume()
        // Ensure the accessibility service is enabled; if not, send user to settings.
        if (!isAccessibilityEnabled()) {
            startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        // Start the floating mic overlay service.
        val svc = Intent(this, FloatingMicService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            startForegroundService(svc)
        } else {
            startService(svc)
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val am = getSystemService(android.content.Context.ACCESSIBILITY_SERVICE)
            as android.view.accessibility.AccessibilityManager
        return am.isEnabled
    }
}
