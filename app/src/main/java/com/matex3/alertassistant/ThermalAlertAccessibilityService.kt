package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private val targetLabels = listOf("موافق", "OK", "Ok", "ok", "موافقة", "Dismiss")

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastClickTimeMs < 120L) return

        val sourceRoot = event.source ?: rootInActiveWindow ?: return
        if (tryClickConfirm(sourceRoot, now)) return

        val activeRoot = rootInActiveWindow
        if (activeRoot != null && activeRoot != sourceRoot) {
            tryClickConfirm(activeRoot, now)
        }
    }

    private fun tryClickConfirm(root: AccessibilityNodeInfo, now: Long): Boolean {
        for (label in targetLabels) {
            val matches = root.findAccessibilityNodeInfosByText(label) ?: continue
            for (node in matches) {
                val clickable = findClickableAncestor(node)
                if (clickable != null && clickable.isEnabled && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    lastClickTimeMs = now
                    return true
                }
            }
        }
        return false
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            depth++
        }
        return null
    }

    override fun onInterrupt() = Unit
}
