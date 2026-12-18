package com.matex3.alertassistant

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ThermalAlertAccessibilityService : AccessibilityService() {

    private var lastActionAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastActionAt < ACTION_COOLDOWN_MS) return

        val root = rootInActiveWindow ?: return
        if (!containsTargetWarning(root, 0)) return

        val okNode = findOkButton(root, 0) ?: return
        val clickable = findClickableAncestor(okNode) ?: okNode
        if (clickable.isClickable && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            lastActionAt = now
        }
    }

    private fun containsTargetWarning(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > MAX_DEPTH) return false
        val text = buildString {
            node.text?.let { append(it).append(' ') }
            node.contentDescription?.let { append(it) }
        }
        if (text.contains(TARGET_PHRASE, ignoreCase = false) ||
            text.contains(SECONDARY_PHRASE, ignoreCase = false)) return true

        for (i in 0 until node.childCount) {
            if (containsTargetWarning(node.getChild(i), depth + 1)) return true
        }
        return false
    }

    private fun findOkButton(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > MAX_DEPTH) return null
        val label = node.text?.toString()?.trim()
            ?: node.contentDescription?.toString()?.trim()
        if (label == OK_LABEL || label == OK_LABEL_WITH_DIACRITICS) return node

        for (i in 0 until node.childCount) {
            val found = findOkButton(node.getChild(i), depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        repeat(5) {
            if (current == null) return null
            if (current!!.isClickable) return current
            current = current!!.parent
        }
        return null
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val TARGET_PHRASE = "درجة حرارة الهاتف منخفضة للغاية"
        private const val SECONDARY_PHRASE = "سيتم تقييد وظائف الجهاز وإعادة تشغيله"
        private const val OK_LABEL = "موافق"
        private const val OK_LABEL_WITH_DIACRITICS = "موافِق"
        private const val MAX_DEPTH = 24
        private const val ACTION_COOLDOWN_MS = 900L
    }
}
