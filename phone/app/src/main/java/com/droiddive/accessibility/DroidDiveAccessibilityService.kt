package com.droiddive.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** The actual AccessibilityService instantiated by the Android system.
 *  Provides UI tree snapshots and gesture injection for the phone agent. */
class DroidDiveAccessibilityService : AccessibilityService() {

    companion object {
        /** Singleton reference for cross-process access from FloatingMicService. */
        @Volatile var instance: DroidDiveAccessibilityService? = null

        /** Last captured accessibility tree as compact text for the NIM planner. */
        var lastTreeSnapshot: String? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val root = event.source ?: return
        val builder = StringBuilder()
        collectNode(root, builder, 0)
        lastTreeSnapshot = builder.toString()
    }

    override fun onInterrupt() {
        // Called when the system wants to interrupt this service's feedback.
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    private fun collectNode(node: AccessibilityNodeInfo, out: StringBuilder, depth: Int) {
        val indent = "  ".repeat(depth)
        out.append(indent)
        out.append("id=").append(node.viewIdResourceName ?: "null")
        out.append(" role=").append(node.roleDescription ?: node.className ?: "?")
        out.append(" label=").append(node.text ?: node.contentDescription ?: "")
        out.append(" clickable=").append(node.isClickable)
        out.append(" focused=").append(node.isFocused)
        val bounds = node.boundsInScreen
        out.append(" bounds=").append(if (bounds != null) "(${bounds.left},${bounds.top},${bounds.right},${bounds.bottom})" else "?")
        out.append("\n")

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectNode(child, out, depth + 1)
            child.recycle()
        }
        node.recycle()
    }

    /** Execute a planner action: tap, type, open, scroll, wait. */
    fun performAction(result: ActionResult) {
        when (result.action) {
            "tap" -> result.target?.let { tapByDescription(it) }
            "type" -> {
                result.target?.let { focusByDescription(it) }
                result.value?.let { typeText(it) }
            }
            "open" -> result.target?.let { openApp(it) }
            "scroll" -> result.target?.let { scrollByDescription(it) }
            "wait" -> {}
            else -> {} // confirm handled by the phone TTS loop
        }
    }

    private fun tapByDescription(desc: String) {
        val node = findNodeByDescription(desc) ?: return
        val bounds = node.boundsInScreen ?: return
        val cx = bounds.centerX()
        val cy = bounds.centerY()
        val path = Path().apply { addCircle(cx.toFloat(), cy.toFloat(), 4f, Path.Direction.CW) }
        val stroke = GestureDescription.StrokeDescription(
            path, 0, 100, android.os.SystemClock.uptimeMillis()
        )
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
        node.recycle()
    }

    private fun focusByDescription(desc: String) {
        val node = findNodeByDescription(desc) ?: return
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.recycle()
    }

    private fun typeText(text: String) {
        // Inject text into the currently focused editable node via AccessibilityService.
        val root = rootInActiveWindow ?: return
        findFocusedEditable(root)?.let { node ->
            val args = android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            node.recycle()
        }
    }

    private fun findFocusedEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isFocused && node.isEditable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFocusedEditable(child)
            if (found != null) return found
            child.recycle()
        }
        return null
    }

    private fun openApp(labelOrPackage: String) {
        val pm = packageManager
        val intent = pm.getLaunchIntentForPackage(labelOrPackage)
            ?: pm.getLaunchIntentForPackage(labelOrPackage.lowercase())
        if (intent != null) {
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }
    }

    private fun scrollByDescription(desc: String) {
        val node = findNodeByDescription(desc) ?: return
        node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        node.recycle()
    }

    private fun findNodeByDescription(desc: String): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        return findNode(root, desc)
    }

    private fun findNode(node: AccessibilityNodeInfo, desc: String): AccessibilityNodeInfo? {
        val label = (node.text ?: node.contentDescription ?: "").lowercase()
        if (label.contains(desc.lowercase())) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNode(child, desc)
            if (found != null) return found
            child.recycle()
        }
        return null
    }

    data class ActionResult(
        val action: String,
        val target: String?,
        val value: String?,
        val confirmRequired: Boolean,
        val speak: String
    )
}
