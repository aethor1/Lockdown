package com.lockdown.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager

class BlockerService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var currentPkg: String? = null
    private var lastKick = 0L
    private var lastKickedPkg: String? = null

    // Catches the case where a scheduled lock starts while you're already inside a blocked app.
    private val tick = object : Runnable {
        override fun run() {
            check(fromTick = true)
            handler.postDelayed(this, 2000)
        }
    }

    override fun onServiceConnected() {
        Haptics.init(this)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        // The shade and keyboard overlay the real foreground app; don't let them mask it.
        if (pkg == "com.android.systemui" || pkg in imePackages()) return
        currentPkg = pkg
        check()
    }

    private fun check(fromTick: Boolean = false) {
        val pkg = currentPkg ?: return
        if (!LockStore.isLocked(this) || isAllowed(pkg)) return
        val t = SystemClock.elapsedRealtime()
        if (t - lastKick < 600) return
        // A tick that still sees the app we just kicked means our launch was refused: fall back to Home.
        // Never Home *and* launch together — Home lands last and covers the lock screen.
        if (fromTick && pkg == lastKickedPkg && t - lastKick < 5000) {
            lastKick = t
            performGlobalAction(GLOBAL_ACTION_HOME)
            return
        }
        lastKick = t
        lastKickedPkg = pkg
        Haptics.rejectThud()
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_BLOCKED, pkg)
        )
    }

    private fun isAllowed(pkg: String): Boolean {
        if (pkg == packageName) return true
        if (pkg in LockStore.HARD_BLOCKED) return false
        if (pkg in LockStore.ALWAYS_ALLOWED || pkg in LockStore.allowlist(this)) return true
        return pkg == homePackage() || pkg in imePackages()
    }

    private fun homePackage(): String? =
        packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName

    private fun imePackages(): Set<String> =
        getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.toSet()

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }
}
