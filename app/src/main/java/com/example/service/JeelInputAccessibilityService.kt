package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JeelInputAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        JeelInputBridge.attachAccessibility(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Focused window/node tracking handled lazily via rootInActiveWindow
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        JeelInputBridge.attachAccessibility(null)
        super.onDestroy()
    }

    fun performGlobalBack() {
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun performGlobalHome() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    fun performGlobalRecents() {
        performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    fun performDpad(direction: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val action = when (direction) {
                "UP" -> GLOBAL_ACTION_DPAD_UP
                "DOWN" -> GLOBAL_ACTION_DPAD_DOWN
                "LEFT" -> GLOBAL_ACTION_DPAD_LEFT
                "RIGHT" -> GLOBAL_ACTION_DPAD_RIGHT
                "CENTER", "ENTER", "OK" -> GLOBAL_ACTION_DPAD_CENTER
                else -> null
            }
            if (action != null) {
                performGlobalAction(action)
                return
            }
        }
        // Fallback swipe gesture on older Android versions
        val dm = resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val cy = dm.heightPixels * 0.5f
        when (direction) {
            "UP" -> dispatchSwipe(cx, cy + 120f, cx, cy - 120f, 120L)
            "DOWN" -> dispatchSwipe(cx, cy - 120f, cx, cy + 120f, 120L)
            "LEFT" -> dispatchSwipe(cx + 120f, cy, cx - 120f, cy, 120L)
            "RIGHT" -> dispatchSwipe(cx - 120f, cy, cx + 120f, cy, 120L)
            "CENTER", "ENTER", "OK" -> performTapAt(0.5f, 0.5f)
        }
    }

    fun performTapAt(normX: Float, normY: Float) {
        val dm = resources.displayMetrics
        val x = (normX * dm.widthPixels).coerceIn(1f, dm.widthPixels - 2f)
        val y = (normY * dm.heightPixels).coerceIn(1f, dm.heightPixels - 2f)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performDrag(startNormX: Float, startNormY: Float, endNormX: Float, endNormY: Float) {
        val dm = resources.displayMetrics
        val x1 = (startNormX * dm.widthPixels).coerceIn(1f, dm.widthPixels - 2f)
        val y1 = (startNormY * dm.heightPixels).coerceIn(1f, dm.heightPixels - 2f)
        val x2 = (endNormX * dm.widthPixels).coerceIn(1f, dm.widthPixels - 2f)
        val y2 = (endNormY * dm.heightPixels).coerceIn(1f, dm.heightPixels - 2f)
        dispatchSwipe(x1, y1, x2, y2, 220L)
    }

    fun performScrollAt(normX: Float, normY: Float, scrollDelta: Float) {
        val dm = resources.displayMetrics
        val x = (normX * dm.widthPixels).coerceIn(1f, dm.widthPixels - 2f)
        val y = (normY * dm.heightPixels).coerceIn(100f, dm.heightPixels - 100f)
        val offset = (scrollDelta * 35f).coerceIn(-450f, 450f)
        dispatchSwipe(x, y, x, (y + offset).coerceIn(1f, dm.heightPixels - 2f), 160L)
    }

    fun appendTextToFocused(text: String) {
        val root = rootInActiveWindow ?: return
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return
        if (focused.isEditable) {
            val existing = focused.text?.toString().orEmpty()
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, existing + text)
            }
            focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
    }

    private fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
