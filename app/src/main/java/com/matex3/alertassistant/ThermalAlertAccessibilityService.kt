package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private val cooldownMs = 15L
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
        val pkg = event.packageName?.toString()
        if (!pkg.isNullOrEmpty() && pkg !in allowedPackages) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastClickTimeMs < cooldownMs) return

        val src = event.source
        if (src != null && tryInstantDismiss(src, now)) return

        val active = rootInActiveWindow
        if (active != null && active != src) {
            tryInstantDismiss(active, now)
        }
    }

    private fun tryInstantDismiss(root: AccessibilityNodeInfo, now: Long): Boolean {
        var matchedPhrase = false
        var confirmTarget: AccessibilityNodeInfo? = null
        var fallbackTarget: AccessibilityNodeInfo? = null

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 12 || confirmTarget != null) return

            val txt = node.text?.toString()
            val desc = node.contentDescription?.toString()

            if (!matchedPhrase) {
                if ((txt != null && txt.contains(targetPhrase, ignoreCase = true)) ||
                    (desc != null && desc.contains(targetPhrase, ignoreCase = true))
                ) {
                    matchedPhrase = true
                }
            }

            val t = txt?.trim().orEmpty()
            val d = desc?.trim().orEmpty()
            if (isConfirm(t) || isConfirm(d)) {
                confirmTarget = clickableSelfOrParent(node)
                return
            }

            if (fallbackTarget == null && depth <= 10 && node.isEnabled) {
                val c = clickableSelfOrParent(node)
                if (c != null && (t.isEmpty() || !t.contains(targetPhrase, ignoreCase = true))) {
                    fallbackTarget = c
                }
            }

            val n = node.childCount
            for (i in 0 until n) {
                walk(node.getChild(i), depth + 1)
                if (confirmTarget != null) return
            }
        }

        walk(root, 0)
        if (!matchedPhrase) return false

        val target = confirmTarget ?: fallbackTarget ?: return false
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastClickTimeMs = now
            return true
        }
        return false
    }

    private fun isConfirm(v: String): Boolean {
        if (v.isEmpty()) return false
        for (lbl in confirmLabels) {
            if (v.equals(lbl, ignoreCase = true) || v.startsWith("$lbl ", ignoreCase = true)) return true
        }
        return false
    }

    private fun clickableSelfOrParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var d = 0
        while (cur != null && d < 7) {
            if (cur.isClickable && cur.isEnabled) return cur
            cur = cur.parent
            d++
        }
        return null
    }

    override fun onInterrupt() = Unit
}
