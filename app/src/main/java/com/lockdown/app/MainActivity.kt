package com.lockdown.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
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
        enableEdgeToEdge()
        blockedPkg = intent.getStringExtra(EXTRA_BLOCKED)
        setContent { LockdownTheme { App(serviceOn, blockedPkg) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        blockedPkg = intent.getStringExtra(EXTRA_BLOCKED)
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
