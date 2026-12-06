package com.orokichi.pixeloperator.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class StepKind { INFO, MODEL, TOOL, RESULT, CONFIRM, ERROR, PLAN, CHECK }

enum class RunStatus(val label: String) {
    RUNNING("実行中"), SUCCESS("完了"), FAILED("失敗"), STOPPED("停止"), LIMIT("上限到達")
}

data class StepRecord(
    val index: Int,
    val kind: StepKind,
    val title: String,
    val detail: String,
    val time: Long = System.currentTimeMillis(),
    /** ActionKind name for TOOL steps; empty for records written by v1.0. */
    val action: String = "",
)

data class RunRecord(
    val id: String,
    val goal: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val status: RunStatus = RunStatus.RUNNING,
    val summary: String = "",
    val model: String = "",
    val backend: String = "",
    val steps: List<StepRecord> = emptyList(),
    val title: String = "",
    val plan: List<String> = emptyList(),
    /** Final user-facing answer (information the user asked for), separate from [summary]. */
    val answer: String = "",
    /** Chat the run belongs to; empty for runs written before v1.3.0 (each is its own chat). */
    val threadId: String = "",
) {
    val thread: String get() = threadId.ifBlank { id }
}

class HistoryStore(context: Context) {
    private val file = File(context.filesDir, "history.json")
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _runs = MutableStateFlow<List<RunRecord>>(emptyList())
    val runs: StateFlow<List<RunRecord>> = _runs

    init {
        scope.launch { _runs.value = load() }
    }

    fun upsert(run: RunRecord) {
        val list = _runs.value.toMutableList()
        val i = list.indexOfFirst { it.id == run.id }
        if (i >= 0) list[i] = run else list.add(0, run)
        _runs.value = list.take(MAX_RUNS)
        persist()
    }

    fun delete(id: String) {
        _runs.value = _runs.value.filterNot { it.id == id }
        persist()
    }

    fun deleteThread(thread: String) {
        _runs.value = _runs.value.filterNot { it.thread == thread }
        persist()
    }

    fun clear() {
        _runs.value = emptyList()
        persist()
    }

    private fun persist() {
        val snapshot = _runs.value
        scope.launch {
            mutex.withLock {
                runCatching {
                    val tmp = File(file.parentFile, "history.json.tmp")
                    tmp.writeText(toJson(snapshot).toString())
                    tmp.renameTo(file)
                }
            }
        }
    }

    private fun load(): List<RunRecord> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }.map {
            // A run that was still "running" when the app died is shown as stopped.
            if (it.status == RunStatus.RUNNING) it.copy(status = RunStatus.STOPPED) else it
        }
    }.getOrDefault(emptyList())

    private fun toJson(list: List<RunRecord>) = JSONArray().apply {
        list.forEach { r ->
            put(JSONObject().apply {
                put("id", r.id); put("goal", r.goal); put("startedAt", r.startedAt)
                put("endedAt", r.endedAt ?: 0L); put("status", r.status.name); put("summary", r.summary)
                put("model", r.model); put("backend", r.backend); put("title", r.title)
                put("plan", JSONArray(r.plan))
                put("answer", r.answer); put("thread", r.threadId)
                put("steps", JSONArray().apply {
                    r.steps.forEach { s ->
                        put(JSONObject().apply {
                            put("i", s.index); put("k", s.kind.name); put("t", s.title)
                            put("d", s.detail); put("time", s.time); put("a", s.action)
                        })
                    }
                })
            })
        }
    }

    private fun fromJson(o: JSONObject): RunRecord {
        val stepsArr = o.optJSONArray("steps") ?: JSONArray()
        val steps = (0 until stepsArr.length()).map {
            val s = stepsArr.getJSONObject(it)
            StepRecord(
                index = s.optInt("i"),
                kind = runCatching { StepKind.valueOf(s.optString("k")) }.getOrDefault(StepKind.INFO),
                title = s.optString("t"),
                detail = s.optString("d"),
                time = s.optLong("time"),
                action = s.optString("a"),
            )
        }
        return RunRecord(
            id = o.optString("id"),
            goal = o.optString("goal"),
            startedAt = o.optLong("startedAt"),
            endedAt = o.optLong("endedAt").takeIf { it > 0 },
            status = runCatching { RunStatus.valueOf(o.optString("status")) }.getOrDefault(RunStatus.STOPPED),
            summary = o.optString("summary"),
            model = o.optString("model"),
            backend = o.optString("backend"),
            steps = steps,
            title = o.optString("title"),
            plan = o.optJSONArray("plan")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
            answer = o.optString("answer"),
            threadId = o.optString("thread"),
        )
    }

    companion object { const val MAX_RUNS = 100 }
}
