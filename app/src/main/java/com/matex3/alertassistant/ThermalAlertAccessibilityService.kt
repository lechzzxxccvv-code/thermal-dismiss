package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private val targetLabels = listOf("موافق", "موافقة", "OK", "Ok", "ok", "Dismiss")
    private val allowedPackages = setOf(
        "android",
        "com.android.systemui",
        "com.huawei.systemmanager",
        "com.hihonor.systemmanager"
    )
    private val targetPhrase = "درجة حرارة الهاتف منخفضة للغاية"

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString() ?: rootInActiveWindow?.packageName?.toString().orEmpty()
        if (pkg.isNotEmpty() && pkg !in allowedPackages) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastClickTimeMs < 120L) return

        val sourceRoot = event.source
        if (sourceRoot != null && hasPhraseFast(sourceRoot, 0) && tryClickConfirm(sourceRoot, now)) {
            return
        }

        val activeRoot = rootInActiveWindow
        if (activeRoot != null && activeRoot != sourceRoot && hasPhraseFast(activeRoot, 0)) {
            tryClickConfirm(activeRoot, now)
        }
    }

    private fun hasPhraseFast(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 8) return false

        val text = node.text?.toString()
        if (text != null && text.contains(targetPhrase)) return true

        val desc = node.contentDescription?.toString()
        if (desc != null && desc.contains(targetPhrase)) return true

        for (i in 0 until node.childCount) {
            if (hasPhraseFast(node.getChild(i), depth + 1)) return true
        }
        return false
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
