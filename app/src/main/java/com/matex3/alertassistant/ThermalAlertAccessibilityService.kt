package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private val allowedPackages = setOf(
        "android",
        "com.android.systemui",
        "com.huawei.systemmanager",
        "com.hihonor.systemmanager"
    )
    private val targetPhrase = "\u062f\u0631\u062c\u0629 \u062d\u0631\u0627\u0631\u0629 \u0627\u0644\u0647\u0627\u062a\u0641 \u0645\u0646\u062e\u0641\u0636\u0629 \u0644\u0644\u063a\u0627\u064a\u0629"
    private val confirmLabels = arrayOf(
        "\u0645\u0648\u0627\u0641\u0642",
        "\u0645\u0648\u0627\u0641\u0642\u0629",
        "ok",
        "dismiss",
        "got it",
        "close"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastClickTimeMs < 70L) return

        val pkg = event.packageName?.toString()
        if (pkg != null && pkg.isNotEmpty() && pkg !in allowedPackages) return

        val sourceRoot = event.source
        if (sourceRoot != null && hasPhraseFast(sourceRoot, 0) && tryClickConfirm(sourceRoot, now)) return

        val activeRoot = rootInActiveWindow
        if (activeRoot != null && activeRoot != sourceRoot && hasPhraseFast(activeRoot, 0)) {
            tryClickConfirm(activeRoot, now)
        }
    }

    private fun tryClickConfirm(root: AccessibilityNodeInfo, now: Long): Boolean {
        val target = findConfirmNode(root, 0) ?: findFallbackClickable(root, 0) ?: return false
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastClickTimeMs = now
            return true
        }
        return false
    }

    private fun hasPhraseFast(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 12) return false

        val text = node.text?.toString()
        if (text != null && text.contains(targetPhrase, ignoreCase = true)) return true

        val desc = node.contentDescription?.toString()
        if (desc != null && desc.contains(targetPhrase, ignoreCase = true)) return true

        val count = node.childCount
        for (i in 0 until count) {
            if (hasPhraseFast(node.getChild(i), depth + 1)) return true
        }
        return false
    }

    private fun findConfirmNode(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 12) return null

        val candidate = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (matchesConfirmLabel(candidate) || matchesConfirmLabel(desc)) {
            val clickable = findClickableAncestor(node)
            if (clickable != null) return clickable
            if (node.isEnabled) return node
        }

        val count = node.childCount
        for (i in 0 until count) {
            val hit = findConfirmNode(node.getChild(i), depth + 1)
            if (hit != null) return hit
        }
        return null
    }

    private fun findFallbackClickable(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 12) return null
        val cls = node.className?.toString().orEmpty()
        if (node.isClickable && node.isEnabled && (cls.contains("Button", ignoreCase = true) || cls.contains("TextView", ignoreCase = true))) {
            val txt = node.text?.toString()?.trim().orEmpty()
            if (!txt.contains(targetPhrase, ignoreCase = true)) return node
        }
        val count = node.childCount
        for (i in 0 until count) {
            val hit = findFallbackClickable(node.getChild(i), depth + 1)
            if (hit != null) return hit
        }
        return null
    }

    private fun matchesConfirmLabel(value: String): Boolean {
        if (value.isEmpty()) return false
        val norm = value.lowercase().replace(Regex("[()\\[\\]0-9\\s]+$"), "").trim()
        for (label in confirmLabels) {
            if (norm == label || norm.startsWith("$label ") || value.equals(label, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var depth = 0
        while (current != null && depth < 8) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            depth++
        }
        return null
    }

    override fun onInterrupt() = Unit
}
