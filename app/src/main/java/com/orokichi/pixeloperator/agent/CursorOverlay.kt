package com.orokichi.pixeloperator.agent

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * A simple virtual mouse cursor drawn in a TYPE_ACCESSIBILITY_OVERLAY window owned by the
 * accessibility service (no SYSTEM_ALERT_WINDOW needed). The window is not touchable and not
 * focusable, so touches and injected gestures pass straight through, and appRoot()/ScreenReader
 * skip it (accessibility overlay type + own package). Purely visual: never affects coordinates.
 */
class CursorOverlay(private val service: OperatorAccessibilityService) {
    private val main = Handler(Looper.getMainLooper())
    private val wm get() = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: CursorView? = null
    private val hideRunnable = Runnable { view?.fadeOut() }

    /** Move to (x, y), show a click ripple. Suspends until the ripple has started (~250 ms move). */
    suspend fun clickAt(x: Float, y: Float, long: Boolean = false) {
        val v = ensure() ?: return
        runCatching {
            withContext(Dispatchers.Main) { v.moveTo(x, y, MOVE_MS) }
            withContext(Dispatchers.Main) { v.ripple(long); scheduleHide() }
            delay(if (long) 120 else 60)
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    /** Move to the start of a swipe; call [swipeAlong] right before dispatching the gesture. */
    suspend fun prepareSwipe(x: Float, y: Float) {
        val v = ensure() ?: return
        runCatching { withContext(Dispatchers.Main) { v.moveTo(x, y, MOVE_MS) } }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    /** Animate along the swipe path in sync with the gesture (does not suspend). */
    fun swipeAlong(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
        main.post {
            view?.drag(x1, y1, x2, y2, durationMs)
            scheduleHide()
        }
    }

    /** Small brief ring near the bottom edge for back/home/recents and other global actions. */
    fun globalHint() {
        main.post {
            attach()?.globalPulse() ?: return@post
            scheduleHide()
        }
    }

    /** Remove the overlay window (run ended, stopped, failed, or service destroyed). */
    fun remove() {
        val r = Runnable {
            main.removeCallbacks(hideRunnable)
            view?.let { v ->
                v.cancelAll()
                runCatching { wm.removeViewImmediate(v) }.onFailure { Log.w(TAG, "remove failed", it) }
            }
            view = null
        }
        if (Looper.myLooper() == Looper.getMainLooper()) r.run() else main.post(r)
    }

    private fun scheduleHide() {
        main.removeCallbacks(hideRunnable)
        main.postDelayed(hideRunnable, IDLE_MS)
    }

    private suspend fun ensure(): CursorView? = withContext(Dispatchers.Main) { attach() }

    private fun attach(): CursorView? {
        view?.let { return it }
        return runCatching {
            val v = CursorView(service)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0; y = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                title = "PixelOperatorCursor"
            }
            v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            wm.addView(v, lp)
            view = v
            v
        }.onFailure { Log.w(TAG, "cursor overlay not added", it) }.getOrNull()
    }

    companion object {
        private const val TAG = "PixelOpCursor"
        const val MOVE_MS = 250L
        const val IDLE_MS = 2_000L
    }
}

/** Draws the arrow pointer, click ripple and swipe trail. Coordinates are screen pixels. */
private class CursorView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val accent = runCatching { context.getColor(android.R.color.system_accent1_400) }.getOrDefault(Color.rgb(0x34, 0x46, 0xB8))

    private var cx = resources.displayMetrics.widthPixels / 2f
    private var cy = resources.displayMetrics.heightPixels / 2f
    private var cursorAlpha = 0f
    private var rippleT = -1f
    private var rippleX = 0f
    private var rippleY = 0f
    private var rippleLong = false
    private var globalT = -1f
    private val trail = ArrayDeque<Triple<Float, Float, Long>>()

    private var moveAnim: ValueAnimator? = null
    private var rippleAnim: ValueAnimator? = null
    private var fadeAnim: ValueAnimator? = null
    private var globalAnim: ValueAnimator? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.rgb(0x1A, 0x1B, 0x20); strokeWidth = 1.6f * d
        strokeJoin = Paint.Join.ROUND
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = accent }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = accent; strokeWidth = 3f * d }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = accent; strokeCap = Paint.Cap.ROUND
    }

    /** Arrow pointer about 24dp tall, tip at (0,0). */
    private val arrow = Path().apply {
        val u = d
        moveTo(0f, 0f)
        lineTo(0f, 20f * u)
        lineTo(5f * u, 15.5f * u)
        lineTo(8.5f * u, 23f * u)
        lineTo(11.5f * u, 21.6f * u)
        lineTo(8f * u, 14.3f * u)
        lineTo(14.5f * u, 14.3f * u)
        close()
    }
    private val accentPath = Path().apply {
        val u = d
        moveTo(2.2f * u, 5.5f * u)
        lineTo(2.2f * u, 14.6f * u)
        lineTo(8.8f * u, 12.2f * u)
        close()
    }

    init {
        // Screen coordinates map 1:1 because the window is full screen and laid out with no limits.
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    private fun appear() {
        fadeAnim?.cancel()
        if (cursorAlpha < 1f) {
            fadeAnim = ValueAnimator.ofFloat(cursorAlpha, 1f).apply {
                duration = 120
                addUpdateListener { cursorAlpha = it.animatedValue as Float; invalidate() }
                start()
            }
        }
    }

    fun fadeOut() {
        fadeAnim?.cancel()
        fadeAnim = ValueAnimator.ofFloat(cursorAlpha, 0f).apply {
            duration = 400
            addUpdateListener { cursorAlpha = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    /** Animate from the last position to (x, y); resumes when the move ends. */
    suspend fun moveTo(x: Float, y: Float, ms: Long) {
        val first = cursorAlpha <= 0.01f && moveAnim == null
        appear()
        moveAnim?.cancel()
        val sx = if (first) x - 60f * d else cx
        val sy = if (first) y + 60f * d else cy
        suspendCancellableCoroutine { cont ->
            val a = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = ms
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener {
                    val t = it.animatedValue as Float
                    cx = sx + (x - sx) * t
                    cy = sy + (y - sy) * t
                    invalidate()
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        cx = x; cy = y; invalidate()
                        if (cont.isActive) cont.resume(Unit)
                    }
                })
            }
            moveAnim = a
            cont.invokeOnCancellation { main { a.cancel() } }
            a.start()
        }
        moveAnim = null
    }

    fun ripple(long: Boolean) {
        appear()
        rippleX = cx; rippleY = cy; rippleLong = long
        rippleAnim?.cancel()
        rippleAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (long) 900 else 420
            interpolator = DecelerateInterpolator()
            addUpdateListener { rippleT = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { rippleT = -1f; invalidate() }
            })
            start()
        }
    }

    fun drag(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        appear()
        moveAnim?.cancel()
        trail.clear()
        cx = x1; cy = y1
        moveAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            interpolator = LinearInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                cx = x1 + (x2 - x1) * t
                cy = y1 + (y2 - y1) * t
                trail.addLast(Triple(cx, cy, System.currentTimeMillis()))
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { moveAnim = null; invalidate() }
            })
            start()
        }
    }

    fun globalPulse() {
        globalAnim?.cancel()
        globalAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 500
            addUpdateListener { globalT = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { globalT = -1f; invalidate() }
            })
            start()
        }
    }

    fun cancelAll() {
        moveAnim?.cancel(); rippleAnim?.cancel(); fadeAnim?.cancel(); globalAnim?.cancel()
    }

    private fun main(block: () -> Unit) { post(block) }

    override fun onDraw(canvas: Canvas) {
        // The window starts at the physical top-left; offset in case the system placed it elsewhere.
        val loc = IntArray(2).also { getLocationOnScreen(it) }
        canvas.save()
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())

        // Fading trail (last ~350 ms of the drag).
        val now = System.currentTimeMillis()
        while (trail.isNotEmpty() && now - trail.first().third > TRAIL_MS) trail.removeFirst()
        if (trail.size > 1) {
            var prev = trail.first()
            for (p in trail.drop(1)) {
                val age = (now - p.third).coerceIn(0, TRAIL_MS).toFloat() / TRAIL_MS
                trailPaint.alpha = ((1f - age) * 180).toInt()
                trailPaint.strokeWidth = (6f - 3f * age) * d
                canvas.drawLine(prev.first, prev.second, p.first, p.second, trailPaint)
                prev = p
            }
            postInvalidateOnAnimation()
        }

        if (rippleT >= 0f) {
            val maxR = (if (rippleLong) 34f else 26f) * d
            ring.alpha = ((1f - rippleT) * 255).toInt()
            canvas.drawCircle(rippleX, rippleY, 6f * d + maxR * rippleT, ring)
        }

        if (globalT >= 0f) {
            val gx = width / 2f + loc[0]
            val gy = loc[1] + height - 40f * d
            ring.alpha = ((1f - globalT) * 220).toInt()
            canvas.drawCircle(gx, gy, 10f * d + 14f * d * globalT, ring)
        }

        if (cursorAlpha > 0.01f) {
            val a = (cursorAlpha * 255).toInt()
            fill.alpha = a; outline.alpha = a; accentPaint.alpha = a
            canvas.save()
            canvas.translate(cx, cy)
            canvas.drawPath(arrow, fill)
            canvas.drawPath(accentPath, accentPaint)
            canvas.drawPath(arrow, outline)
            canvas.restore()
        }
        canvas.restore()
    }

    companion object { private const val TRAIL_MS = 350L }
}
