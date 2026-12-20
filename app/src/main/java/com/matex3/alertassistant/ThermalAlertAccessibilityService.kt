package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastClickTimeMs = 0L
    private var lastDismissedKey = ""
    private val cooldownMs = 0L
    private val dedupeWindowMs = 600L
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return

        val pkg = event.packageName?.toString()
        if (!pkg.isNullOrEmpty() && pkg !in allowedPackages) return

        val now = SystemClock.elapsedRealtime()
        if (cooldownMs > 0L && now - lastClickTimeMs < cooldownMs) return

        val eventTextJoined = event.text?.joinToString(" ").orEmpty()
        val phraseInEvent = eventTextJoined.contains(targetPhrase, ignoreCase = true)
        val pkgStr = pkg.orEmpty()

        val src = event.source
        if (src != null && tryExactDismiss(src, now, pkgStr, phraseInEvent)) return

        if (!phraseInEvent) {
            val active = rootInActiveWindow
            if (active != null && active != src) {
                tryExactDismiss(active, now, pkgStr, false)
            }
        }
    }

    private fun tryExactDismiss(
        root: AccessibilityNodeInfo,
        now: Long,
        pkg: String,
        phraseInEvent: Boolean
    ): Boolean {
        var matchedPhrase = phraseInEvent
        var confirmTarget: AccessibilityNodeInfo? = null
        var confirmLabelHit = ""

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 11 || confirmTarget != null) return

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
            val matchedLabel = confirmMatch(t) ?: confirmMatch(d)
            if (matchedLabel != null) {
                val clickable = clickableSelfOrParent(node)
                if (clickable != null && clickable.isEnabled && clickable.isVisibleToUser) {
                    confirmTarget = clickable
                    confirmLabelHit = matchedLabel
                    return
                }
            }

            val n = node.childCount
            for (i in 0 until n) {
                walk(node.getChild(i), depth + 1)
                if (confirmTarget != null) return
            }
        }

        walk(root, 0)
        if (!matchedPhrase || confirmTarget == null) return false

        val key = "$pkg|$targetPhrase|$confirmLabelHit"
        if (key == lastDismissedKey && now - lastClickTimeMs < dedupeWindowMs) return true

        val target = confirmTarget ?: return false
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastClickTimeMs = now
            lastDismissedKey = key
            return true
        }
        return false
    }

    private fun confirmMatch(v: String): String? {
        if (v.isEmpty()) return null
        val norm = v.lowercase().replace(trailingNoiseRegex, "").trim()
        for (lbl in confirmLabels) {
            if (v.equals(lbl, ignoreCase = true) || norm == lbl || norm.startsWith("$lbl ")) {
                return lbl
            }
        }
        return null
    }

    private fun clickableSelfOrParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var d = 0
        while (cur != null && d < 6) {
            if (cur.isClickable && cur.isEnabled && cur.isVisibleToUser) return cur
            cur = cur.parent
            d++
        }
        return null
    }

    override fun onInterrupt() = Unit
}
