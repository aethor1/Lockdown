package com.lockdown.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    private var serviceOn by mutableStateOf(false)
    private var blockedPkg by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App is always dark, so force light bar icons even when the system is in light mode.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        Haptics.init(this)
        blockedPkg = intent.getStringExtra(EXTRA_BLOCKED)
        if (blockedPkg != null) Haptics.rejectThud()
        setContent { BrutalTheme { App(serviceOn, blockedPkg) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        blockedPkg = intent.getStringExtra(EXTRA_BLOCKED)
        // The service's own buzz can be dropped while it isn't foreground; the activity's isn't (600 ms throttle dedupes).
        if (blockedPkg != null) Haptics.rejectThud()
    }

    override fun onStop() {
        super.onStop()
        blockedPkg = null // so the next lock doesn't show a stale "X is locked"
    }

    override fun onResume() {
        super.onResume()
        val am = getSystemService(AccessibilityManager::class.java)
        serviceOn = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    companion object {
        const val EXTRA_BLOCKED = "blocked"
    }
}
