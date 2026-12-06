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
    /** Material error red, used for the progress bar while an error is shown. */
    private const val ERROR_COLOR = 0xFFB3261E.toInt()

    // Request codes: unique per action so PendingIntents never replace each other.
    private const val RC_STOP = 2
    private const val RC_APPROVE = 3
    private const val RC_DENY = 4
    private const val RC_CONFIRM_APPROVE = 5
    private const val RC_CONFIRM_DENY = 6
    private const val RC_RETRY = 7
    private const val RC_OPEN = 8

    /** What the running notification shows; the service re-posts only when this changes. */
    fun key(s: AgentUiState): String = listOf(
        s.phase, s.title, Humanizer.ellipsize(s.reasoning, 70), s.action?.text, s.action?.kind, s.step, s.maxSteps,
        s.plan.size, s.planIndex, s.confirmText, s.error?.at,
    ).joinToString("|")

    fun running(context: Context, s: AgentUiState): Notification {
        val err = s.error
        val reasoning = Humanizer.ellipsize(s.reasoning, 70)
        val action = when {
            s.phase == AgentPhase.CONFIRM -> "確認待ち: " + Humanizer.ellipsize(s.confirmText.orEmpty(), 40)
            else -> s.action?.text ?: s.phase.label
        }
        val text = if (err != null) err.line
        else listOf(reasoning, action).filter { it.isNotBlank() }.joinToString("\n")
        val chip = when {
            err != null -> "エラー"
            s.phase == AgentPhase.CONFIRM -> "確認待ち"
            s.phase == AgentPhase.LOADING -> "準備中"
            else -> s.action?.kind?.chip ?: s.phase.label
        }
        val sub = if (s.plan.isNotEmpty()) {
            "ステップ ${(s.planIndex + 1).coerceAtMost(s.plan.size)}/${s.plan.size}"
        } else if (s.step > 0) "操作 ${s.step}" else null

        val b = base(context, s.title, s.threadId)
            .setContentText(text.ifBlank { s.phase.label })
            .setSubText(sub)
            .setStyle(progressStyle(context, s, finished = false, error = err != null))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chip)
            .addAction(R.drawable.ic_stop, "停止", receiver(context, AgentActionReceiver.ACTION_STOP, RC_STOP))
        if (s.phase == AgentPhase.CONFIRM) {
            b.addAction(R.drawable.ic_check, "許可", receiver(context, AgentActionReceiver.ACTION_APPROVE, RC_APPROVE))
            b.addAction(R.drawable.ic_close, "拒否", receiver(context, AgentActionReceiver.ACTION_DENY, RC_DENY))
        }
        return b.build()
    }

    /**
     * Final state after the run, dismissable: 完了 with the summary, 停止しました, or エラー with the
     * reason. Stopped and failed runs get 再試行 (same goal again) and 開く.
     */
    fun ended(context: Context, s: AgentUiState): Notification {
        val done = s.phase == AgentPhase.FINISHED
        val failed = s.phase == AgentPhase.FAILED
        val headline = when (s.phase) {
            AgentPhase.FINISHED -> "完了"
            AgentPhase.STOPPED -> "停止しました"
            AgentPhase.FAILED -> "エラー"
            else -> "終了しました"
        }
        val body = when {
            failed -> (s.error?.message ?: s.message.trimEnd('。').ifBlank { "エラーが発生しました" }) + "。停止しました"
            else -> s.message.ifBlank { headline }
        }
        val body2 = if (done && s.answer.isNotBlank()) s.answer else body
        val b = base(context, s.title, s.threadId)
            .setContentText(body2)
            .setSubText(headline)
            .setStyle(
                if (done) progressStyle(context, s, finished = true, error = false)
                else NotificationCompat.BigTextStyle().bigText(body2)
            )
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(if (failed) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_STATUS)
            .setShortCriticalText(headline)
            .setTimeoutAfter(30 * 60 * 1000L)
        if (!done && s.goal.isNotBlank()) {
            b.addAction(R.drawable.ic_cursor, "再試行", retry(context, s))
            b.addAction(R.drawable.ic_check, "開く", open(context, RC_OPEN, s.threadId))
        }
        return b.build()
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
            .addAction(R.drawable.ic_check, "許可", receiver(context, AgentActionReceiver.ACTION_APPROVE, RC_CONFIRM_APPROVE))
            .addAction(R.drawable.ic_close, "拒否", receiver(context, AgentActionReceiver.ACTION_DENY, RC_CONFIRM_DENY))
            .build()

    private fun base(context: Context, title: String, thread: String) =
        NotificationCompat.Builder(context, PixelOperatorApp.CHANNEL_AGENT)
            .setSmallIcon(R.drawable.ic_cursor)
            .setContentTitle(title.ifBlank { "Pixel Operator" })
            .setContentIntent(open(context, 0, thread))
            .setShowWhen(true)

    private fun progressStyle(context: Context, s: AgentUiState, finished: Boolean, error: Boolean): NotificationCompat.ProgressStyle {
        val style = NotificationCompat.ProgressStyle()
            .setStyledByProgress(!error)
            .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_cursor))
        if (s.plan.isNotEmpty()) {
            val n = s.plan.size
            style.setProgressSegments(List(n) { segment(SEGMENT, error).setId(it) })
            if (n > 1) {
                style.setProgressPoints(List(n - 1) { NotificationCompat.ProgressStyle.Point((it + 1) * SEGMENT).setId(it) })
            }
            val pos = if (finished) n * SEGMENT else (s.planIndex.coerceIn(0, n - 1) * SEGMENT + SEGMENT / 2)
            style.setProgress(pos)
        } else {
            val max = s.maxSteps.coerceAtLeast(1)
            style.setProgressSegments(listOf(segment(max, error)))
            style.setProgress(if (finished) max else s.step.coerceIn(0, max))
            if (s.phase == AgentPhase.LOADING && !error) style.setProgressIndeterminate(true)
        }
        return style
    }

    private fun segment(length: Int, error: Boolean): NotificationCompat.ProgressStyle.Segment {
        val seg = NotificationCompat.ProgressStyle.Segment(length)
        if (error) seg.setColor(ERROR_COLOR)
        return seg
    }

    /** Opens the app on the chat of [thread] (the result of the run) when given. */
    fun open(context: Context, code: Int = 0, thread: String = ""): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_OPEN_THREAD, thread),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Explicit broadcast to the in-process, non-exported [AgentActionReceiver]. */
    private fun receiver(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context, code,
        Intent(context, AgentActionReceiver::class.java).setAction(action).setPackage(context.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** 再試行: starts the agent service again with the same goal, title and plan. */
    private fun retry(context: Context, s: AgentUiState): PendingIntent = PendingIntent.getForegroundService(
        context, RC_RETRY,
        AgentService.intent(context, AgentService.ACTION_RETRY, s.goal, s.title, s.plan, s.threadId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
