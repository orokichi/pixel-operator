package com.orokichi.pixeloperator.llm

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.agent.AgentException
import com.orokichi.pixeloperator.agent.ErrorClassifier
import com.orokichi.pixeloperator.agent.ErrorKind
import com.orokichi.pixeloperator.data.BackendPref
import com.orokichi.pixeloperator.model.ModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class LoadedEngine(
    val engine: Engine,
    val model: ModelSpec,
    val backend: String,
    /** Why GPU could not be used when it was requested and CPU was used instead. */
    val gpuError: Throwable? = null,
)

/**
 * Holds one LiteRT-LM engine at a time. GPU is tried first when requested and falls back to CPU.
 */
object LlmRuntime {
    const val MAX_TOKENS = 8192

    private val mutex = Mutex()
    private var current: LoadedEngine? = null
    private var currentKey: String? = null

    val loaded: LoadedEngine? get() = current

    suspend fun obtain(context: Context, model: ModelSpec, pref: BackendPref): LoadedEngine = mutex.withLock {
        withContext(Dispatchers.IO) {
            val key = "${model.id}/${pref.name}"
            val existing = current
            if (existing != null && currentKey == key) return@withContext existing
            existing?.let { runCatching { it.engine.close() } }
            current = null
            currentKey = null

            val repo = (context.applicationContext as PixelOperatorApp).models
            if (!repo.isDownloaded(model) || !repo.fileFor(model).exists()) {
                throw AgentException(ErrorKind.MODEL_MISSING, "${model.title}")
            }
            val path = repo.fileFor(model).absolutePath
            val cacheDir = context.cacheDir.path

            var loadedEngine: LoadedEngine? = null
            var gpuError: Throwable? = null
            if (pref == BackendPref.GPU) {
                val e = Engine(EngineConfig(modelPath = path, backend = Backend.GPU(), maxNumTokens = MAX_TOKENS, cacheDir = cacheDir))
                try {
                    e.initialize()
                    loadedEngine = LoadedEngine(e, model, "GPU")
                } catch (t: Throwable) {
                    gpuError = t
                    runCatching { e.close() }
                }
            }
            if (loadedEngine == null) {
                val e = Engine(EngineConfig(modelPath = path, backend = Backend.CPU(), maxNumTokens = MAX_TOKENS, cacheDir = cacheDir))
                try {
                    e.initialize()
                } catch (t: Throwable) {
                    runCatching { e.close() }
                    val oom = t is OutOfMemoryError || (t.message ?: "").lowercase().contains("memory")
                    throw AgentException(
                        if (oom) ErrorKind.OUT_OF_MEMORY else ErrorKind.MODEL_LOAD,
                        ErrorClassifier.detailOf(t) + (gpuError?.let { " / GPU: " + ErrorClassifier.detailOf(it) } ?: ""),
                        t,
                    )
                }
                loadedEngine = LoadedEngine(e, model, if (pref == BackendPref.GPU) "CPU（GPU から切替）" else "CPU", gpuError)
            }
            val result: LoadedEngine = loadedEngine ?: error("engine not loaded")
            current = result
            currentKey = key
            result
        }
    }

    suspend fun release() = mutex.withLock {
        current?.let { runCatching { it.engine.close() } }
        current = null
        currentKey = null
    }
}
