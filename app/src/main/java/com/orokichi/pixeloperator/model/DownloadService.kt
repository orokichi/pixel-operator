package com.orokichi.pixeloperator.model

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.orokichi.pixeloperator.MainActivity
import com.orokichi.pixeloperator.PixelOperatorApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.currentCoroutineContext

/**
 * Foreground service that downloads a model file with HTTP Range resume.
 * Partial data is kept in "<file>.part" so an interrupted download continues where it stopped.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val repo get() = (application as PixelOperatorApp).models

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                job?.cancel()
                repo.publish(DownloadState.Idle)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val spec = ModelSpec.byId(intent.getStringExtra(EXTRA_MODEL) ?: ModelSpec.E2B.id)
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(spec, 0f, "準備中"),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
                if (job?.isActive != true) {
                    job = scope.launch { runDownload(spec) }
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runDownload(spec: ModelSpec) {
        if (repo.isDownloaded(spec)) {
            repo.publish(DownloadState.Done(spec))
            finish()
            return
        }
        if (!repo.hasSpaceFor(spec)) {
            repo.publish(
                DownloadState.Failed(
                    spec,
                    "空き容量が足りません。${formatBytes(repo.requiredBytes(spec))} 必要です（空き ${formatBytes(repo.freeBytes())}）。",
                )
            )
            finish()
            return
        }
        var attempt = 0
        while (true) {
            try {
                download(spec)
                repo.publish(DownloadState.Done(spec))
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                attempt++
                if (attempt > MAX_RETRIES) {
                    repo.publish(DownloadState.Failed(spec, "ダウンロードに失敗しました: ${e.message ?: e.javaClass.simpleName}"))
                    break
                }
                delay(2_000L * attempt)
            }
        }
        finish()
    }

    private fun finish() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun download(spec: ModelSpec) {
        val part = repo.partFileFor(spec)
        val dest = repo.fileFor(spec)
        var have = if (part.exists()) part.length() else 0L
        if (have > spec.sizeBytes) { part.delete(); have = 0L }

        var url = URL(spec.url)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "PixelOperator/1.0 (Android)")
                if (have > 0) setRequestProperty("Range", "bytes=$have-")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location") ?: throw IOException("redirect without location")
                conn.disconnect()
                url = URL(url, location)
                if (++redirects > 10) throw IOException("too many redirects")
                continue
            }
            break
        }

        val code = conn.responseCode
        val append = when (code) {
            206 -> true
            200 -> { have = 0L; false }
            416 -> {
                conn.disconnect()
                if (part.length() == spec.sizeBytes) { moveIntoPlace(part, dest); return }
                part.delete(); throw IOException("range not satisfiable")
            }
            else -> { conn.disconnect(); throw IOException("HTTP $code") }
        }

        val total = spec.sizeBytes
        var lastEmit = 0L
        var lastBytes = have
        var speed = 0L
        try {
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        have += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 500) {
                            if (lastEmit > 0) speed = ((have - lastBytes) * 1000) / (now - lastEmit).coerceAtLeast(1)
                            lastEmit = now
                            lastBytes = have
                            repo.publish(DownloadState.Running(spec, have, total, speed))
                            notifyProgress(spec, have.toFloat() / total, "${formatBytes(have)} / ${formatBytes(total)}")
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (part.length() != total) throw IOException("incomplete (${part.length()} / $total)")
        moveIntoPlace(part, dest)
    }

    private fun moveIntoPlace(part: File, dest: File) {
        dest.delete()
        if (!part.renameTo(dest)) throw IOException("rename failed")
    }

    private fun notifyProgress(spec: ModelSpec, fraction: Float, text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(spec, fraction, text))
    }

    private fun buildNotification(spec: ModelSpec, fraction: Float, text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, PixelOperatorApp.CHANNEL_DOWNLOAD)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("${spec.title} をダウンロード中")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(open)
            .setProgress(1000, (fraction * 1000).toInt(), fraction <= 0f)
            .addAction(0, "キャンセル", cancel)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "start"
        const val ACTION_CANCEL = "cancel"
        const val EXTRA_MODEL = "model"
        const val NOTIFICATION_ID = 41
        const val MAX_RETRIES = 6
    }
}
