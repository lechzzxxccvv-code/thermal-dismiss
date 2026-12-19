package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private val cooldownMs = 40L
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
    private val trailingNoiseRegex = Regex("[()\\[\\]0-9\\s]+$")

    private data class ScanResult(
        var hasPhrase: Boolean = false,
        var confirmNode: AccessibilityNodeInfo? = null,
        var fallbackNode: AccessibilityNodeInfo? = null
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val pkg = event.packageName?.toString()
        if (!pkg.isNullOrEmpty() && pkg !in allowedPackages) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastClickTimeMs < cooldownMs) return

        val activeRoot = rootInActiveWindow
        if (activeRoot != null && tryFastDismiss(activeRoot, now)) return

        val sourceRoot = event.source
        if (sourceRoot != null && sourceRoot != activeRoot) {
            tryFastDismiss(sourceRoot, now)
        }
    }

    private fun tryFastDismiss(root: AccessibilityNodeInfo, now: Long): Boolean {
        val scan = ScanResult()
        scanTreeSinglePass(root, 0, scan)
        if (!scan.hasPhrase) return false

        val target = scan.confirmNode ?: scan.fallbackNode ?: return false
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastClickTimeMs = now
            return true
        }
        return false
    }

    private fun scanTreeSinglePass(node: AccessibilityNodeInfo?, depth: Int, scan: ScanResult) {
        if (node == null || depth > 12) return

        val text = node.text?.toString()
        val desc = node.contentDescription?.toString()

        if (!scan.hasPhrase) {
            if ((text != null && text.contains(targetPhrase, ignoreCase = true)) ||
                (desc != null && desc.contains(targetPhrase, ignoreCase = true))
            ) {
                scan.hasPhrase = true
            }
        }

        if (scan.confirmNode == null) {
            val tTrim = text?.trim().orEmpty()
            val dTrim = desc?.trim().orEmpty()
            if (matchesConfirmLabel(tTrim) || matchesConfirmLabel(dTrim)) {
                scan.confirmNode = findClickableAncestor(node) ?: if (node.isEnabled) node else null
            }
        }

        if (scan.fallbackNode == null && depth <= 10 && node.isClickable && node.isEnabled) {
            val cls = node.className?.toString().orEmpty()
            if (cls.contains("Button", ignoreCase = true) || cls.contains("TextView", ignoreCase = true)) {
                val txt = text?.trim().orEmpty()
                if (txt.isEmpty() || !txt.contains(targetPhrase, ignoreCase = true)) {
                    scan.fallbackNode = node
                }
            }
        }

        if (scan.hasPhrase && scan.confirmNode != null) return

        val count = node.childCount
        for (i in 0 until count) {
            scanTreeSinglePass(node.getChild(i), depth + 1, scan)
            if (scan.hasPhrase && scan.confirmNode != null) return
        }
    }

    private fun matchesConfirmLabel(value: String): Boolean {
        if (value.isEmpty()) return false
        for (label in confirmLabels) {
            if (value.equals(label, ignoreCase = true)) return true
        }
        val norm = value.lowercase().replace(trailingNoiseRegex, "").trim()
        for (label in confirmLabels) {
            if (norm == label || norm.startsWith("$label ")) return true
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
