package com.orokichi.pixeloperator.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.provider.Settings
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class OperatorAccessibilityService : AccessibilityService() {

    /** Virtual mouse cursor shown during runs (visual only; see CursorOverlay). */
    val cursor: CursorOverlay by lazy { CursorOverlay(this) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connected.value = true
    }

    /** Uptime of the last window change from another app; used to wait for the screen to settle. */
    @Volatile var lastEventAt: Long = 0L
        private set

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // The agent reads the screen on demand; events only mark when the screen last changed.
        if (event == null || event.packageName?.toString() == packageName) return
        lastEventAt = SystemClock.uptimeMillis()
    }

    /**
     * Waits until no window change arrived for [quietMs] (the screen is idle), at least [minMs]
     * and at most [maxMs]. Returns the time waited. Used by 高速化モード instead of fixed sleeps.
     */
    suspend fun awaitIdle(quietMs: Long, maxMs: Long, minMs: Long = 120): Long {
        val start = SystemClock.uptimeMillis()
        delay(minMs.coerceAtMost(maxMs))
        while (true) {
            val now = SystemClock.uptimeMillis()
            if (now - lastEventAt >= quietMs || now - start >= maxMs) return now - start
            delay(40)
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        runCatching { cursor.remove() }
        instance = null
        _connected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        runCatching { cursor.remove() }
        instance = null
        _connected.value = false
        super.onDestroy()
    }

    /**
     * Root of the window the agent should operate on. rootInActiveWindow can point at the keyboard,
     * a system overlay or this app's own window (e.g. right after the keyboard opens, or while a
     * notification is shown), so the interactive window list is checked first: the focused app
     * window, then the active one, then the largest app window that is not Pixel Operator.
     */
    fun appRoot(): AccessibilityNodeInfo? {
        val wins = runCatching { windows }.getOrNull().orEmpty()
        // TYPE_ACCESSIBILITY_OVERLAY also covers our own cursor overlay window (CursorOverlay).
        val usable = wins.filter {
            it.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD &&
                it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY &&
                it.type != AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER
        }
        fun rootOf(w: AccessibilityWindowInfo?): AccessibilityNodeInfo? = w?.let { runCatching { it.root }.getOrNull() }
        fun isOwn(r: AccessibilityNodeInfo?) = r?.packageName?.toString() == packageName
        val active = rootInActiveWindow
        val activeWin = active?.windowId?.let { id -> wins.firstOrNull { it.id == id } }
        val activeOk = active != null && !isOwn(active) && activeWin?.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD &&
            activeWin?.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
        // The notification shade / quick settings is a system window; when it is open and active, use it.
        val picked = when {
            activeOk && activeWin != null && activeWin.type == AccessibilityWindowInfo.TYPE_SYSTEM && (activeWin.isFocused || activeWin.isActive) -> active
            else -> rootOf(usable.firstOrNull { it.isFocused && it.type == AccessibilityWindowInfo.TYPE_APPLICATION && !isOwn(rootOf(it)) })
                ?: rootOf(usable.firstOrNull { it.isActive && it.type == AccessibilityWindowInfo.TYPE_APPLICATION && !isOwn(rootOf(it)) })
                ?: active?.takeIf { activeOk }
                ?: usable.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                    .mapNotNull { w -> rootOf(w)?.takeIf { !isOwn(it) }?.let { r -> r to area(w) } }
                    .maxByOrNull { it.second }?.first
                ?: active?.takeIf { activeWin?.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
        }
        if (picked !== active) Log.d(TAG, "appRoot: using ${picked?.packageName} instead of active ${active?.packageName}")
        return picked
    }

    /** The node that has input focus (the text cursor), searched across all windows. Never the keyboard itself. */
    fun focusedInput(): AccessibilityNodeInfo? {
        val f = runCatching { findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: runCatching { appRoot()?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        if (f == null || f.packageName?.toString() == packageName) return null
        val win = runCatching { f.window }.getOrNull()
        if (win?.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return null
        return f
    }

    private fun area(w: AccessibilityWindowInfo): Long {
        val r = android.graphics.Rect()
        w.getBoundsInScreen(r)
        return r.width().toLong() * r.height()
    }

    suspend fun tapAt(x: Float, y: Float, durationMs: Long = 60): Boolean {
        val path = Path().apply { moveTo(x, y) }
        return gesture(GestureDescription.StrokeDescription(path, 0, durationMs))
    }

    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 350): Boolean {
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        return gesture(GestureDescription.StrokeDescription(path, 0, durationMs))
    }

    private suspend fun gesture(stroke: GestureDescription.StrokeDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val desc = GestureDescription.Builder().addStroke(stroke).build()
            val ok = dispatchGesture(desc, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, null)
            if (!ok && cont.isActive) cont.resume(false)
        }

    companion object {
        const val TAG = "PixelOpInput"

        @Volatile
        var instance: OperatorAccessibilityService? = null
            private set

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, OperatorAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any {
                ComponentName.unflattenFromString(it) == expected
            }
        }
    }
}
