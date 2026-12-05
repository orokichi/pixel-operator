package com.orokichi.pixeloperator.agent

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.orokichi.pixeloperator.MainActivity
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.R

/**
 * Builds the running task as an Android 16 Live Update: a promoted ongoing notification with
 * ProgressStyle. On older Android the same notification shows as a normal ongoing one with a
 * progress bar (NotificationCompat handles the fallback).
 *
 * Layout, top to bottom: task name (title), model reasoning, current action, progress bar
 * (one segment per plan step, or steps used of the limit without a plan).
 */
object LiveUpdate {
    private const val SEGMENT = 100

    fun running(context: Context, s: AgentUiState): Notification {
        val reasoning = Humanizer.ellipsize(s.reasoning, 70)
        val action = when {
            s.phase == AgentPhase.CONFIRM -> "確認待ち: " + Humanizer.ellipsize(s.confirmText.orEmpty(), 40)
            else -> s.action?.text ?: s.phase.label
        }
        val text = listOf(reasoning, action).filter { it.isNotBlank() }.joinToString("\n")
        val chip = when (s.phase) {
            AgentPhase.CONFIRM -> "確認待ち"
            AgentPhase.LOADING -> "準備中"
            else -> s.action?.kind?.chip ?: s.phase.label
        }
        val sub = if (s.plan.isNotEmpty()) {
            "ステップ ${(s.planIndex + 1).coerceAtMost(s.plan.size)}/${s.plan.size}"
        } else if (s.step > 0) "操作 ${s.step}" else null

        val b = base(context, s.title)
            .setContentText(text.ifBlank { s.phase.label })
            .setSubText(sub)
            .setStyle(progressStyle(context, s, finished = false))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chip)
            .addAction(R.drawable.ic_stop, "停止", service(context, AgentService.ACTION_STOP, 2))
        if (s.phase == AgentPhase.CONFIRM) {
            b.addAction(R.drawable.ic_check, "許可", service(context, AgentService.ACTION_APPROVE, 3))
            b.addAction(R.drawable.ic_close, "拒否", service(context, AgentService.ACTION_DENY, 4))
        }
        return b.build()
    }

    /** Final state after the run: completed with the summary, or why it ended. Dismissable. */
    fun ended(context: Context, s: AgentUiState): Notification {
        val done = s.phase == AgentPhase.FINISHED
        val headline = when (s.phase) {
            AgentPhase.FINISHED -> "完了"
            AgentPhase.STOPPED -> "停止しました"
            else -> "終了しました"
        }
        return base(context, s.title)
            .setContentText(s.message.ifBlank { headline })
            .setSubText(headline)
            .setStyle(
                if (done) progressStyle(context, s, finished = true)
                else NotificationCompat.BigTextStyle().bigText(s.message.ifBlank { headline })
            )
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setTimeoutAfter(30 * 60 * 1000L)
            .build()
    }

    /** Heads-up request to approve a risky action, with 許可 / 拒否 buttons. */
    fun confirm(context: Context, text: String): Notification =
        NotificationCompat.Builder(context, PixelOperatorApp.CHANNEL_CONFIRM)
            .setSmallIcon(R.drawable.ic_cursor)
            .setContentTitle("操作の確認")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open(context))
            .addAction(R.drawable.ic_check, "許可", service(context, AgentService.ACTION_APPROVE, 5))
            .addAction(R.drawable.ic_close, "拒否", service(context, AgentService.ACTION_DENY, 6))
            .build()

    private fun base(context: Context, title: String) =
        NotificationCompat.Builder(context, PixelOperatorApp.CHANNEL_AGENT)
            .setSmallIcon(R.drawable.ic_cursor)
            .setContentTitle(title.ifBlank { "Pixel Operator" })
            .setContentIntent(open(context))
            .setShowWhen(true)

    private fun progressStyle(context: Context, s: AgentUiState, finished: Boolean): NotificationCompat.ProgressStyle {
        val style = NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_cursor))
        if (s.plan.isNotEmpty()) {
            val n = s.plan.size
            style.setProgressSegments(List(n) { NotificationCompat.ProgressStyle.Segment(SEGMENT).setId(it) })
            if (n > 1) {
                style.setProgressPoints(List(n - 1) { NotificationCompat.ProgressStyle.Point((it + 1) * SEGMENT).setId(it) })
            }
            val pos = if (finished) n * SEGMENT else (s.planIndex.coerceIn(0, n - 1) * SEGMENT + SEGMENT / 2)
            style.setProgress(pos)
        } else {
            val max = s.maxSteps.coerceAtLeast(1)
            style.setProgressSegments(listOf(NotificationCompat.ProgressStyle.Segment(max)))
            style.setProgress(if (finished) max else s.step.coerceIn(0, max))
            if (s.phase == AgentPhase.LOADING) style.setProgressIndeterminate(true)
        }
        return style
    }

    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun service(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getService(
        context, code, Intent(context, AgentService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
