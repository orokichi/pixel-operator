package com.orokichi.pixeloperator.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.orokichi.pixeloperator.agent.AgentController
import com.orokichi.pixeloperator.agent.AgentService
import com.orokichi.pixeloperator.ui.theme.PixelOperatorTheme

/** Owner that gives an overlay ComposeView the lifecycle, saved state and view model store it needs. */
private class OverlayOwner : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    fun create() {
        savedState.performAttach()
        savedState.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun destroy() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

/**
 * Floating pill drawn over other apps (SYSTEM_ALERT_WINDOW). Shows the live agent state and a stop
 * button; expands for risky-action confirmations. Draggable vertically.
 */
class OverlayController(private val context: Context, @Suppress("unused") private val host: LifecycleOwner) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = (context.resources.displayMetrics.density * 44).toInt()
    }

    fun show() {
        if (view != null) return
        val o = OverlayOwner().also { it.create() }
        val v = ComposeView(context).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewTreeViewModelStoreOwner(o)
            setContent {
                PixelOperatorTheme {
                    OverlayPill(
                        stateFlow = AgentController.state,
                        onStop = { AgentService.stop(context) },
                        onConfirm = { AgentController.answerConfirm(it) },
                        onDrag = { dy -> moveBy(dy) },
                    )
                }
            }
        }
        wm.addView(v, params)
        view = v
        owner = o
    }

    private fun moveBy(dy: Float) {
        val v = view ?: return
        val max = context.resources.displayMetrics.heightPixels - 200
        params.y = (params.y + dy.toInt()).coerceIn(0, max)
        runCatching { wm.updateViewLayout(v, params) }
    }

    fun hide() {
        view?.let { runCatching { wm.removeView(it) } }
        owner?.destroy()
        view = null
        owner = null
    }
}
