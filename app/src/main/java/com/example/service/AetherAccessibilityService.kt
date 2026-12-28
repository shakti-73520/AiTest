package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.model.ScreenSnapshot
import com.example.data.model.UiNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real Android AccessibilityService inspired by zerotap-app/agent & Panda Automate.
 * Activated strictly by user consent in Android Accessibility Settings.
 */
class AetherAccessibilityService : AccessibilityService() {

    companion object {
        private val _instance = MutableStateFlow<AetherAccessibilityService?>(null)
        val instanceFlow: StateFlow<AetherAccessibilityService?> = _instance.asStateFlow()

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _latestSnapshot = MutableStateFlow(ScreenSnapshot())
        val latestSnapshot: StateFlow<ScreenSnapshot> = _latestSnapshot.asStateFlow()

        fun current(): AetherAccessibilityService? = _instance.value
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        _instance.value = this
        _isConnected.value = true
        captureSnapshot("ServiceConnected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventName = when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "WindowChanged"
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> "ContentChanged"
            AccessibilityEvent.TYPE_VIEW_CLICKED -> "Clicked"
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> "Scrolled"
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> "TextChanged"
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> "Notification"
            else -> "Event"
        }
        // Throttle snapshot capture for heavy content updates
        val now = System.currentTimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            now - _latestSnapshot.value.timestamp > 600L
        ) {
            captureSnapshot(eventName, event.packageName?.toString(), event.className?.toString())
        }
    }

    override fun onInterrupt() {
        // Keep service registered; OS temporarily interrupted feedback
    }

    override fun onDestroy() {
        super.onDestroy()
        _instance.value = null
        _isConnected.value = false
    }

    fun captureSnapshot(
        eventLabel: String = "ManualInspect",
        fallbackPkg: String? = null,
        fallbackClass: String? = null
    ): ScreenSnapshot {
        val root = rootInActiveWindow
        val nodes = mutableListOf<UiNodeInfo>()
        val textParts = mutableListOf<String>()

        if (root != null) {
            traverseNode(root, nodes, textParts, depth = 0)
        }
        val pkg = root?.packageName?.toString() ?: fallbackPkg.orEmpty()
        val snapshot = ScreenSnapshot(
            packageName = pkg,
            activityName = fallbackClass.orEmpty(),
            nodes = nodes.take(120),
            visibleTextSummary = textParts.distinct().take(40).joinToString(" | ").take(2400),
            lastEventType = eventLabel,
            timestamp = System.currentTimeMillis()
        )
        _latestSnapshot.value = snapshot
        return snapshot
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo?,
        out: MutableList<UiNodeInfo>,
        textParts: MutableList<String>,
        depth: Int
    ) {
        if (node == null || depth > 18 || out.size >= 150) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val txt = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val viewId = node.viewIdResourceName?.substringAfter(":id/").orEmpty()
        val meaningful = txt.isNotEmpty() || desc.isNotEmpty() ||
            node.isClickable || node.isEditable || node.isScrollable

        if (meaningful && rect.width() > 0 && rect.height() > 0) {
            if (txt.isNotEmpty()) textParts.add(txt)
            else if (desc.isNotEmpty()) textParts.add(desc)

            out.add(
                UiNodeInfo(
                    index = out.size,
                    className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
                    text = txt.take(120),
                    contentDesc = desc.take(120),
                    viewId = viewId,
                    bounds = "[${rect.left},${rect.top}-${rect.right},${rect.bottom}]",
                    centerX = rect.centerX(),
                    centerY = rect.centerY(),
                    isClickable = node.isClickable,
                    isEditable = node.isEditable,
                    isScrollable = node.isScrollable
                )
            )
        }
        for (i in 0 until node.childCount) {
            traverseNode(node.getChild(i), out, textParts, depth + 1)
        }
    }

    fun tapByTextOrId(query: String): Result<String> {
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("No active window available."))
        val q = query.trim()
        if (q.isEmpty()) return Result.failure(IllegalArgumentException("Empty tap target query."))

        val target = findNodeMatching(root) { n ->
            n.text?.toString()?.contains(q, ignoreCase = true) == true ||
                n.contentDescription?.toString()?.contains(q, ignoreCase = true) == true ||
                n.viewIdResourceName?.contains(q, ignoreCase = true) == true
        } ?: return Result.failure(NoSuchElementException("No UI element matched '$q'."))

        // Try direct node action first, fallback to climbing clickable parent, then gesture tap
        var cursor: AccessibilityNodeInfo? = target
        while (cursor != null) {
            if (cursor.isClickable && cursor.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return Result.success("Tapped element matching '$q'.")
            }
            cursor = cursor.parent
        }
        val rect = Rect()
        target.getBoundsInScreen(rect)
        return tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun tapCoordinates(x: Float, y: Float): Result<String> {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)
        return if (dispatched) {
            Result.success("Dispatched tap at (${x.toInt()}, ${y.toInt()}).")
        } else {
            Result.failure(IllegalStateException("Gesture dispatch rejected by system."))
        }
    }

    fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 320L): Result<String> {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(100L, 1200L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, null, null)
        return if (dispatched) {
            Result.success("Swiped from (${startX.toInt()},${startY.toInt()}) to (${endX.toInt()},${endY.toInt()}).")
        } else {
            Result.failure(IllegalStateException("Swipe gesture rejected by system."))
        }
    }

    fun scrollDirection(direction: String): Result<String> {
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("No active window."))
        val forward = direction.lowercase() in listOf("down", "forward", "next", "right")
        val scrollable = findNodeMatching(root) { it.isScrollable }
        if (scrollable != null) {
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (scrollable.performAction(action)) {
                return Result.success("Scrolled $direction via Accessibility node action.")
            }
        }
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val (y1, y2) = if (forward) dm.heightPixels * 0.72f to dm.heightPixels * 0.28f else dm.heightPixels * 0.28f to dm.heightPixels * 0.72f
        return swipe(cx, y1, cx, y2, 300L)
    }

    fun inputText(text: String, targetHint: String = ""): Result<String> {
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("No active window."))
        val editable = if (targetHint.isNotBlank()) {
            findNodeMatching(root) { n ->
                n.isEditable && (
                    n.text?.toString()?.contains(targetHint, true) == true ||
                        n.hintText?.toString()?.contains(targetHint, true) == true ||
                        n.contentDescription?.toString()?.contains(targetHint, true) == true ||
                        n.viewIdResourceName?.contains(targetHint, true) == true
                    )
            }
        } else null
        val target = editable
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findNodeMatching(root) { it.isEditable }
            ?: return Result.failure(NoSuchElementException("No editable text field found on screen."))

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) {
            Result.success("Entered ${text.length} chars into active field.")
        } else {
            Result.failure(IllegalStateException("Target field rejected ACTION_SET_TEXT."))
        }
    }

    fun performGlobalCommand(command: String): Result<String> {
        val action = when (command.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents", "overview" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings", "quicksettings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "power" -> GLOBAL_ACTION_POWER_DIALOG
            "screenshot" -> if (android.os.Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_TAKE_SCREENSHOT else return Result.failure(UnsupportedOperationException("Screenshot requires API 28+."))
            else -> return Result.failure(IllegalArgumentException("Unknown global action: $command"))
        }
        return if (performGlobalAction(action)) {
            Result.success("Executed global action: $command")
        } else {
            Result.failure(IllegalStateException("Global action $command failed."))
        }
    }

    private fun findNodeMatching(
        root: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        if (predicate(root)) return root
        for (i in 0 until root.childCount) {
            val found = findNodeMatching(root.getChild(i), predicate)
            if (found != null) return found
        }
        return null
    }
}
