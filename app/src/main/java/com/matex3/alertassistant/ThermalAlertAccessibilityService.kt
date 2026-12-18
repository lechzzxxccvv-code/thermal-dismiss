package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private val targetLabels = listOf("موافق", "OK", "Ok", "ok", "موافقة", "Dismiss")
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

        val sourceRoot = event.source ?: rootInActiveWindow ?: return
        if (isExactThermalAlert(sourceRoot) && tryClickConfirm(sourceRoot, now)) return

        val activeRoot = rootInActiveWindow
        if (activeRoot != null && activeRoot != sourceRoot && isExactThermalAlert(activeRoot)) {
            tryClickConfirm(activeRoot, now)
        }
    }

    private fun isExactThermalAlert(root: AccessibilityNodeInfo): Boolean {
        val sb = StringBuilder()
        collectText(root, sb, 0)
        val normalized = sb.toString().replace(Regex("\\s+"), " ").trim()
        return normalized.contains(targetPhrase)
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: StringBuilder, depth: Int) {
        if (node == null || depth > 8) return
        node.text?.let { out.append(it).append(' ') }
        node.contentDescription?.let { out.append(it).append(' ') }
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), out, depth + 1)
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
