package com.orokichi.pixeloperator.model

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.StatFs
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(
        val model: ModelSpec,
        val downloaded: Long,
        val total: Long,
        val bytesPerSecond: Long,
    ) : DownloadState {
        val fraction: Float get() = if (total > 0) (downloaded.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
    }
    data class Done(val model: ModelSpec) : DownloadState
    data class Failed(val model: ModelSpec, val message: String) : DownloadState
}

class ModelRepository(private val context: Context) {
    private val _state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = _state

    /** Bumped whenever a model file appears or disappears, so the UI can recompose. */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    val dir: File get() = File(context.filesDir, "models").apply { mkdirs() }

    fun fileFor(spec: ModelSpec) = File(dir, spec.fileName)
    fun partFileFor(spec: ModelSpec) = File(dir, spec.fileName + ".part")

    fun isDownloaded(spec: ModelSpec): Boolean {
        val f = fileFor(spec)
        return f.exists() && f.length() == spec.sizeBytes
    }

    fun partialBytes(spec: ModelSpec): Long = partFileFor(spec).let { if (it.exists()) it.length() else 0L }

    fun freeBytes(): Long = runCatching { StatFs(context.filesDir.path).availableBytes }.getOrDefault(0L)

    /** Bytes still needed plus a safety margin for the runtime cache. */
    fun requiredBytes(spec: ModelSpec): Long = (spec.sizeBytes - partialBytes(spec)).coerceAtLeast(0) + SAFETY_MARGIN

    fun hasSpaceFor(spec: ModelSpec): Boolean = freeBytes() >= requiredBytes(spec)

    fun totalRamGb(): Double {
        val am = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem / 1_073_741_824.0
    }

    fun delete(spec: ModelSpec) {
        fileFor(spec).delete()
        partFileFor(spec).delete()
        _revision.value++
        if ((state.value as? DownloadState.Done)?.model == spec) _state.value = DownloadState.Idle
    }

    fun startDownload(spec: ModelSpec) {
        val intent = Intent(context, DownloadService::class.java)
            .setAction(DownloadService.ACTION_START)
            .putExtra(DownloadService.EXTRA_MODEL, spec.id)
        ContextCompat.startForegroundService(context, intent)
    }

    fun cancelDownload() {
        val intent = Intent(context, DownloadService::class.java).setAction(DownloadService.ACTION_CANCEL)
        context.startService(intent)
    }

    internal fun publish(state: DownloadState) {
        _state.value = state
        if (state is DownloadState.Done) _revision.value++
    }

    companion object {
        const val SAFETY_MARGIN = 400L * 1024 * 1024
    }
}
