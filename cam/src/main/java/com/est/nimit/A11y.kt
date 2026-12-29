package com.est.nimit

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class A11y : AccessibilityService() {
    companion object { var inst: A11y? = null }

    override fun onServiceConnected() { inst = this }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { inst = null; super.onDestroy() }

    fun lock() = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
}
