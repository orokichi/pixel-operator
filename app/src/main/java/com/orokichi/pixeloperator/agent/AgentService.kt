package com.orokichi.pixeloperator.agent

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/**
 * Foreground service that hosts an agent run. Progress is shown as a Live Update (promoted
 * ongoing notification) that is refreshed during the run; risky actions are confirmed through
 * notification actions (許可 / 拒否) or the in-app dialog.
 */
class AgentService : LifecycleService() {
    private var watcher: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> AgentController.stop()
            ACTION_APPROVE -> AgentController.answerConfirm(true)
            ACTION_DENY -> AgentController.answerConfirm(false)
            ACTION_START -> {
                val goal = intent.getStringExtra(EXTRA_GOAL).orEmpty()
                val title = intent.getStringExtra(EXTRA_TITLE)
                val plan = intent.getStringArrayListExtra(EXTRA_PLAN)?.toList().orEmpty()
                val initial = AgentUiState(
                    phase = AgentPhase.LOADING, goal = goal,
                    title = title?.takeIf { it.isNotBlank() } ?: Humanizer.fallbackTitle(goal),
                    plan = plan, action = Humanizer.loading,
                )
                startForeground(NOTIFICATION_ID, LiveUpdate.running(this, initial), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                AgentController.start(this, goal, title, plan, lifecycleScope)
                watch()
            }
        }
        if (intent?.action != ACTION_START && watcher == null && !AgentController.state.value.active) stopSelf()
        return START_NOT_STICKY
    }

    private fun watch() {
        watcher?.cancel()
        watcher = lifecycleScope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            var sawActive = false
            var confirmShown = false
            AgentController.state.conflate().collect { s ->
                if (s.active) {
                    sawActive = true
                    nm.notify(NOTIFICATION_ID, LiveUpdate.running(this@AgentService, s))
                    val needConfirm = s.phase == AgentPhase.CONFIRM && s.confirmText != null
                    if (needConfirm && !confirmShown) {
                        nm.notify(CONFIRM_ID, LiveUpdate.confirm(this@AgentService, s.confirmText.orEmpty()))
                        confirmShown = true
                    } else if (!needConfirm && confirmShown) {
                        nm.cancel(CONFIRM_ID)
                        confirmShown = false
                    }
                    // Live Updates are rate limited by the system; a few updates per second is plenty.
                    delay(350)
                } else if (sawActive) {
                    nm.cancel(CONFIRM_ID)
                    stopForeground(STOP_FOREGROUND_DETACH)
                    nm.notify(NOTIFICATION_ID, LiveUpdate.ended(this@AgentService, s))
                    stopSelf()
                    watcher?.cancel()
                }
            }
        }
    }

    companion object {
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
        const val ACTION_APPROVE = "approve"
        const val ACTION_DENY = "deny"
        const val EXTRA_GOAL = "goal"
        const val EXTRA_TITLE = "title"
        const val EXTRA_PLAN = "plan"
        const val NOTIFICATION_ID = 42
        const val CONFIRM_ID = 43

        fun start(context: Context, goal: String, title: String? = null, plan: List<String> = emptyList()) {
            AgentController.reset()
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
            val i = Intent(context, AgentService::class.java).setAction(ACTION_START)
                .putExtra(EXTRA_GOAL, goal)
                .putExtra(EXTRA_TITLE, title)
                .putStringArrayListExtra(EXTRA_PLAN, ArrayList(plan))
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            AgentController.stop()
        }
    }
}
