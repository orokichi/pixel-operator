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
import kotlinx.coroutines.launch

/**
 * Foreground service that hosts an agent run. Progress is shown as a Live Update (promoted
 * ongoing notification) that is refreshed during the run; risky actions are confirmed through
 * notification actions (許可 / 拒否) or the in-app dialog. Notification buttons go to
 * [AgentActionReceiver]; 再試行 starts this service again with the same goal.
 */
class AgentService : LifecycleService() {
    private var watcher: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> AgentController.stop()
            ACTION_APPROVE -> AgentController.answerConfirm(true)
            ACTION_DENY -> AgentController.answerConfirm(false)
            ACTION_START, ACTION_RETRY -> {
                if (intent.action == ACTION_RETRY) AgentController.stop()
                val goal = intent.getStringExtra(EXTRA_GOAL).orEmpty()
                val title = intent.getStringExtra(EXTRA_TITLE)
                val plan = intent.getStringArrayListExtra(EXTRA_PLAN)?.toList().orEmpty()
                val thread = intent.getStringExtra(EXTRA_THREAD).orEmpty()
                if (goal.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
                val initial = AgentUiState(
                    phase = AgentPhase.LOADING, goal = goal,
                    title = title?.takeIf { it.isNotBlank() } ?: Humanizer.fallbackTitle(goal),
                    plan = plan, action = Humanizer.loading, threadId = thread,
                )
                startForeground(NOTIFICATION_ID, LiveUpdate.running(this, initial), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                getSystemService(NotificationManager::class.java).cancel(ReturnToApp.RESULT_ID)
                AgentController.start(this, goal, title, plan, lifecycleScope, thread)
                watch()
            }
        }
        val starting = intent?.action == ACTION_START || intent?.action == ACTION_RETRY
        if (!starting && watcher == null && !AgentController.state.value.active) stopSelf()
        return START_NOT_STICKY
    }

    private fun watch() {
        watcher?.cancel()
        watcher = lifecycleScope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            var sawActive = false
            var confirmShown = false
            var lastKey: String? = null
            AgentController.state.collect { s ->
                if (s.active) {
                    sawActive = true
                    // Re-post only when something visible changed: constant re-posting can swallow
                    // taps on the notification buttons and hits the Live Update rate limit.
                    val key = LiveUpdate.key(s)
                    if (key != lastKey) {
                        lastKey = key
                        nm.notify(NOTIFICATION_ID, LiveUpdate.running(this@AgentService, s))
                    }
                    val needConfirm = s.phase == AgentPhase.CONFIRM && s.confirmText != null
                    if (needConfirm && !confirmShown) {
                        nm.notify(CONFIRM_ID, LiveUpdate.confirm(this@AgentService, s.confirmText.orEmpty()))
                        confirmShown = true
                    } else if (!needConfirm && confirmShown) {
                        nm.cancel(CONFIRM_ID)
                        confirmShown = false
                    }
                    delay(350)
                } else if (sawActive) {
                    nm.cancel(CONFIRM_ID)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    nm.notify(NOTIFICATION_ID, LiveUpdate.ended(this@AgentService, s))
                    RunWakeLock.release()
                    stopSelf()
                    watcher?.cancel()
                }
            }
        }
    }

    override fun onDestroy() {
        if (AgentController.state.value.active) AgentController.stop()
        RunWakeLock.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "start"
        const val ACTION_RETRY = "retry"
        const val ACTION_STOP = "stop"
        const val ACTION_APPROVE = "approve"
        const val ACTION_DENY = "deny"
        const val EXTRA_GOAL = "goal"
        const val EXTRA_TITLE = "title"
        const val EXTRA_PLAN = "plan"
        const val EXTRA_THREAD = "thread"
        const val NOTIFICATION_ID = 42
        const val CONFIRM_ID = 43

        fun intent(context: Context, action: String, goal: String, title: String?, plan: List<String>, thread: String = ""): Intent =
            Intent(context, AgentService::class.java).setAction(action)
                .putExtra(EXTRA_GOAL, goal)
                .putExtra(EXTRA_TITLE, title)
                .putStringArrayListExtra(EXTRA_PLAN, ArrayList(plan))
                .putExtra(EXTRA_THREAD, thread)

        fun start(context: Context, goal: String, title: String? = null, plan: List<String> = emptyList(), thread: String = "") {
            AgentController.reset()
            ContextCompat.startForegroundService(context, intent(context, ACTION_START, goal, title, plan, thread))
        }

        /** 再試行 for any run in the chat: stops a run still going, then runs the same request in the same chat. */
        fun retryRun(context: Context, goal: String, title: String?, plan: List<String>, thread: String) {
            if (goal.isBlank()) return
            AgentController.stop()
            AgentController.reset()
            ContextCompat.startForegroundService(context, intent(context, ACTION_RETRY, goal, title, plan, thread))
        }

        /** 再試行: stops anything still running (same path as 停止) and runs the same goal again. */
        fun retry(context: Context) {
            val s = AgentController.state.value
            if (s.goal.isBlank()) return
            AgentController.stop()
            AgentController.reset()
            ContextCompat.startForegroundService(context, intent(context, ACTION_RETRY, s.goal, s.title, s.plan, s.threadId))
        }

        /** 停止: the same path as the notification button. */
        fun stop(@Suppress("UNUSED_PARAMETER") context: Context) {
            AgentController.stop()
        }
    }
}
