package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private val cooldownMs = 50L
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

    private data class StrictScan(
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

        val roots = listOfNotNull(rootInActiveWindow, event.source).distinct()
        for (root in roots) {
            if (tryStrictDismiss(root, now)) return
        }
    }

    private fun tryStrictDismiss(root: AccessibilityNodeInfo, now: Long): Boolean {
        val scan = StrictScan()
        scanStrict(root, 0, scan)
        if (!scan.hasPhrase) return false

        val candidate = scan.confirmNode ?: scan.fallbackNode ?: return false
        val target = findClickableAncestor(candidate) ?: candidate
        if (!isNodeReady(target)) return false

        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastClickTimeMs = now
            return true
        }
        return false
    }

    private fun scanStrict(node: AccessibilityNodeInfo?, depth: Int, scan: StrictScan) {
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
                val clickable = findClickableAncestor(node)
                if (clickable != null && isNodeReady(clickable)) {
                    scan.confirmNode = clickable
                } else if (isNodeReady(node)) {
                    scan.confirmNode = node
                }
            }
        }

        if (scan.fallbackNode == null && depth <= 10 && isNodeReady(node) && node.isClickable) {
            val cls = node.className?.toString().orEmpty()
            if (cls.contains("Button", ignoreCase = true) || cls.contains("TextView", ignoreCase = true)) {
                val txt = text?.trim().orEmpty()
                if (txt.isEmpty() || !txt.contains(targetPhrase, ignoreCase = true)) {
                    scan.fallbackNode = node
                }
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            scanStrict(node.getChild(i), depth + 1, scan)
        }
    }

    private fun isNodeReady(node: AccessibilityNodeInfo): Boolean {
        if (!node.isEnabled) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && !node.isVisibleToUser) return false
        return true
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
            if (current.isClickable && isNodeReady(current)) return current
            current = current.parent
            depth++
        }
        return null
    }

    override fun onInterrupt() = Unit
}
