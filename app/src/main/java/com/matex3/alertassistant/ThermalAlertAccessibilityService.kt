package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private var lastDismissedSig = ""
    private val cooldownMs = 0L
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
        if (cooldownMs > 0L && now - lastClickTimeMs < cooldownMs) return

        val eventTextJoined = event.text?.joinToString(" ").orEmpty()
        val phraseInEvent = eventTextJoined.contains(targetPhrase, ignoreCase = true)

        val src = event.source
        if (src != null && tryStrictFastDismiss(src, now, pkg.orEmpty(), phraseInEvent)) return

        val active = rootInActiveWindow
        if (active != null && active != src) {
            tryStrictFastDismiss(active, now, pkg.orEmpty(), phraseInEvent)
        }
    }

    private fun tryStrictFastDismiss(
        root: AccessibilityNodeInfo,
        now: Long,
        pkg: String,
        phraseInEvent: Boolean
    ): Boolean {
        var matchedPhrase = phraseInEvent
        var confirmTarget: AccessibilityNodeInfo? = null
        var fallbackTarget: AccessibilityNodeInfo? = null
        val sigBuilder = StringBuilder(pkg)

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

            if (depth <= 4 && !txt.isNullOrBlank()) {
                sigBuilder.append('|').append(txt.take(24))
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

        val sig = sigBuilder.toString()
        if (sig == lastDismissedSig && now - lastClickTimeMs < 120L) return false

        val target = confirmTarget ?: fallbackTarget ?: return false
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastClickTimeMs = now
            lastDismissedSig = sig
            return true
        }
        return false
    }

    private fun isConfirm(v: String): Boolean {
        if (v.isEmpty()) return false
        val norm = v.lowercase().replace(Regex("[()\\[\\]0-9\\s]+$"), "").trim()
        for (lbl in confirmLabels) {
            if (v.equals(lbl, ignoreCase = true) || norm == lbl || norm.startsWith("$lbl ")) {
                return true
            }
        }
        return false
    }

    private fun clickableSelfOrParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var d = 0
        while (cur != null && d < 8) {
            if (cur.isClickable && cur.isEnabled) return cur
            cur = cur.parent
            d++
        }
        return null
    }

    override fun onInterrupt() = Unit
}
