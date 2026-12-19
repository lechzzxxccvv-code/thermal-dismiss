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
        "OK",
        "Ok",
        "ok",
        "Dismiss"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastClickTimeMs < 70L) return

        val pkg = event.packageName?.toString()
        if (pkg != null && pkg.isNotEmpty() && pkg !in allowedPackages) return

        val sourceRoot = event.source
        if (sourceRoot != null && tryFastDismiss(sourceRoot, now)) return

        val activeRoot = rootInActiveWindow
        if (activeRoot != null && activeRoot != sourceRoot) {
            tryFastDismiss(activeRoot, now)
        }
    }

    private fun tryFastDismiss(root: AccessibilityNodeInfo, now: Long): Boolean {
        if (!hasPhraseFast(root, 0)) return false
        val targetNode = findConfirmNodeFast(root, 0) ?: return false
        if (targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastClickTimeMs = now
            return true
        }
        return false
    }

    private fun hasPhraseFast(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 6) return false

        val text = node.text
        if (text != null && text.contains(targetPhrase)) return true

        val desc = node.contentDescription
        if (desc != null && desc.contains(targetPhrase)) return true

        val count = node.childCount
        for (i in 0 until count) {
            if (hasPhraseFast(node.getChild(i), depth + 1)) return true
        }
        return false
    }

    private fun findConfirmNodeFast(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 6) return null

        val candidate = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (matchesConfirmLabel(candidate) || matchesConfirmLabel(desc)) {
            val clickable = findClickableAncestor(node)
            if (clickable != null) return clickable
        }

        val count = node.childCount
        for (i in 0 until count) {
            val hit = findConfirmNodeFast(node.getChild(i), depth + 1)
            if (hit != null) return hit
        }
        return null
    }

    private fun matchesConfirmLabel(value: String): Boolean {
        if (value.isEmpty()) return false
        for (label in confirmLabels) {
            if (value == label) return true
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
