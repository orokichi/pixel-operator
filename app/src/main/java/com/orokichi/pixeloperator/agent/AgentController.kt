package com.orokichi.pixeloperator.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.ToolCall
import com.google.ai.edge.litertlm.tool
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.data.RunRecord
import com.orokichi.pixeloperator.data.RunStatus
import com.orokichi.pixeloperator.data.StepKind
import com.orokichi.pixeloperator.data.StepRecord
import com.orokichi.pixeloperator.llm.LlmRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class AgentPhase(val label: String) {
    IDLE("待機中"),
    LOADING("準備中"),
    READING("画面を認識中"),
    THINKING("考え中"),
    ACTING("操作中"),
    CHECKING("達成を確認中"),
    ANSWERING("回答を作成中"),
    CONFIRM("確認待ち"),
    FINISHED("完了"),
    FAILED("エラー"),
    STOPPED("停止しました"),
}

data class AgentUiState(
    val phase: AgentPhase = AgentPhase.IDLE,
    val goal: String = "",
    /** Short task name shown as the notification title. */
    val title: String = "",
    val step: Int = 0,
    val maxSteps: Int = 0,
    /** Display-safe summary of what the model is thinking. */
    val reasoning: String = "",
    /** Display-safe description of the current action. */
    val action: ActionDisplay? = null,
    val plan: List<String> = emptyList(),
    /** 0-based index of the plan step in progress. */
    val planIndex: Int = 0,
    /** Last plan change, shown as "プランを変更: ...". */
    val planNote: String? = null,
    val confirmText: String? = null,
    val message: String = "",
    val backend: String = "",
    val runId: String? = null,
    /** Current error: recoverable ones clear after a few seconds, a fatal one stays with the ended run. */
    val error: AgentError? = null,
    /** Final answer for the user (information they asked for), set when the run ends. */
    val answer: String = "",
    /** Chat the run belongs to. */
    val threadId: String = "",
) {
    val active: Boolean
        get() = phase == AgentPhase.LOADING || phase == AgentPhase.READING || phase == AgentPhase.THINKING ||
            phase == AgentPhase.ACTING || phase == AgentPhase.CHECKING || phase == AgentPhase.CONFIRM ||
            phase == AgentPhase.ANSWERING

    /** Overall progress 0..1: plan steps when there is a plan, otherwise steps used of the limit. */
    val progress: Float
        get() = when {
            phase == AgentPhase.FINISHED -> 1f
            plan.isNotEmpty() -> ((planIndex + 0.5f) / plan.size).coerceIn(0f, 1f)
            maxSteps > 0 -> (step.toFloat() / maxSteps).coerceIn(0f, 1f)
            else -> 0f
        }
}

enum class PlanPhase { IDLE, GENERATING, READY, ERROR }

data class PlanUiState(
    val phase: PlanPhase = PlanPhase.IDLE,
    val goal: String = "",
    val title: String = "",
    val steps: List<String> = emptyList(),
    val stream: String = "",
    val error: String? = null,
    /** Chat the plan was asked in; the approved run joins it. */
    val threadId: String = "",
    /** Shown under the steps, e.g. that this is a simple fallback plan. */
    val note: String? = null,
    /** The steps come from the goal and the skill pack, not from Gemma. */
    val fallback: Boolean = false,
    /** The change the user asked for with 修正 (shown while regenerating). */
    val feedback: String = "",
)

/**
 * Runs the agent loop: screen snapshot -> model -> tool call -> execute -> observe -> goal check.
 * One run at a time. [stop] is the kill switch: it cancels inference and the loop immediately.
 * Plan mode: [proposePlan] asks Gemma for numbered steps before a run; the approved plan is put
 * into the system prompt and drives the Live Update progress segments.
 */
object AgentController {
    private val _state = MutableStateFlow(AgentUiState())
    val state: StateFlow<AgentUiState> = _state

    private val _plan = MutableStateFlow(PlanUiState())
    val plan: StateFlow<PlanUiState> = _plan

    private var job: Job? = null
    private var planJob: Job? = null
    /** Plan generation outlives the screen that asked for it (tab switches, rotation). */
    private val planScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var conversation: Conversation? = null
    @Volatile private var pendingConfirm: CompletableDeferred<Boolean>? = null
    @Volatile private var verifyAvailable = true
    /** Throwaway conversation in use (title, goal check, plan), so stop can interrupt it too. */
    @Volatile private var askConversation: Conversation? = null
    @Volatile private var stopRequested = false
    @Volatile private var endedRunId: String? = null
    @Volatile private var currentRunId: String? = null
    private var noticeJob: Job? = null

    /** How long a recoverable error stays in the Live Update and run card. */
    private const val NOTICE_MS = 3_500L
    /** One model reply may take long on CPU; past this it is treated as a timeout. */
    private const val GEN_TIMEOUT_MS = 180_000L

    private const val TAG = "PixelOpAgent"
    /** Final answer generation; past this the run ends with the summary it already has. */
    private const val ANSWER_TIMEOUT_MS = 45_000L

    @Volatile private var returnToApp = true
    /** 高速化モード for the current run (settings.speedMode, read at start). */
    @Volatile private var fast = false
    /** Per-message max tokens / thinking off; dropped for the run if the runtime rejects them. */
    @Volatile private var fastExtras = true
    /** Skills already given to Gemma in this run, so each is injected once. */
    private val injectedSkills = mutableSetOf<String>()
    private const val TIMING = "PixelOpTiming"
    private const val FAST_MAX_TOKENS = 256
    /** Earlier requests and answers in the same chat, given to Gemma as context. */
    @Volatile private var threadContext = ""

    private class InferenceTimeout : RuntimeException("timeout")

    private lateinit var record: RunRecord

    private val STATE_CHANGING = setOf(
        "tap", "long_press", "type_text", "press_enter", "scroll", "back", "home", "recents", "open_notifications", "open_app",
    )

    // ---------------------------------------------------------------- plan mode

    /** One plan attempt may take this long; past it the partial text is still parsed. */
    private const val PLAN_TIMEOUT_MS = 75_000L
    private const val PLAN_MAX_TOKENS = 320
    private const val PLAN_MIN_STEPS = 3
    private const val PLAN_MAX_STEPS = 8

    /**
     * Asks Gemma for a plan in a fresh conversation without tools (never the run's conversation,
     * whose tool format would leak into the reply). Lenient parsing; one retry with a simpler
     * prompt; if both fail, a heuristic plan built from the goal and the skill pack, so the user
     * always gets 承諾 / 修正 / キャンセル. Only model loading problems end in the error state
     * (再試行 / プランなしで実行).
     */
    fun proposePlan(context: Context, goal: String, feedback: String?, @Suppress("UNUSED_PARAMETER") scope: CoroutineScope, threadId: String? = null) {
        planJob?.cancel()
        val thread = threadId ?: _plan.value.threadId
        val previous = _plan.value.takeIf { it.phase == PlanPhase.READY && it.goal == goal && it.steps.isNotEmpty() }
        val revising = previous != null && !feedback.isNullOrBlank()
        _plan.value = PlanUiState(PlanPhase.GENERATING, goal, previous?.title.orEmpty(), emptyList(), threadId = thread, feedback = feedback?.trim().orEmpty())
        val app = context.applicationContext as PixelOperatorApp
        planJob = planScope.launch {
            val t0 = System.currentTimeMillis()
            try {
                val settings = app.settings.current()
                val loaded = LlmRuntime.obtain(context, settings.model, settings.backend)
                val hints = SkillPack.planHints(app, goal + " " + feedback.orEmpty())
                val prompt = buildString {
                    if (hints.isNotBlank()) append("参考（この端末の画面）:\n").append(hints).append("\n\n")
                    append("目標: ").append(goal).append('\n')
                    if (revising && previous != null) {
                        append("\n今の手順:\n")
                        previous.steps.forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
                        append("\nユーザーの希望: ").append(feedback).append("\nこの希望に合わせて直した手順を、同じ形式で書いてください。\n")
                    }
                }
                val show: (String) -> Unit = { partial -> _plan.update { it.copy(stream = planPreview(partial)) } }
                var parsed: Pair<String, List<String>>? = null
                val first = askGuarded(loaded.engine, AgentTools.PLAN_PROMPT, prompt, 0.2, PLAN_TIMEOUT_MS, PLAN_MAX_TOKENS, show)
                if (first != null) parsed = parsePlan(first, goal).takeIf { it.second.size >= 2 }
                Log.i(TAG, "plan attempt 1: ${first?.length ?: -1} chars -> ${parsed?.second?.size ?: 0} steps in ${System.currentTimeMillis() - t0} ms")
                if (parsed == null) {
                    _plan.update { it.copy(stream = "") }
                    val simple = buildString {
                        append("目標: ").append(goal)
                        if (revising) append("\n希望: ").append(feedback)
                    }
                    val second = askGuarded(loaded.engine, AgentTools.PLAN_RETRY_PROMPT, simple, 0.1, PLAN_TIMEOUT_MS, PLAN_MAX_TOKENS, show)
                    if (second != null) parsed = parsePlan(second, goal).takeIf { it.second.isNotEmpty() }
                    Log.i(TAG, "plan attempt 2: ${second?.length ?: -1} chars -> ${parsed?.second?.size ?: 0} steps")
                }
                val result = if (parsed != null) {
                    val title = parsed.first.ifBlank { previous?.title.orEmpty() }.ifBlank { Humanizer.fallbackTitle(goal) }
                    PlanUiState(PlanPhase.READY, goal, title, clampPlan(parsed.second, goal, app), threadId = thread)
                } else {
                    PlanUiState(
                        PlanPhase.READY, goal, Humanizer.fallbackTitle(goal), heuristicPlan(goal, app), threadId = thread,
                        note = "Gemma の提案を読み取れなかったため、簡易プランを表示しています。「修正」で作り直せます。",
                        fallback = true,
                    )
                }
                Log.i(TAG, "plan ready: ${result.steps.size} steps fallback=${result.fallback} in ${System.currentTimeMillis() - t0} ms")
                _plan.value = result
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "plan failed: ${t.javaClass.simpleName} ${t.message}")
                val friendly = when {
                    t is AgentException -> t.message
                    t is OutOfMemoryError -> ErrorKind.OUT_OF_MEMORY.message + "。"
                    else -> "プランを作成できませんでした。"
                }
                _plan.update { it.copy(phase = PlanPhase.ERROR, error = friendly, stream = "") }
            }
        }
    }

    fun cancelPlan() {
        if (!_state.value.active) runCatching { askConversation?.cancelProcess() }
        planJob?.cancel()
        planJob = null
        _plan.value = PlanUiState()
    }

    /** Clears the plan message after the plan is approved (or skipped); returns what was there. */
    fun takePlan(): PlanUiState {
        if (!_state.value.active) runCatching { askConversation?.cancelProcess() }
        planJob?.cancel()
        planJob = null
        val p = _plan.value
        _plan.value = PlanUiState()
        return p
    }

    /** Streamed plan text for the GENERATING message: only the readable lines. */
    private fun planPreview(partial: String): String =
        Humanizer.plain(stripThinking(partial), 800).lines().filter { it.isNotBlank() }.takeLast(8).joinToString("\n")

    private val thinkingBlock = Regex("(?s)<\\|channel\\|?>\\s*thought.*?(<channel\\|>|$)|<think>.*?(</think>|$)")

    private fun stripThinking(text: String): String = text.replace(thinkingBlock, "\n")

    fun parsePlan(text: String, goal: String): Pair<String, List<String>> {
        val clean = stripThinking(text)
        var title = ""
        val rest = StringBuilder()
        val titleRe = Regex("^(タイトル|title|タスク名|件名|名前)\\s*[:：]\\s*(.+)$", RegexOption.IGNORE_CASE)
        for (line in clean.lines()) {
            val t = line.replace("**", "").trim().trim('*', '#', ' ', '_')
            val m = titleRe.find(t)
            if (m != null && title.isEmpty()) title = m.groupValues[2] else rest.append(line).append('\n')
        }
        // JSON forms: {"title": ..., "steps": [...]} or a bare array.
        val json = parseJsonPlan(clean)
        if (title.isEmpty() && json?.first?.isNotBlank() == true) title = json.first
        title = Humanizer.ellipsize(Humanizer.plain(title).trim('「', '」', '"', '*', ' ', '_'), 20)
        val steps = parseSteps(rest.toString()).ifEmpty { json?.second.orEmpty() }
        return title to steps
    }

    private fun parseJsonPlan(text: String): Pair<String, List<String>>? = runCatching {
        val start = text.indexOfFirst { it == '{' || it == '[' }
        if (start < 0) return null
        val body = text.substring(start).replace("```", "")
        fun stepsOf(a: org.json.JSONArray): List<String> = (0 until a.length()).mapNotNull { i ->
            when (val v = a.get(i)) {
                is String -> v
                is org.json.JSONObject -> listOf("step", "text", "action", "description", "手順", "内容").firstNotNullOfOrNull { k -> v.optString(k).takeIf { it.isNotBlank() } }
                else -> v.toString()
            }
        }
        if (body.startsWith("[")) {
            "" to stepsOf(org.json.JSONArray(body.substring(0, body.lastIndexOf(']') + 1)))
        } else {
            val o = org.json.JSONObject(body.substring(0, body.lastIndexOf('}') + 1))
            val arr = listOf("steps", "plan", "手順", "ステップ").firstNotNullOfOrNull { o.optJSONArray(it) } ?: return null
            (listOf("title", "タイトル", "name").firstNotNullOfOrNull { k -> o.optString(k).takeIf { it.isNotBlank() } }.orEmpty()) to stepsOf(arr)
        }
    }.getOrNull()?.let { (t, st) -> t to st.map { Humanizer.ellipsize(Humanizer.plain(it).trim(), 80) }.filter { it.isNotBlank() } }

    private const val CIRCLED = "①②③④⑤⑥⑦⑧⑨⑩⑪⑫"

    /**
     * Lenient step parser: "1." "1)" "１．" "(1)" "①" "ステップ1:" "手順1" "Step 1:", bullets
     * (- • ・ * ●), and as a last resort plain lines. Preambles and closing remarks are dropped.
     */
    fun parseSteps(text: String): List<String> {
        val numbered = Regex("^[(（]?([0-9０-９]{1,2})\\s*[.)．、:：）]\\s*(?![0-9０-９])(.+)$")
        val worded = Regex("^(?:ステップ|手順|step)\\s*([0-9０-９]{1,2})\\s*[.)．、:：）]?\\s*(.+)$", RegexOption.IGNORE_CASE)
        val bullet = Regex("^[-•・*●◦▪]\\s*(.+)$")
        val lines = text.lines().map { it.replace("**", "").trim().trim('_', ' ', '#') }.filter { it.isNotEmpty() && !it.startsWith("```") }
        val out = mutableListOf<String>()
        for (l in lines) {
            val c = l.first()
            val step = when {
                c in CIRCLED -> l.drop(1)
                else -> (worded.find(l) ?: numbered.find(l))?.groupValues?.get(2) ?: bullet.find(l)?.groupValues?.get(1)
            }
            if (!step.isNullOrBlank()) out.add(step)
        }
        val raw = out.ifEmpty { lines.filterNot { isChatter(it) } }
        return raw.asSequence()
            .map { Humanizer.ellipsize(Humanizer.plain(it).trimStart('-', '–', ':', '：', ' ').trim('*', '_', ' ', '"', '「', '」').trim(), 80) }
            .filter { it.length >= 2 && !isChatter(it) }
            .distinct()
            .take(12)
            .toList()
    }

    /** Preambles like 「以下が手順です：」 or 「承知しました」 that are not steps. */
    private fun isChatter(line: String): Boolean {
        val l = line.trim()
        return l.endsWith(":") || l.endsWith("：") ||
            Regex("^(はい|承知|わかりました|了解|以下|これで|手順は|プランは|目標[:：]|例|here|sure|okay)", RegexOption.IGNORE_CASE).containsMatchIn(l) ||
            Regex("^(タイトル|title)\\s*[:：]", RegexOption.IGNORE_CASE).containsMatchIn(l)
    }

    /** Keeps a plan between 3 and 8 steps: long plans are cut, short ones get an opening and a check. */
    private fun clampPlan(steps: List<String>, goal: String, context: Context): List<String> {
        var s = steps.take(PLAN_MAX_STEPS)
        if (s.size < PLAN_MIN_STEPS) {
            val app = SkillPack.appFor(context, goal)
            val opens = s.firstOrNull()?.let { Regex("開く|開き|起動|open", RegexOption.IGNORE_CASE).containsMatchIn(it) } == true
            if (!opens && app != null) s = listOf("「$app」を開く") + s
            if (s.size < PLAN_MIN_STEPS) s = s + "結果が画面に表示されたか確認する"
            if (s.size < PLAN_MIN_STEPS) s = listOf("目的の画面を探す") + s
        }
        return s
    }

    /** Plan from the goal alone, used when Gemma's reply could not be read twice. */
    private fun heuristicPlan(goal: String, context: Context): List<String> {
        val app = SkillPack.appFor(context, goal)
        val g = Humanizer.ellipsize(Humanizer.fallbackTitle(goal), 30)
        return buildList {
            add(if (app != null) "「$app」を開く" else "目的に合うアプリを開く")
            add("「$g」に必要な画面や項目を探す")
            add("必要な操作や入力をする")
            add("結果が画面に表示されたか確認する")
        }
    }

    // ---------------------------------------------------------------- run

    fun start(context: Context, goal: String, title: String?, plan: List<String>, scope: CoroutineScope, threadId: String = "") {
        // A stopped run may still be unwinding (native calls); a new run does not wait for it.
        if (job?.isActive == true && !stopRequested) return
        val previous = job
        val app = context.applicationContext as PixelOperatorApp
        verifyAvailable = true
        stopRequested = false
        job = scope.launch(Dispatchers.Default) {
            previous?.let { withTimeoutOrNull(3_000) { it.join() } }
            val settings = app.settings.current()
            returnToApp = settings.returnToApp
            fast = settings.speedMode
            fastExtras = true
            synchronized(injectedSkills) { injectedSkills.clear() }
            val initialTitle = title?.takeIf { it.isNotBlank() } ?: Humanizer.fallbackTitle(goal)
            val myId = UUID.randomUUID().toString()
            val thread = threadId.ifBlank { myId }
            threadContext = earlierInThread(app, thread)
            synchronized(this@AgentController) {
                record = RunRecord(
                    id = myId,
                    goal = goal,
                    startedAt = System.currentTimeMillis(),
                    model = settings.model.title,
                    title = initialTitle,
                    plan = plan,
                    threadId = thread,
                )
                currentRunId = myId
            }
            app.history.upsert(record)
            _state.value = AgentUiState(
                phase = AgentPhase.LOADING, goal = goal, title = initialTitle, maxSteps = settings.stepLimit,
                runId = myId, plan = plan, action = Humanizer.loading, threadId = thread,
            )
            if (settings.keepAwake) RunWakeLock.hold(app)
            try {
                val loaded = LlmRuntime.obtain(context, settings.model, settings.backend)
                record = record.copy(backend = loaded.backend)
                st { it.copy(backend = loaded.backend) }
                log(0, StepKind.INFO, "モデル準備完了", "${loaded.model.title} · ${loaded.backend}")
                loaded.gpuError?.let { notice(AgentError(ErrorKind.GPU_FALLBACK, Recovery.ALTERNATIVE, detail = ErrorClassifier.detailOf(it))) }
                if (plan.isNotEmpty()) log(0, StepKind.PLAN, "承諾したプランで実行", plan.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"))

                if (fast) log(0, StepKind.INFO, "高速化モードで実行", "スキル ${SkillPack.get(app).version} · 近道あり · 達成確認は各ステップの判断で行います")
                // 高速化モード skips the extra title call: the trimmed goal is the title.
                if (title.isNullOrBlank() && !fast) {
                    val named = try {
                        withTimeoutOrNull(12_000) { ask(loaded.engine, AgentTools.TITLE_PROMPT, goal, 0.2) }
                    } catch (e: CancellationException) {
                        if (stopRequested || !isActive) throw e
                        null
                    } catch (t: Throwable) {
                        if (t is OutOfMemoryError) throw t
                        null
                    }
                    val clean = named?.lines()?.firstOrNull { it.isNotBlank() }
                        ?.let { Humanizer.plain(it).trim('「', '」', '"', '*', ' ') }
                        ?.takeIf { it.isNotBlank() && it.length <= 30 }
                    if (clean != null) {
                        val t = Humanizer.ellipsize(clean, 20)
                        record = record.copy(title = t)
                        app.history.upsert(record)
                        st { it.copy(title = t) }
                    }
                }

                val executor = ToolExecutor(context, settings.confirmRisky, settings.showCursor, fast) { text -> askUser(text) }
                watchAccessibility {
                    runLoop(app, loaded.engine, executor, goal, settings.stepLimit, settings.verifyEachStep && !fast, settings.keepAwake)
                }
            } catch (e: CancellationException) {
                if (record.id == myId) end(app, RunStatus.STOPPED, "停止しました。", AgentPhase.STOPPED, runId = myId)
                throw e
            } catch (t: Throwable) {
                if (record.id == myId) {
                    if (stopRequested) end(app, RunStatus.STOPPED, "停止しました。", AgentPhase.STOPPED, runId = myId)
                    else fail(app, ErrorClassifier.classify(t), myId)
                }
            } finally {
                if (currentRunId == myId) {
                    runCatching { conversation?.close() }
                    conversation = null
                    RunWakeLock.release()
                    removeCursor()
                }
            }
        }
    }

    /**
     * Runs [block] and ends the run at once if the accessibility service disconnects meanwhile.
     */
    private suspend fun watchAccessibility(block: suspend () -> Unit) = coroutineScope {
        val watcher = if (OperatorAccessibilityService.connected.value) launch {
            OperatorAccessibilityService.connected.first { !it }
            throw AgentException(ErrorKind.A11Y_DISCONNECTED)
        } else null
        try { block() } finally { watcher?.cancel() }
    }

    /**
     * Kill switch, used by the notification 停止 button, the in-app button and before 再試行.
     * Interrupts model generation (main and throwaway conversations), cancels the run coroutine,
     * releases the wake lock and ends the run as 停止しました right away, without waiting for
     * native calls to return.
     */
    fun stop() {
        stopRequested = true
        pendingConfirm?.complete(false)
        runCatching { conversation?.cancelProcess() }
        runCatching { askConversation?.cancelProcess() }
        job?.cancel()
        RunWakeLock.release()
        removeCursor()
        if (_state.value.active) {
            log(_state.value.step, StepKind.INFO, "停止しました", "停止ボタンで中断しました")
            end(PixelOperatorApp.instance, RunStatus.STOPPED, "停止しました。", AgentPhase.STOPPED)
        }
    }

    fun answerConfirm(approved: Boolean) {
        pendingConfirm?.complete(approved)
    }

    fun reset() {
        if (!_state.value.active) _state.value = AgentUiState()
    }

    private suspend fun askUser(text: String): Boolean {
        val d = CompletableDeferred<Boolean>()
        pendingConfirm = d
        val prev = _state.value.phase
        st { it.copy(phase = AgentPhase.CONFIRM, confirmText = text) }
        log(_state.value.step, StepKind.CONFIRM, "確認をお願いしました", text)
        val ok = try { d.await() } finally { pendingConfirm = null }
        st { it.copy(phase = prev, confirmText = null) }
        log(_state.value.step, StepKind.CONFIRM, if (ok) "許可されました" else "拒否されました", text)
        return ok
    }

    private fun newConversation(engine: Engine): Conversation {
        runCatching { conversation?.close() }
        val c = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(AgentTools.systemPrompt(_state.value.plan, fast)),
                tools = AgentTools.tools(fast).map { tool(it) },
                samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.2),
                automaticToolCalling = false,
            )
        )
        conversation = c
        return c
    }

    private suspend fun runLoop(
        app: PixelOperatorApp,
        engine: Engine,
        executor: ToolExecutor,
        goal: String,
        maxSteps: Int,
        verifyEachStep: Boolean,
        keepAwake: Boolean,
    ) {
        // Leave this app so the agent starts from the home screen.
        val svc = OperatorAccessibilityService.instance
        svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        if (fast && svc != null) svc.awaitIdle(300, 900) else delay(900)

        st { it.copy(phase = AgentPhase.READING, action = Humanizer.reading) }
        val first = withContext(Dispatchers.Main) { executor.refresh() }
        var conv = newConversation(engine)
        var outgoing: Message = Message.user(firstPrompt(goal, first.text, skillBlock(app, goal, first.packageName)))
        var lastPkg = first.packageName
        val runStart = System.currentTimeMillis()
        val modelLog = mutableListOf<String>()
        val friendlyLog = mutableListOf<String>()
        var noToolStreak = 0
        var inferenceFailures = 0

        for (step in 1..maxSteps) {
            if (OperatorAccessibilityService.instance == null) throw AgentException(ErrorKind.A11Y_DISCONNECTED)
            if (keepAwake) RunWakeLock.hold(app)
            st { it.copy(step = step, phase = AgentPhase.THINKING, reasoning = "", action = Humanizer.thinking) }
            val tStep = System.currentTimeMillis()

            val reply = try {
                generateGuarded(conv, outgoing)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (t is OutOfMemoryError) throw AgentException(ErrorKind.OUT_OF_MEMORY, ErrorClassifier.detailOf(t), t)
                if (stopRequested) throw CancellationException("stopped")
                inferenceFailures++
                if (fast && fastExtras && t !is InferenceTimeout) {
                    // The runtime may reject the per-message limits; continue without them.
                    fastExtras = false
                    Log.w(TAG, "fast generation options dropped: ${t.javaClass.simpleName}")
                }
                val kind = if (t is InferenceTimeout) ErrorKind.TIMEOUT else ErrorKind.INFERENCE
                if (inferenceFailures >= 2) throw AgentException(kind, ErrorClassifier.detailOf(t), t)
                notice(AgentError(kind, Recovery.RETRYING, detail = if (t is InferenceTimeout) "" else ErrorClassifier.detailOf(t)))
                conv = newConversation(engine)
                outgoing = Message.user(recapPrompt(goal, modelLog, executor.snapshot.text))
                continue
            }
            inferenceFailures = 0
            val tInfer = System.currentTimeMillis() - tStep
            val thought = Humanizer.reasoning(reply.text, 300)
            if (thought.isNotBlank()) log(step, StepKind.MODEL, "考え", thought)
            val plan = _state.value.plan
            var reportedStep = false
            if (plan.isNotEmpty()) {
                Humanizer.stepNumber(reply.text)?.let { n ->
                    reportedStep = true
                    st { it.copy(planIndex = (n - 1).coerceIn(0, plan.lastIndex)) }
                }
            }

            // Native tool calls get a native tool response. A call recovered from plain text gets its
            // result as a user message instead: a tool response without a matching tool call breaks
            // Gemma's chat template, after which later calls (typically type_text with free text) stop parsing.
            val nativeCalls = reply.toolCalls.isNotEmpty()
            val calls = reply.toolCalls.ifEmpty { FallbackParser.parse(reply.text) }
            Log.d(TAG, "step $step native=$nativeCalls calls=${calls.joinToString { c -> c.name + c.arguments.keys }} textLen=${reply.text.length}")
            if (calls.isEmpty()) {
                noToolStreak++
                if (noToolStreak >= 2 && verifyAvailable) {
                    // The model may consider the task done without saying so. Ask directly.
                    checkGoal(engine, goal, friendlyLog, executor.snapshot.text)?.let { summary ->
                        log(step, StepKind.CHECK, "目標の達成を確認しました", "")
                        succeed(app, engine, executor, goal, friendlyLog, summary, null)
                        return
                    }
                }
                if (noToolStreak >= 3) {
                    throw AgentException(
                        ErrorKind.UNREADABLE,
                        customMessage = "次の操作を決められませんでした。指示を具体的にしてお試しください",
                    )
                }
                notice(AgentError(ErrorKind.UNREADABLE, Recovery.RETRYING))
                Log.w(TAG, "no tool call parsed from reply: ${reply.text.take(200)}")
                val screen = withContext(Dispatchers.Main) { executor.refresh() }
                outgoing = Message.user(
                    "Your last reply had no tool call I could read. Write \"考え: ...\" and call exactly one tool now " +
                        "(to enter text: type_text with the field number and the text). If the goal is complete, call finish(summary).\n\nCurrent screen:\n${screen.text}"
                )
                continue
            }
            noToolStreak = 0

            val responses = mutableListOf<Content.ToolResponse>()
            val textReplies = StringBuilder()
            fun respond(name: String, payload: Map<String, Any>) {
                responses.add(Content.ToolResponse(name, payload))
                textReplies.append("Result of ").append(name).append(": ").append(payload["result"]).append('\n')
                payload["screen"]?.let { textReplies.append("\nCurrent screen:\n").append(it).append('\n') }
                payload["next"]?.let { textReplies.append('\n').append(it).append('\n') }
            }
            var finishedSummary: String? = null
            var finishedAnswer: String? = null
            var acted = false
            var checkAfter = false
            var prevOk = false
            var tAct = 0L
            var tRead = 0L
            calls.forEachIndexed { index, call ->
                // 高速化モード: an obvious follow-up (press_enter right after type_text) runs in the same turn.
                val batched = fast && index in 1..2 && prevOk && call.name == "press_enter" && calls[index - 1].name == "type_text"
                if ((index > 0 && !batched) || finishedSummary != null) {
                    respond(call.name, mapOf("result" to "skipped: only one action per turn"))
                    return@forEachIndexed
                }
                val display = Humanizer.describe(call.name, call.arguments, executor.snapshot)

                if (call.name == "revise_plan") {
                    val result = revisePlan(step, call)
                    st { it.copy(phase = AgentPhase.READING, action = Humanizer.reading) }
                    val screen = withContext(Dispatchers.Main) { executor.refresh() }
                    respond(call.name, mapOf("result" to result, "screen" to screen.text))
                    return@forEachIndexed
                }

                st { it.copy(phase = AgentPhase.ACTING, action = display) }
                if (call.name != "finish") log(step, StepKind.TOOL, display.text, "", display.kind.name)

                val tA = System.currentTimeMillis()
                val outcome = try {
                    // A batched press_enter targets the field that was just typed into (numbers changed meanwhile).
                    val args: Map<String, Any?> = if (batched) emptyMap() else call.arguments
                    withContext(Dispatchers.Main) { executor.execute(call.name, args) }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    if (OperatorAccessibilityService.instance == null) throw AgentException(ErrorKind.A11Y_DISCONNECTED, ErrorClassifier.detailOf(t), t)
                    if (t is OutOfMemoryError) throw AgentException(ErrorKind.OUT_OF_MEMORY, ErrorClassifier.detailOf(t), t)
                    ToolOutcome("error: action failed (${t.javaClass.simpleName})")
                }
                if (outcome.finished) {
                    finishedSummary = Humanizer.plain(outcome.summary.orEmpty(), 400).ifBlank { "完了しました。" }
                    finishedAnswer = outcome.answer
                    respond(call.name, mapOf("result" to "finished"))
                    return@forEachIndexed
                }
                tAct += System.currentTimeMillis() - tA
                val toolError = ErrorClassifier.fromToolResult(outcome.result)
                toolError?.let { notice(it) }
                prevOk = toolError == null
                if (!reportedStep) trackPlan(display, toolError == null)
                if (call.name == "type_text" || call.name == "press_enter") Log.d(TAG, "${call.name} -> ${outcome.result.take(120)}")
                acted = call.name in STATE_CHANGING && toolError == null
                // Typing never completes a task by itself (it does not submit), so skip the goal check after it.
                checkAfter = acted && call.name != "type_text"

                st { it.copy(phase = AgentPhase.READING, action = Humanizer.reading) }
                val tR = System.currentTimeMillis()
                val screen = withContext(Dispatchers.Main) { executor.refresh() }
                tRead += System.currentTimeMillis() - tR
                val argText = call.arguments.entries.joinToString(", ") { "${it.key}=${it.value}" }
                modelLog.add("${call.name}($argText) -> ${outcome.result.take(80)}")
                friendlyLog.add(display.text + (Humanizer.failure(outcome.result)?.let { "（$it）" } ?: ""))
                val payload = mutableMapOf<String, Any>("result" to outcome.result)
                if (outcome.attachScreen || call.name == "read_screen") payload["screen"] = screen.text
                payload["next"] = buildString {
                    // A new app on screen: give its skill once (高速化モード).
                    if (fast && screen.packageName != lastPkg) {
                        lastPkg = screen.packageName
                        val more = skillBlock(app, goal, screen.packageName)
                        if (more.isNotBlank()) append(more).append("\n\n")
                    }
                    planLine()?.let { append(it).append('\n') }
                    append(
                        if (fast) "If the goal is done, call finish now. Else \"考え: ...\" and one tool."
                        else "Compare this screen with the goal. If the goal is achieved, call finish(summary) now. Otherwise write \"考え: ...\" and call the next tool."
                    )
                }
                respond(call.name, payload)
            }

            Log.i(
                TIMING,
                "step=$step mode=${if (fast) "fast" else "normal"} infer=${tInfer}ms act=${tAct}ms read=${tRead}ms " +
                    "total=${System.currentTimeMillis() - tStep}ms run=${System.currentTimeMillis() - runStart}ms " +
                    "calls=${calls.size} reply=${reply.text.length}ch native=$nativeCalls",
            )
            finishedSummary?.let {
                log(step, StepKind.CHECK, "目標を達成しました", "")
                succeed(app, engine, executor, goal, friendlyLog, it, finishedAnswer)
                return
            }

            // Check step: after a successful action, ask briefly whether the goal is already met.
            if (acted && checkAfter && verifyEachStep && verifyAvailable) {
                st { it.copy(phase = AgentPhase.CHECKING, action = Humanizer.checking) }
                val tC = System.currentTimeMillis()
                val summary = checkGoal(engine, goal, friendlyLog, executor.snapshot.text)
                Log.i(TIMING, "step=$step check=${System.currentTimeMillis() - tC}ms")
                if (summary != null) {
                    log(step, StepKind.CHECK, "目標の達成を確認しました", "")
                    succeed(app, engine, executor, goal, friendlyLog, summary, null)
                    return
                }
            }

            outgoing = if (nativeCalls) Message.tool(Contents.of(responses)) else Message.user(textReplies.toString().trim())

            // Keep the context window bounded: start a fresh conversation with a recap when it grows.
            val tokens = runCatching { conv.getTokenCount() }.getOrDefault(0)
            if (tokens > LlmRuntime.MAX_TOKENS * 6 / 10) {
                conv = newConversation(engine)
                outgoing = Message.user(recapPrompt(goal, modelLog, executor.snapshot.text))
                log(step, StepKind.INFO, "これまでの流れを要約しました", "長くなったため会話を整理して続けます")
            }
        }
        fail(app, AgentError(ErrorKind.STEP_LIMIT, Recovery.STOPPED, "ステップ上限（$maxSteps）に達しました"), record.id)
    }

    /** Earlier finished requests in the same chat (newest two), so follow-ups like 「もう一度」 make sense. */
    private fun earlierInThread(app: PixelOperatorApp, thread: String): String {
        val earlier = app.history.runs.value
            .filter { it.thread == thread && it.status != RunStatus.RUNNING }
            .sortedBy { it.startedAt }
            .takeLast(2)
        if (earlier.isEmpty()) return ""
        return buildString {
            append("Earlier in this chat (context only, the screen may have changed):\n")
            earlier.forEach { r ->
                append("- Request: ").append(Humanizer.ellipsize(r.goal, 120))
                val result = r.answer.ifBlank { r.summary }
                if (result.isNotBlank()) append(" -> Result: ").append(Humanizer.ellipsize(result.replace('\n', ' '), 160))
                append('\n')
            }
            append('\n')
        }
    }

    private val INFO_WORDS = Regex(
        "[?？]|教えて|調べ|確認|検索|探して|何|なに|いつ|どこ|だれ|誰|いくら|どれ|どんな|どう|天気|予報|予定|読んで|読み上げ|見て|知りたい|ニュース|時間|時刻|残量|一覧|件数|値段|価格|結果",
    )

    /** Whether the request asks for information, so the final reply should carry an answer. */
    fun wantsInfo(goal: String): Boolean = INFO_WORDS.containsMatchIn(goal)

    /**
     * Ends a successful run with a user-facing reply: what was done ([summary]) plus the answer the
     * user asked for. When finish gave no answer and the request asks for information, Gemma reads the
     * final screen once more and writes まとめ / 回答.
     */
    private suspend fun succeed(
        app: PixelOperatorApp,
        engine: Engine,
        executor: ToolExecutor,
        goal: String,
        actions: List<String>,
        summary: String,
        answer: String?,
    ) {
        val given = cleanAnswer(answer.orEmpty())
        if (given.isNotBlank() || !wantsInfo(goal)) {
            end(app, RunStatus.SUCCESS, summary, AgentPhase.FINISHED, answer = given)
            return
        }
        st { it.copy(phase = AgentPhase.ANSWERING, action = Humanizer.answering, reasoning = "") }
        val composed = try {
            val screen = withContext(Dispatchers.Main) { executor.refresh(full = true) }
            val prompt = buildString {
                append("User's request: ").append(goal).append("\n\nActions taken:\n")
                actions.takeLast(10).forEachIndexed { i, a -> append(i + 1).append(". ").append(a).append('\n') }
                append("\nAgent's own summary: ").append(summary)
                append("\n\nCurrent screen:\n").append(screen.text)
            }
            withTimeoutOrNull(ANSWER_TIMEOUT_MS) { ask(engine, AgentTools.ANSWER_PROMPT, prompt, 0.2) }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (stopRequested) throw CancellationException("stopped")
            if (t is OutOfMemoryError) throw AgentException(ErrorKind.OUT_OF_MEMORY, ErrorClassifier.detailOf(t), t)
            Log.w(TAG, "answer generation failed: ${t.javaClass.simpleName}")
            null
        }
        val (s2, a2) = parseAnswer(composed.orEmpty())
        end(app, RunStatus.SUCCESS, s2.ifBlank { summary }, AgentPhase.FINISHED, answer = a2)
    }

    /** Lenient parse of まとめ / 回答; text without the labels counts as the answer. */
    fun parseAnswer(text: String): Pair<String, String> {
        if (text.isBlank()) return "" to ""
        val summary = StringBuilder()
        val answer = StringBuilder()
        var target: StringBuilder? = null
        val label = Regex("^[*#\\s]*(まとめ|要約|summary|回答|答え|answer)[*\\s]*[:：]\\s*(.*)$", RegexOption.IGNORE_CASE)
        for (line in text.lines()) {
            val m = label.find(line.trim())
            if (m != null) {
                val key = m.groupValues[1].lowercase()
                target = if (key == "まとめ" || key == "要約" || key == "summary") summary else answer
                if (target.isNotEmpty()) target.append('\n')
                target.append(m.groupValues[2])
            } else if (line.isNotBlank()) {
                val t = target ?: answer
                if (t.isNotEmpty()) t.append('\n')
                t.append(line.trim())
            }
        }
        return Humanizer.plain(summary.toString(), 400) to cleanAnswer(answer.toString())
    }

    private fun cleanAnswer(raw: String): String {
        val a = Humanizer.plain(raw, 1500).trim().trim('「', '」', '"')
        return if (a.isBlank() || a == "なし" || a == "なし。" || a.equals("none", true) || a.equals("n/a", true)) "" else a
    }

    private fun revisePlan(step: Int, call: ToolCall): String {
        val steps = parseSteps(ToolExecutor.strArg(call.arguments, "steps"))
        val reason = Humanizer.plain(ToolExecutor.strArg(call.arguments, "reason"), 120)
        if (steps.isEmpty()) {
            notice(AgentError(ErrorKind.PLAN_PARSE, Recovery.ALTERNATIVE))
            return "error: steps is empty. Give one step per line."
        }
        val note = reason.ifBlank { "画面に合わせて手順を調整" }
        st { it.copy(plan = steps, planIndex = it.planIndex.coerceIn(0, steps.lastIndex), planNote = note) }
        record = record.copy(plan = steps)
        log(step, StepKind.PLAN, "プランを変更: $note", steps.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"), ActionKind.PLAN.name)
        return "ok: plan updated. Continue from the step that matches the screen."
    }

    /** Separate short check: returns a summary when the model judges the goal achieved, else null. */
    private suspend fun checkGoal(engine: Engine, goal: String, actions: List<String>, screen: String): String? {
        val prompt = buildString {
            append("Goal: ").append(goal).append("\n\nActions so far:\n")
            actions.takeLast(8).forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
            append("\nCurrent screen:\n").append(screen).append("\n\nIs the goal fully achieved and visible on this screen now?")
        }
        val text = try {
            ask(engine, AgentTools.CHECK_PROMPT, prompt, 0.1)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (stopRequested) throw CancellationException("stopped")
            if (t is OutOfMemoryError) throw AgentException(ErrorKind.OUT_OF_MEMORY, ErrorClassifier.detailOf(t), t)
            // This runtime may not allow a second conversation; fall back to in-turn checking only.
            verifyAvailable = false
            log(_state.value.step, StepKind.INFO, "達成チェックは各ステップの判断で行います", "")
            return null
        }
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val first = lines.firstOrNull()?.uppercase()?.removePrefix("LINE 1:")?.trim() ?: return null
        if (!(first.startsWith("YES") || first.startsWith("はい"))) return null
        val summary = Humanizer.plain(
            lines.drop(1).joinToString(" ").replace(Regex("^(Line 2|LINE 2)\\s*[:：]\\s*"), ""), 400,
        )
        return summary.ifBlank { "目標を達成しました。" }
    }

    /** One-shot generation in a throwaway conversation (no tools). */
    private suspend fun ask(
        engine: Engine,
        system: String,
        prompt: String,
        temperature: Double,
        onPartial: ((String) -> Unit)? = null,
    ): String {
        val sb = StringBuilder()
        engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(system.trim()),
                samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperature),
            )
        ).use { conv ->
            askConversation = conv
            try {
                conv.sendMessageAsync(Message.user(prompt)).collect { m ->
                    val t = m.toString()
                    if (t.isNotEmpty()) {
                        sb.append(t)
                        onPartial?.invoke(sb.toString())
                    }
                }
            } finally {
                if (askConversation === conv) askConversation = null
            }
        }
        return sb.toString()
    }

    /**
     * One-shot generation for planning in a fresh conversation without tools, with a short output
     * limit, thinking off and a watchdog: past [timeoutMs] generation is cancelled and the text so
     * far is returned. If the runtime rejects the per-message options, it retries once without them.
     * Returns null when nothing usable came back.
     */
    private suspend fun askGuarded(
        engine: Engine,
        system: String,
        prompt: String,
        temperature: Double,
        timeoutMs: Long,
        maxTokens: Int,
        onPartial: ((String) -> Unit)? = null,
    ): String? = coroutineScope {
        val sb = StringBuilder()
        val timedOut = AtomicBoolean(false)
        var live: Conversation? = null
        val dog = launch {
            delay(timeoutMs)
            timedOut.set(true)
            runCatching { live?.cancelProcess() }
        }
        try {
            engine.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(system.trim()),
                    samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperature),
                )
            ).use { conv ->
                live = conv
                askConversation = conv
                suspend fun once(withOptions: Boolean) {
                    val flow = if (withOptions) {
                        conv.sendMessageAsync(Message.user(prompt), maxOutputToken = maxTokens, thinkingConfig = ThinkingConfig(enableThinking = false))
                    } else {
                        conv.sendMessageAsync(Message.user(prompt))
                    }
                    flow.collect { m ->
                        val t = m.toString()
                        if (t.isNotEmpty()) {
                            sb.append(t)
                            onPartial?.invoke(sb.toString())
                        }
                    }
                }
                try {
                    once(true)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    if (t is OutOfMemoryError) throw t
                    if (!timedOut.get() && sb.isEmpty()) {
                        Log.w(TAG, "ask with options failed (${t.javaClass.simpleName}); retrying without")
                        try { once(false) } catch (e: CancellationException) { throw e } catch (t2: Throwable) {
                            if (t2 is OutOfMemoryError) throw t2
                            Log.w(TAG, "ask failed: ${t2.javaClass.simpleName} ${t2.message}")
                        }
                    }
                } finally {
                    if (askConversation === conv) askConversation = null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (t is OutOfMemoryError) throw t
            Log.w(TAG, "ask conversation failed: ${t.javaClass.simpleName} ${t.message}")
        } finally {
            dog.cancel()
        }
        if (timedOut.get()) Log.w(TAG, "ask timed out after $timeoutMs ms with ${sb.length} chars")
        sb.toString().takeIf { it.isNotBlank() }
    }

    private data class Reply(val text: String, val toolCalls: List<ToolCall>)

    private suspend fun generate(conv: Conversation, message: Message): Reply {
        val sb = StringBuilder()
        val calls = mutableListOf<ToolCall>()
        var lastEmit = 0L
        val flow = if (fast && fastExtras) {
            conv.sendMessageAsync(message, maxOutputToken = FAST_MAX_TOKENS, thinkingConfig = ThinkingConfig(enableThinking = false))
        } else {
            conv.sendMessageAsync(message)
        }
        flow.collect { chunk ->
            val t = chunk.toString()
            if (t.isNotEmpty()) sb.append(t)
            if (chunk.toolCalls.isNotEmpty()) calls.addAll(chunk.toolCalls)
            val now = System.currentTimeMillis()
            if (now - lastEmit > 150) {
                lastEmit = now
                val shown = Humanizer.reasoning(sb.toString())
                if (shown.isNotBlank()) st { it.copy(reasoning = shown) }
            }
        }
        val shown = Humanizer.reasoning(sb.toString())
        st { it.copy(reasoning = shown) }
        return Reply(sb.toString(), calls)
    }

    /** [generate] with a timeout: past [GEN_TIMEOUT_MS] the generation is cancelled and [InferenceTimeout] thrown. */
    private suspend fun generateGuarded(conv: Conversation, message: Message): Reply = coroutineScope {
        val timedOut = AtomicBoolean(false)
        val dog = launch {
            delay(GEN_TIMEOUT_MS)
            timedOut.set(true)
            runCatching { conv.cancelProcess() }
        }
        try {
            val r = generate(conv, message)
            if (timedOut.get()) throw InferenceTimeout()
            r
        } catch (e: CancellationException) {
            if (timedOut.get() && isActive && !stopRequested) throw InferenceTimeout()
            throw e
        } catch (t: Throwable) {
            if (timedOut.get() && !stopRequested) throw InferenceTimeout()
            throw t
        } finally {
            dog.cancel()
        }
    }

    private fun firstPrompt(goal: String, screen: String, skills: String = "") = buildString {
        append(threadContext).append("Goal: ").append(goal).append("\n\n")
        if (skills.isNotBlank()) append(skills).append("\n\n")
        append("Current screen:\n").append(screen).append("\n\nWrite \"考え: ...\" and call one tool to make progress.")
    }

    /**
     * 高速化モード: the skill snippets that match the goal and the app on screen, each skill once per
     * run (keyword match, so only a few hundred characters reach the prompt). Empty in normal mode.
     */
    private fun skillBlock(app: PixelOperatorApp, goal: String, pkg: String?): String {
        if (!fast) return ""
        val done = synchronized(injectedSkills) { injectedSkills.toSet() }
        val (text, ids) = SkillPack.snippet(app, goal, pkg, exclude = done)
        if (ids.isEmpty() && done.isNotEmpty()) return ""
        synchronized(injectedSkills) { injectedSkills.addAll(ids) }
        if (text.isNotBlank()) Log.d(TAG, "skills injected: ${ids.joinToString()} (${text.length} ch)")
        return text
    }

    /** Current plan step for the tool response, so the model keeps following the approved plan. */
    private fun planLine(): String? {
        val s = _state.value
        if (s.plan.isEmpty()) return null
        val i = s.planIndex.coerceIn(0, s.plan.lastIndex)
        return "Plan step ${i + 1}/${s.plan.size} now: ${s.plan[i]}"
    }

    /**
     * Moves the plan progress when the model did not say "ステップN": an action on an element named
     * in a later step jumps there; an action on the current step's element, or opening the app the
     * current step opens, moves to the next step.
     */
    private fun trackPlan(display: ActionDisplay, ok: Boolean) {
        if (!ok) return
        val s = _state.value
        val plan = s.plan
        if (plan.size < 2) return
        val cur = s.planIndex.coerceIn(0, plan.lastIndex)
        val label = Regex("「([^」]{2,})」").find(display.text)?.groupValues?.get(1)?.trimEnd('…')
        val ahead = (cur + 1..minOf(cur + 2, plan.lastIndex)).firstOrNull { j -> label != null && plan[j].contains(label) }
        val next = when {
            ahead != null -> ahead
            label != null && plan[cur].contains(label) -> cur + 1
            display.kind == ActionKind.OPEN_APP && Regex("開く|起動").containsMatchIn(plan[cur]) -> cur + 1
            else -> return
        }.coerceAtMost(plan.lastIndex)
        if (next != cur) st { it.copy(planIndex = next) }
    }

    private fun recapPrompt(goal: String, log: List<String>, screen: String) = buildString {
        append(threadContext)
        append("Goal: ").append(goal).append("\n\nActions so far:\n")
        log.takeLast(12).forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
        append("\nCurrent screen:\n").append(screen)
        append("\n\nIf the goal is already achieved, call finish(summary). Otherwise write \"考え: ...\" and call one tool.")
    }

    /** State update for the running run; ignored once the run has ended (e.g. after 停止). */
    private fun st(f: (AgentUiState) -> AgentUiState) {
        if (::record.isInitialized && endedRunId == record.id) return
        _state.update { f(it) }
    }

    @Synchronized
    private fun log(step: Int, kind: StepKind, title: String, detail: String, action: String = "") {
        if (!::record.isInitialized || endedRunId == record.id) return
        record = record.copy(steps = record.steps + StepRecord(step, kind, title, detail, action = action))
        PixelOperatorApp.instance.history.upsert(record)
    }

    /** Recoverable error: logged, shown in the Live Update and run card for a few seconds, then the run continues. */
    private fun notice(err: AgentError) {
        if (!::record.isInitialized || endedRunId == record.id) return
        log(_state.value.step, StepKind.ERROR, err.line, err.detail, ActionKind.ERROR.name)
        st { it.copy(error = err) }
        noticeJob?.cancel()
        noticeJob = planScope.launch {
            delay(NOTICE_MS)
            _state.update { if (it.error?.at == err.at && it.active) it.copy(error = null) else it }
        }
    }

    private fun removeCursor() {
        runCatching { OperatorAccessibilityService.instance?.cursor?.remove() }
    }

    /** Fatal error: ends the run as エラー with the reason. */
    private fun fail(app: PixelOperatorApp, err: AgentError, runId: String) {
        val e = err.copy(recovery = Recovery.STOPPED)
        if (::record.isInitialized && record.id == runId) log(_state.value.step, StepKind.ERROR, e.line, e.detail, ActionKind.ERROR.name)
        val status = if (e.kind == ErrorKind.STEP_LIMIT) RunStatus.LIMIT else RunStatus.FAILED
        end(app, status, e.message + "。", AgentPhase.FAILED, e, runId)
    }

    @Synchronized
    private fun end(
        app: PixelOperatorApp,
        status: RunStatus,
        message: String,
        phase: AgentPhase,
        error: AgentError? = null,
        runId: String? = null,
        answer: String = "",
    ) {
        if (!::record.isInitialized) return
        val id = runId ?: record.id
        if (record.id != id || endedRunId == id) return
        endedRunId = id
        Log.i(TIMING, "run end status=$status steps=${_state.value.step} mode=${if (fast) "fast" else "normal"} duration=${System.currentTimeMillis() - record.startedAt}ms")
        RunWakeLock.release()
        removeCursor()
        noticeJob?.cancel()
        record = record.copy(endedAt = System.currentTimeMillis(), status = status, summary = message, answer = answer)
        app.history.upsert(record)
        _state.update {
            it.copy(
                phase = phase, message = message, confirmText = null, error = error, answer = answer,
                action = if (phase == AgentPhase.FINISHED) ActionDisplay(ActionKind.FINISH, "完了しました") else null,
                planIndex = if (phase == AgentPhase.FINISHED) it.plan.size else it.planIndex,
            )
        }
        if (returnToApp) {
            val headline = when (phase) {
                AgentPhase.FINISHED -> "完了"
                AgentPhase.FAILED -> "エラー"
                else -> "停止しました"
            }
            ReturnToApp.bring(app, id, record.thread, record.title, headline, answer.ifBlank { message })
        }
    }
}

/**
 * Recovers a tool call when the model writes it as text (e.g. `tap(12)` or JSON) instead of using
 * the native tool-call format.
 */
object FallbackParser {
    private val callRegex = Regex("\\b([a-z_]+)\\s*\\(([^()]*)\\)")
    private val jsonName = Regex("\"name\"\\s*:\\s*\"([a-z_]+)\"")

    private val gemmaCall = Regex("call\\s*:\\s*([a-z_]+)\\s*\\{")
    private const val Q = '\u0001'

    fun parse(text: String): List<ToolCall> {
        if (text.isBlank()) return emptyList()
        parseGemma(text)?.let { return listOf(it) }
        jsonName.find(text)?.let { m ->
            val name = m.groupValues[1]
            if (name in AgentTools.names) {
                val args = runCatching {
                    val start = text.indexOf('{', text.indexOf("\"arguments\"").coerceAtLeast(0))
                    val obj = org.json.JSONObject(text.substring(start, matchingBrace(text, start) + 1))
                    obj.keys().asSequence().associateWith { k -> obj.get(k) as Any? }
                }.getOrDefault(emptyMap())
                return listOf(ToolCall(name, args))
            }
        }
        for (m in callRegex.findAll(text)) {
            val name = m.groupValues[1]
            if (name !in AgentTools.names) continue
            val params = AgentTools.paramNames(name)
            val raw = m.groupValues[2].trim()
            val args = mutableMapOf<String, Any?>()
            if (raw.isNotEmpty()) {
                val parts = splitArgs(raw)
                parts.forEachIndexed { i, p ->
                    val kv = p.split('=', ':', limit = 2)
                    if (kv.size == 2 && kv[0].trim().trim('"') in params) {
                        args[kv[0].trim().trim('"')] = clean(kv[1])
                    } else if (i < params.size) {
                        args[params[i]] = clean(p)
                    }
                }
            }
            return listOf(ToolCall(name, args))
        }
        return emptyList()
    }

    /**
     * Gemma 4's own call syntax when it ends up in the text instead of being parsed by the runtime:
     * `<|tool_call>call:type_text{id:5,text:<|"|>東京 天気<|"|>}<tool_call|>`.
     */
    private fun parseGemma(raw: String): ToolCall? {
        val text = raw.replace("<|\"|>", Q.toString())
        val m = gemmaCall.findAll(text).firstOrNull { it.groupValues[1] in AgentTools.names } ?: return null
        val name = m.groupValues[1]
        val open = m.range.last
        // Find the closing brace, ignoring braces inside delimited strings.
        var depth = 0
        var inStr = false
        var close = text.length
        for (i in open until text.length) {
            val c = text[i]
            if (c == Q) inStr = !inStr
            if (inStr) continue
            if (c == '{') depth++
            if (c == '}') { depth--; if (depth == 0) { close = i; break } }
        }
        val body = text.substring(open + 1, close.coerceAtMost(text.length))
        val params = AgentTools.paramNames(name)
        val args = mutableMapOf<String, Any?>()
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        inStr = false
        for (c in body) {
            if (c == Q) { inStr = !inStr; continue }
            if (c == ',' && !inStr) { parts.add(cur.toString()); cur.clear() } else cur.append(c)
        }
        if (cur.isNotBlank()) parts.add(cur.toString())
        parts.forEachIndexed { i, p ->
            val kv = p.split(':', limit = 2)
            if (kv.size == 2 && Regex("^\\s*\"?[A-Za-z_]+\"?\\s*$").matches(kv[0])) args[kv[0].trim().trim('"')] = clean(kv[1])
            else if (i < params.size) args[params[i]] = clean(p)
        }
        return ToolCall(name, args)
    }

    private fun clean(s: String): String = s.replace(Q.toString(), "").trim().trim('"', '\'', '「', '」')

    private fun splitArgs(raw: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        for (c in raw) {
            when {
                quote != null -> { cur.append(c); if (c == quote) quote = null }
                c == '"' || c == '\'' -> { quote = c; cur.append(c) }
                c == ',' -> { out.add(cur.toString()); cur.clear() }
                else -> cur.append(c)
            }
        }
        if (cur.isNotBlank()) out.add(cur.toString())
        return out
    }

    private fun matchingBrace(s: String, start: Int): Int {
        var depth = 0
        for (i in start until s.length) {
            when (s[i]) {
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return i }
            }
        }
        return s.length - 1
    }
}
