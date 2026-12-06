package com.orokichi.pixeloperator.agent

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.orokichi.pixeloperator.MainActivity
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.R

/**
 * 終わったらアプリに戻る: when a run ends (完了, エラー, 停止), Pixel Operator is brought back to the
 * front on the chat of that run. The activity is started from the accessibility service, which is
 * exempt from background activity start limits. If the app is still not in front shortly after
 * (start refused, screen locked), a heads-up notification opens the result instead.
 */
object ReturnToApp {
    private const val TAG = "PixelOpReturn"
    const val RESULT_ID = 44
    private const val RC_RESULT = 9
    private const val CHECK_MS = 2_000L
    private val main = Handler(Looper.getMainLooper())

    fun bring(app: Context, runId: String, thread: String, title: String, headline: String, body: String) {
        main.post {
            if (MainActivity.visible) return@post
            val intent = Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(MainActivity.EXTRA_OPEN_THREAD, thread)
                .putExtra(MainActivity.EXTRA_OPEN_RUN, runId)
            val service = OperatorAccessibilityService.instance
            val started = runCatching {
                (service ?: app).startActivity(intent)
                true
            }.getOrElse {
                Log.w(TAG, "activity start failed: ${it.javaClass.simpleName}")
                false
            }
            main.postDelayed({
                if (!MainActivity.visible) {
                    Log.i(TAG, "app not in front after return (started=$started), showing result notification")
                    notifyResult(app, thread, title, headline, body)
                }
            }, if (started) CHECK_MS else 0L)
        }
    }

    private fun notifyResult(app: Context, thread: String, title: String, headline: String, body: String) {
        runCatching {
            val nm = app.getSystemService(NotificationManager::class.java)
            // The ended Live Update says the same thing; keep only the result notification.
            nm.cancel(AgentService.NOTIFICATION_ID)
            val text = body.ifBlank { headline }
            val n = NotificationCompat.Builder(app, PixelOperatorApp.CHANNEL_RESULT)
                .setSmallIcon(R.drawable.ic_cursor)
                .setContentTitle("$headline · ${title.ifBlank { "Pixel Operator" }}")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(LiveUpdate.open(app, RC_RESULT, thread))
                .addAction(R.drawable.ic_check, "結果を見る", LiveUpdate.open(app, RC_RESULT, thread))
                .setTimeoutAfter(30 * 60 * 1000L)
                .build()
            nm.notify(RESULT_ID, n)
        }
    }
}
