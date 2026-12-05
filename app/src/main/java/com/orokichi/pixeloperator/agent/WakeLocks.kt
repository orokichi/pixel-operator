package com.orokichi.pixeloperator.agent

import android.content.Context
import android.os.PowerManager

/**
 * Keeps the screen on and the device awake while a run is active, so the screen does not turn off
 * or lock and accessibility actions keep working. Not reference counted: [hold] renews the
 * safety timeout, [release] always lets go.
 */
object RunWakeLock {
    private const val TAG = "PixelOperator:run"
    /** Safety timeout; renewed at every step so a stuck run cannot keep the screen on forever. */
    const val TIMEOUT_MS = 10 * 60 * 1000L

    private var lock: PowerManager.WakeLock? = null

    @Suppress("DEPRECATION")
    @Synchronized
    fun hold(context: Context) {
        val l = lock ?: context.applicationContext.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, TAG)
            .also { it.setReferenceCounted(false); lock = it }
        runCatching { l.acquire(TIMEOUT_MS) }
    }

    @Synchronized
    fun release() {
        lock?.let { l -> runCatching { if (l.isHeld) l.release() } }
    }

    val held: Boolean @Synchronized get() = lock?.isHeld == true
}
