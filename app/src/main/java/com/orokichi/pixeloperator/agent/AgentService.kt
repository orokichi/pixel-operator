package com.orokichi.pixeloperator.agent

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.orokichi.pixeloperator.MainActivity
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.overlay.OverlayController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Foreground service that hosts an agent run and its floating overlay. */
class AgentService : LifecycleService() {
    private var overlay: OverlayController? = null
    private var watcher: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                AgentController.stop()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val goal = intent.getStringExtra(EXTRA_GOAL).orEmpty()
                startForeground(NOTIFICATION_ID, notification("準備中", goal), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                if (Settings.canDrawOverlays(this) && overlay == null) {
                    overlay = OverlayController(this, this).also { it.show() }
                }
                AgentController.start(this, goal, lifecycleScope)
                watch(goal)
            }
        }
        return START_NOT_STICKY
    }

    private fun watch(goal: String) {
        watcher?.cancel()
        watcher = lifecycleScope.launch {
            var sawActive = false
            AgentController.state.collect { s ->
                val nm = getSystemService(NotificationManager::class.java)
                if (s.active) {
                    sawActive = true
                    val line = when (s.phase) {
                        AgentPhase.ACTING -> "ステップ ${s.step}/${s.maxSteps} · ${s.currentTool ?: ""}"
                        else -> "ステップ ${s.step}/${s.maxSteps} · ${s.phase.label}"
                    }
                    nm.notify(NOTIFICATION_ID, notification(line, goal))
                } else if (sawActive) {
                    // Run ended: leave the result on the overlay briefly, then shut down.
                    delay(6_000)
                    if (!AgentController.state.value.active) {
                        overlay?.hide()
                        overlay = null
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    private fun notification(text: String, goal: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, AgentService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, PixelOperatorApp.CHANNEL_AGENT)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(goal.ifBlank { "Pixel Operator" })
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "停止", stop)
            .build()
    }

    override fun onDestroy() {
        overlay?.hide()
        overlay = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
        const val EXTRA_GOAL = "goal"
        const val NOTIFICATION_ID = 42

        fun start(context: Context, goal: String) {
            AgentController.reset()
            val i = Intent(context, AgentService::class.java).setAction(ACTION_START).putExtra(EXTRA_GOAL, goal)
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            AgentController.stop()
            context.startService(Intent(context, AgentService::class.java).setAction(ACTION_STOP))
        }
    }
}
