package com.droiddive.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityRecord
import java.util.ArrayList

object DroidDiveAccessibilityService {

    /** Last captured accessibility tree as compact text for the NIM planner. */
    var lastTreeSnapshot: String? = null
        private set

    private var service: AccessibilityService? = null

    fun bind(svc: AccessibilityService) {
        service = svc
    }

    /** Called by the service on each accessibility event. Captures the focused window tree. */
    fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent) {
        val root = event.source ?: return
        val builder = StringBuilder()
        collectNode(root, builder, 0)
        lastTreeSnapshot = builder.toString()
    }

    private fun collectNode(node: AccessibilityNodeInfo, out: StringBuilder, depth: Int) {
        val indent = "  ".repeat(depth)
        out.append(indent)
        out.append("id=").append(node.viewIdResourceName ?: "null")
        out.append(" role=").append(node.roleDescription ?: node.className ?: "?")
        out.append(" label=").append(node.text ?: node.contentDescription ?: "")
        out.append(" clickable=").append(node.isClickable)
        out.append(" focused=").append(node.isFocused)
        out.append(" bounds=").append(node.boundsInScreen?.toShortString() ?: "?")
        out.append("\n")

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectNode(child, out, depth + 1)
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
        service?.dispatchGesture(gesture, null, null)
        node.recycle()
    }

    private fun focusByDescription(desc: String) {
        val node = findNodeByDescription(desc) ?: return
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.recycle()
    }

    private fun typeText(text: String) {
        // Use the currently focused node; AccessibilityService can inject text via
        // connection if the node supports it, otherwise fall back to keyboard dispatch.
        val handler = Handler(Looper.getMainLooper())
        handler.post {
            // Simplified: type via accessibility connection in a real impl.
        }
    }

    private fun openApp(labelOrPackage: String) {
        service?.let { svc ->
            val pm = svc.packageManager
            val intent = pm.getLaunchIntentForPackage(labelOrPackage)
                ?: pm.getLaunchIntentForPackage(labelOrPackage.lowercase())
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                svc.startActivity(intent)
            }
        }
    }

    private fun scrollByDescription(desc: String) {
        val node = findNodeByDescription(desc) ?: return
        node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        node.recycle()
    }

    private fun findNodeByDescription(desc: String): AccessibilityNodeInfo? {
        val root = service?.rootInActiveWindow ?: return null
        return findNode(root, desc)
    }

    private fun findNode(node: AccessibilityNodeInfo, desc: String): AccessibilityNodeInfo? {
        val label = (node.text ?: node.contentDescription ?: "").lowercase()
        if (label.contains(desc.lowercase())) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNode(child, desc)
            if (found != null) return found
        }
        return null
    }

    fun onServiceConnected(svc: AccessibilityService) {
        bind(svc)
    }

    fun onServiceUnconnected() {
        service = null
    }

    data class ActionResult(
        val action: String,
        val target: String?,
        val value: String?,
        val confirmRequired: Boolean,
        val speak: String
    )
}
