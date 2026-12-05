package com.orokichi.pixeloperator.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

enum class AgentPhase(val label: String) {
    IDLE("待機中"),
    LOADING("準備中"),
    READING("画面を認識中"),
    THINKING("考え中"),
    ACTING("操作中"),
    CHECKING("達成を確認中"),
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
) {
    val active: Boolean
        get() = phase == AgentPhase.LOADING || phase == AgentPhase.READING || phase == AgentPhase.THINKING ||
            phase == AgentPhase.ACTING || phase == AgentPhase.CHECKING || phase == AgentPhase.CONFIRM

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

    private lateinit var record: RunRecord

    private val STATE_CHANGING = setOf(
        "tap", "long_press", "type_text", "press_enter", "scroll", "back", "home", "recents", "open_notifications", "open_app",
    )

    // ---------------------------------------------------------------- plan mode

    @Suppress("UNUSED_PARAMETER")
    fun proposePlan(context: Context, goal: String, feedback: String?, scope: CoroutineScope) {
        planJob?.cancel()
        val previous = _plan.value.takeIf { it.phase == PlanPhase.READY && it.goal == goal }
        _plan.value = PlanUiState(PlanPhase.GENERATING, goal, previous?.title.orEmpty(), emptyList())
        val app = context.applicationContext as PixelOperatorApp
        planJob = planScope.launch {
            try {
                val settings = app.settings.current()
                val loaded = LlmRuntime.obtain(context, settings.model, settings.backend)
                val prompt = buildString {
                    append("Goal: ").append(goal).append('\n')
                    if (previous != null && !feedback.isNullOrBlank()) {
                        append("\nCurrent plan:\n")
                        previous.steps.forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
                        append("\nThe user wants this change: ").append(feedback).append("\nWrite the revised plan.\n")
                    }
                }
                val text = ask(loaded.engine, AgentTools.PLAN_PROMPT, prompt, 0.3) { partial ->
                    _plan.update { it.copy(stream = Humanizer.plain(partial, 800)) }
                }
                val (title, steps) = parsePlan(text, goal)
                if (steps.isEmpty()) error("プランを作成できませんでした。もう一度お試しください。")
                _plan.value = PlanUiState(PlanPhase.READY, goal, title, steps)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _plan.update { it.copy(phase = PlanPhase.ERROR, error = t.message ?: "プランを作成できませんでした。") }
            }
        }
    }

    fun cancelPlan() {
        planJob?.cancel()
        planJob = null
        _plan.value = PlanUiState()
    }

    /** Clears the sheet after the plan is approved; returns what was approved. */
    fun takePlan(): PlanUiState {
        val p = _plan.value
        _plan.value = PlanUiState()
        return p
    }

    fun parsePlan(text: String, goal: String): Pair<String, List<String>> {
        var title = ""
        val rest = StringBuilder()
        for (line in text.lines()) {
            val t = line.trim().trim('*', '#', ' ')
            val m = Regex("^(タイトル|title|タスク名)\\s*[:：]\\s*(.+)$", RegexOption.IGNORE_CASE).find(t)
            if (m != null) title = m.groupValues[2] else rest.append(line).append('\n')
        }
        title = Humanizer.ellipsize(Humanizer.plain(title).trim('「', '」', '"', ' '), 20).ifBlank { Humanizer.fallbackTitle(goal) }
        return title to parseSteps(rest.toString())
    }

    fun parseSteps(text: String): List<String> {
        val num = Regex("^\\s*\\(?(\\d+)\\s*[.)．、:：]\\s*(.+)$")
        val lines = text.lines().map { it.trim().trim('*', ' ') }.filter { it.isNotEmpty() }
        val numbered = lines.mapNotNull { num.find(it)?.groupValues?.get(2) }
        val raw = numbered.ifEmpty { lines.map { it.trimStart('-', '•', '・', ' ') } }
        return raw.map { Humanizer.ellipsize(Humanizer.plain(it).trim('*', ' '), 80) }
            .filter { it.isNotBlank() }
            .take(10)
    }

    // ---------------------------------------------------------------- run

    fun start(context: Context, goal: String, title: String?, plan: List<String>, scope: CoroutineScope) {
        if (job?.isActive == true) return
        val app = context.applicationContext as PixelOperatorApp
        verifyAvailable = true
        job = scope.launch(Dispatchers.Default) {
            val settings = app.settings.current()
            val initialTitle = title?.takeIf { it.isNotBlank() } ?: Humanizer.fallbackTitle(goal)
            record = RunRecord(
                id = UUID.randomUUID().toString(),
                goal = goal,
                startedAt = System.currentTimeMillis(),
                model = settings.model.title,
                title = initialTitle,
                plan = plan,
            )
            app.history.upsert(record)
            _state.value = AgentUiState(
                phase = AgentPhase.LOADING, goal = goal, title = initialTitle, maxSteps = settings.stepLimit,
                runId = record.id, plan = plan, action = Humanizer.loading,
            )
            try {
                val loaded = LlmRuntime.obtain(context, settings.model, settings.backend)
                record = record.copy(backend = loaded.backend)
                _state.update { it.copy(backend = loaded.backend) }
                log(0, StepKind.INFO, "モデル準備完了", "${loaded.model.title} · ${loaded.backend}")
                if (plan.isNotEmpty()) log(0, StepKind.PLAN, "承諾したプランで実行", plan.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"))

                if (title.isNullOrBlank()) {
                    val named = runCatching {
                        withTimeoutOrNull(12_000) { ask(loaded.engine, AgentTools.TITLE_PROMPT, goal, 0.2) }
                    }.getOrNull()
                    val clean = named?.lines()?.firstOrNull { it.isNotBlank() }
                        ?.let { Humanizer.plain(it).trim('「', '」', '"', '*', ' ') }
                        ?.takeIf { it.isNotBlank() && it.length <= 30 }
                    if (clean != null) {
                        val t = Humanizer.ellipsize(clean, 20)
                        record = record.copy(title = t)
                        app.history.upsert(record)
                        _state.update { it.copy(title = t) }
                    }
                }

                val executor = ToolExecutor(context, settings.confirmRisky) { text -> askUser(text) }
                runLoop(app, loaded.engine, executor, goal, settings.stepLimit, settings.verifyEachStep)
            } catch (e: CancellationException) {
                end(app, RunStatus.STOPPED, "ユーザーが停止しました。", AgentPhase.STOPPED)
                throw e
            } catch (t: Throwable) {
                val msg = Humanizer.plain(t.message ?: "不明なエラー", 300)
                log(_state.value.step, StepKind.ERROR, "エラーが発生しました", msg)
                end(app, RunStatus.FAILED, msg, AgentPhase.FAILED)
            } finally {
                runCatching { conversation?.close() }
                conversation = null
            }
        }
    }

    /** Kill switch. */
    fun stop() {
        pendingConfirm?.complete(false)
        runCatching { conversation?.cancelProcess() }
        job?.cancel()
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
        _state.update { it.copy(phase = AgentPhase.CONFIRM, confirmText = text) }
        log(_state.value.step, StepKind.CONFIRM, "確認をお願いしました", text)
        val ok = try { d.await() } finally { pendingConfirm = null }
        _state.update { it.copy(phase = prev, confirmText = null) }
        log(_state.value.step, StepKind.CONFIRM, if (ok) "許可されました" else "拒否されました", text)
        return ok
    }

    private fun newConversation(engine: Engine): Conversation {
        runCatching { conversation?.close() }
        val c = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(AgentTools.systemPrompt(_state.value.plan)),
                tools = AgentTools.all.map { tool(it) },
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
    ) {
        // Leave this app so the agent starts from the home screen.
        OperatorAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        delay(900)

        _state.update { it.copy(phase = AgentPhase.READING, action = Humanizer.reading) }
        val first = withContext(Dispatchers.Main) { executor.refresh() }
        var conv = newConversation(engine)
        var outgoing: Message = Message.user(firstPrompt(goal, first.text))
        val modelLog = mutableListOf<String>()
        val friendlyLog = mutableListOf<String>()
        var noToolStreak = 0

        for (step in 1..maxSteps) {
            _state.update { it.copy(step = step, phase = AgentPhase.THINKING, reasoning = "", action = Humanizer.thinking) }

            val reply = generate(conv, outgoing)
            val thought = Humanizer.reasoning(reply.text, 300)
            if (thought.isNotBlank()) log(step, StepKind.MODEL, "考え", thought)
            val plan = _state.value.plan
            if (plan.isNotEmpty()) {
                Humanizer.stepNumber(reply.text)?.let { n ->
                    _state.update { it.copy(planIndex = (n - 1).coerceIn(0, plan.lastIndex)) }
                }
            }

            val calls = reply.toolCalls.ifEmpty { FallbackParser.parse(reply.text) }
            if (calls.isEmpty()) {
                noToolStreak++
                if (noToolStreak >= 2 && verifyAvailable) {
                    // The model may consider the task done without saying so. Ask directly.
                    checkGoal(engine, goal, friendlyLog, executor.snapshot.text)?.let { summary ->
                        log(step, StepKind.CHECK, "目標の達成を確認しました", "")
                        end(app, RunStatus.SUCCESS, summary, AgentPhase.FINISHED)
                        return
                    }
                }
                if (noToolStreak >= 3) {
                    end(app, RunStatus.FAILED, "次の操作を決められませんでした。指示を具体的にして、もう一度お試しください。", AgentPhase.FAILED)
                    return
                }
                outgoing = Message.user(
                    "Write \"考え: ...\" and call exactly one tool now. If the goal is complete, call finish(summary).\n\nScreen:\n${executor.snapshot.text}"
                )
                continue
            }
            noToolStreak = 0

            val responses = mutableListOf<Content.ToolResponse>()
            var finishedSummary: String? = null
            var acted = false
            calls.forEachIndexed { index, call ->
                if (index > 0 || finishedSummary != null) {
                    responses.add(Content.ToolResponse(call.name, mapOf("result" to "skipped: only one action per turn")))
                    return@forEachIndexed
                }
                val display = Humanizer.describe(call.name, call.arguments, executor.snapshot)

                if (call.name == "revise_plan") {
                    val result = revisePlan(step, call)
                    _state.update { it.copy(phase = AgentPhase.READING, action = Humanizer.reading) }
                    val screen = withContext(Dispatchers.Main) { executor.refresh() }
                    responses.add(Content.ToolResponse(call.name, mapOf("result" to result, "screen" to screen.text)))
                    return@forEachIndexed
                }

                _state.update { it.copy(phase = AgentPhase.ACTING, action = display) }
                if (call.name != "finish") log(step, StepKind.TOOL, display.text, "", display.kind.name)

                val outcome = withContext(Dispatchers.Main) { executor.execute(call.name, call.arguments) }
                if (outcome.finished) {
                    finishedSummary = Humanizer.plain(outcome.summary.orEmpty(), 400).ifBlank { "完了しました。" }
                    responses.add(Content.ToolResponse(call.name, mapOf("result" to "finished")))
                    return@forEachIndexed
                }
                Humanizer.failure(outcome.result)?.let { log(step, StepKind.RESULT, it, "") }
                acted = call.name in STATE_CHANGING && Humanizer.failure(outcome.result) == null

                _state.update { it.copy(phase = AgentPhase.READING, action = Humanizer.reading) }
                val screen = withContext(Dispatchers.Main) { executor.refresh() }
                val argText = call.arguments.entries.joinToString(", ") { "${it.key}=${it.value}" }
                modelLog.add("${call.name}($argText) -> ${outcome.result.take(80)}")
                friendlyLog.add(display.text + (Humanizer.failure(outcome.result)?.let { "（$it）" } ?: ""))
                val payload = mutableMapOf<String, Any>("result" to outcome.result)
                if (outcome.attachScreen || call.name == "read_screen") payload["screen"] = screen.text
                payload["next"] = "Compare this screen with the goal. If the goal is achieved, call finish(summary) now. Otherwise write \"考え: ...\" and call the next tool."
                responses.add(Content.ToolResponse(call.name, payload))
            }

            finishedSummary?.let {
                log(step, StepKind.CHECK, "目標を達成しました", "")
                end(app, RunStatus.SUCCESS, it, AgentPhase.FINISHED)
                return
            }

            // Check step: after a successful action, ask briefly whether the goal is already met.
            if (acted && verifyEachStep && verifyAvailable) {
                _state.update { it.copy(phase = AgentPhase.CHECKING, action = Humanizer.checking) }
                val summary = checkGoal(engine, goal, friendlyLog, executor.snapshot.text)
                if (summary != null) {
                    log(step, StepKind.CHECK, "目標の達成を確認しました", "")
                    end(app, RunStatus.SUCCESS, summary, AgentPhase.FINISHED)
                    return
                }
            }

            outgoing = Message.tool(Contents.of(responses))

            // Keep the context window bounded: start a fresh conversation with a recap when it grows.
            val tokens = runCatching { conv.getTokenCount() }.getOrDefault(0)
            if (tokens > LlmRuntime.MAX_TOKENS * 6 / 10) {
                conv = newConversation(engine)
                outgoing = Message.user(recapPrompt(goal, modelLog, executor.snapshot.text))
                log(step, StepKind.INFO, "これまでの流れを要約しました", "長くなったため会話を整理して続けます")
            }
        }
        end(app, RunStatus.LIMIT, "ステップ上限（$maxSteps）に達したため停止しました。", AgentPhase.FAILED)
    }

    private fun revisePlan(step: Int, call: ToolCall): String {
        val steps = parseSteps(ToolExecutor.strArg(call.arguments, "steps"))
        val reason = Humanizer.plain(ToolExecutor.strArg(call.arguments, "reason"), 120)
        if (steps.isEmpty()) return "error: steps is empty. Give one step per line."
        val note = reason.ifBlank { "画面に合わせて手順を調整" }
        _state.update { it.copy(plan = steps, planIndex = it.planIndex.coerceIn(0, steps.lastIndex), planNote = note) }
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
            conv.sendMessageAsync(Message.user(prompt)).collect { m ->
                val t = m.toString()
                if (t.isNotEmpty()) {
                    sb.append(t)
                    onPartial?.invoke(sb.toString())
                }
            }
        }
        return sb.toString()
    }

    private data class Reply(val text: String, val toolCalls: List<ToolCall>)

    private suspend fun generate(conv: Conversation, message: Message): Reply {
        val sb = StringBuilder()
        val calls = mutableListOf<ToolCall>()
        var lastEmit = 0L
        conv.sendMessageAsync(message).collect { chunk ->
            val t = chunk.toString()
            if (t.isNotEmpty()) sb.append(t)
            if (chunk.toolCalls.isNotEmpty()) calls.addAll(chunk.toolCalls)
            val now = System.currentTimeMillis()
            if (now - lastEmit > 150) {
                lastEmit = now
                val shown = Humanizer.reasoning(sb.toString())
                if (shown.isNotBlank()) _state.update { it.copy(reasoning = shown) }
            }
        }
        val shown = Humanizer.reasoning(sb.toString())
        _state.update { it.copy(reasoning = shown) }
        return Reply(sb.toString(), calls)
    }

    private fun firstPrompt(goal: String, screen: String) =
        "Goal: $goal\n\nCurrent screen:\n$screen\n\nWrite \"考え: ...\" and call one tool to make progress."

    private fun recapPrompt(goal: String, log: List<String>, screen: String) = buildString {
        append("Goal: ").append(goal).append("\n\nActions so far:\n")
        log.takeLast(12).forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
        append("\nCurrent screen:\n").append(screen)
        append("\n\nIf the goal is already achieved, call finish(summary). Otherwise write \"考え: ...\" and call one tool.")
    }

    private fun log(step: Int, kind: StepKind, title: String, detail: String, action: String = "") {
        if (!::record.isInitialized) return
        record = record.copy(steps = record.steps + StepRecord(step, kind, title, detail, action = action))
        PixelOperatorApp.instance.history.upsert(record)
    }

    private fun end(app: PixelOperatorApp, status: RunStatus, message: String, phase: AgentPhase) {
        if (::record.isInitialized) {
            record = record.copy(endedAt = System.currentTimeMillis(), status = status, summary = message)
            app.history.upsert(record)
        }
        _state.update {
            it.copy(
                phase = phase, message = message, confirmText = null,
                action = if (phase == AgentPhase.FINISHED) ActionDisplay(ActionKind.FINISH, "完了しました") else null,
                planIndex = if (phase == AgentPhase.FINISHED) it.plan.size else it.planIndex,
            )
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

    fun parse(text: String): List<ToolCall> {
        if (text.isBlank()) return emptyList()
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

    private fun clean(s: String): String = s.trim().trim('"', '\'', '「', '」')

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
