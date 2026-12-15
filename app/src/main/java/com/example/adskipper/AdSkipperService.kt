package com.example.adskipper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AdSkipperService : AccessibilityService() {

    private val exactLabels = setOf(
        "x", "×", "✕", "✖", "close", "close ad", "skip", "skip ad", "skip ads",
        "dismiss", "no thanks", "lewati", "lewati iklan", "tutup", "tutup iklan"
    )
    private val idHints = listOf("close", "skip", "dismiss")

    private var lastClick = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        val targets = getSharedPreferences("cfg", MODE_PRIVATE)
            .getString("pkgs", "").orEmpty()
            .split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (targets.isEmpty() || pkg !in targets) return

        val now = System.currentTimeMillis()
        if (now - lastClick < 800) return

        val root = rootInActiveWindow ?: return
        val node = findCloseNode(root) ?: return
        if (click(node)) lastClick = now
    }

    private fun findCloseNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser) return null

        val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
        val id = node.viewIdResourceName?.lowercase().orEmpty()

        val labelMatch = (text.isNotEmpty() && text.length <= 20 &&
                (text in exactLabels || text.startsWith("skip") || text.startsWith("lewati"))) ||
                (desc.isNotEmpty() && desc.length <= 20 &&
                        (desc in exactLabels || desc.startsWith("skip") || desc.startsWith("lewati")))
        val idMatch = id.isNotEmpty() && idHints.any { id.substringAfterLast('/').contains(it) }

        if (labelMatch || idMatch) return node

        for (i in 0 until node.childCount) {
            findCloseNode(node.getChild(i))?.let { return it }
        }
        return null
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            n = n.parent
        }
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.isEmpty) return false
        val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    override fun onInterrupt() {}
}
