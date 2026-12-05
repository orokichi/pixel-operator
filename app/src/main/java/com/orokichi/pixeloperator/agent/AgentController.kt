package com.orokichi.pixeloperator.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AgentPhase(val label: String) {
    IDLE("待機中"),
    LOADING("モデルを読み込み中"),
    READING("画面を読み取り中"),
    THINKING("考え中"),
    ACTING("操作中"),
    CONFIRM("確認待ち"),
    FINISHED("完了"),
    FAILED("エラー"),
    STOPPED("停止しました"),
}

data class AgentUiState(
    val phase: AgentPhase = AgentPhase.IDLE,
    val goal: String = "",
    val step: Int = 0,
    val maxSteps: Int = 0,
    val streamText: String = "",
    val currentTool: String? = null,
    val confirmText: String? = null,
    val message: String = "",
    val backend: String = "",
    val runId: String? = null,
) {
    val active: Boolean
        get() = phase == AgentPhase.LOADING || phase == AgentPhase.READING || phase == AgentPhase.THINKING ||
            phase == AgentPhase.ACTING || phase == AgentPhase.CONFIRM
}

/**
 * Runs the agent loop: screen snapshot -> model -> tool call -> execute -> observe.
 * One run at a time. [stop] is the kill switch: it cancels inference and the loop immediately.
 */
object AgentController {
    private val _state = MutableStateFlow(AgentUiState())
    val state: StateFlow<AgentUiState> = _state

    private var job: Job? = null
    @Volatile private var conversation: Conversation? = null
    @Volatile private var pendingConfirm: CompletableDeferred<Boolean>? = null

    private lateinit var record: RunRecord

    fun start(context: Context, goal: String, scope: CoroutineScope) {
        if (job?.isActive == true) return
        val app = context.applicationContext as PixelOperatorApp
        job = scope.launch(Dispatchers.Default) {
            val settings = app.settings.current()
            record = RunRecord(
                id = UUID.randomUUID().toString(),
                goal = goal,
                startedAt = System.currentTimeMillis(),
                model = settings.model.title,
            )
            app.history.upsert(record)
            _state.value = AgentUiState(
                phase = AgentPhase.LOADING, goal = goal, maxSteps = settings.stepLimit, runId = record.id,
            )
            try {
                val loaded = LlmRuntime.obtain(context, settings.model, settings.backend)
                record = record.copy(backend = loaded.backend)
                _state.update { it.copy(backend = loaded.backend) }
                log(0, StepKind.INFO, "モデル準備完了", "${loaded.model.title} / ${loaded.backend}")

                val executor = ToolExecutor(context, settings.confirmRisky) { text -> askUser(text) }
                runLoop(app, loaded.engine, executor, goal, settings.stepLimit)
            } catch (e: CancellationException) {
                end(app, RunStatus.STOPPED, "ユーザーが停止しました。", AgentPhase.STOPPED)
                throw e
            } catch (e: Throwable) {
                log(_state.value.step, StepKind.ERROR, "エラー", e.message ?: e.javaClass.simpleName)
                end(app, RunStatus.FAILED, e.message ?: "不明なエラー", AgentPhase.FAILED)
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
        log(_state.value.step, StepKind.CONFIRM, "確認", text)
        val ok = try { d.await() } finally { pendingConfirm = null }
        _state.update { it.copy(phase = prev, confirmText = null) }
        log(_state.value.step, StepKind.CONFIRM, if (ok) "許可されました" else "拒否されました", text)
        return ok
    }

    private fun newConversation(engine: com.google.ai.edge.litertlm.Engine): Conversation {
        runCatching { conversation?.close() }
        val c = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(AgentTools.SYSTEM_PROMPT),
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
        engine: com.google.ai.edge.litertlm.Engine,
        executor: ToolExecutor,
        goal: String,
        maxSteps: Int,
    ) {
        // Leave this app so the agent starts from the home screen.
        OperatorAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        delay(900)

        _state.update { it.copy(phase = AgentPhase.READING) }
        val first = withContext(Dispatchers.Main) { executor.refresh() }
        var conv = newConversation(engine)
        var outgoing: Message = Message.user(firstPrompt(goal, first.text))
        val actionLog = mutableListOf<String>()
        var noToolStreak = 0

        for (step in 1..maxSteps) {
            _state.update { it.copy(step = step, phase = AgentPhase.THINKING, streamText = "", currentTool = null) }

            val reply = generate(conv, outgoing)
            if (reply.text.isNotBlank()) log(step, StepKind.MODEL, "モデルの考え", reply.text.trim().take(800))

            val calls = reply.toolCalls.ifEmpty { FallbackParser.parse(reply.text) }
            if (calls.isEmpty()) {
                noToolStreak++
                if (noToolStreak >= 3) {
                    end(app, RunStatus.FAILED, "モデルがツールを呼び出しませんでした: ${reply.text.take(200)}", AgentPhase.FAILED)
                    return
                }
                outgoing = Message.user(
                    "Call exactly one tool now. If the goal is complete, call finish(summary).\n\nScreen:\n${executor.snapshot.text}"
                )
                continue
            }
            noToolStreak = 0

            val responses = mutableListOf<Content.ToolResponse>()
            var finishedSummary: String? = null
            calls.forEachIndexed { index, call ->
                if (index > 0 || finishedSummary != null) {
                    responses.add(Content.ToolResponse(call.name, mapOf("result" to "skipped: only one action per turn")))
                    return@forEachIndexed
                }
                val argText = call.arguments.entries.joinToString(", ") { "${it.key}=${it.value}" }
                val title = "${call.name}($argText)"
                _state.update { it.copy(phase = AgentPhase.ACTING, currentTool = title) }
                log(step, StepKind.TOOL, title, labelFor(executor, call))

                val outcome = withContext(Dispatchers.Main) { executor.execute(call.name, call.arguments) }
                if (outcome.finished) {
                    finishedSummary = outcome.summary
                    responses.add(Content.ToolResponse(call.name, mapOf("result" to "finished")))
                    return@forEachIndexed
                }
                _state.update { it.copy(phase = AgentPhase.READING) }
                val screen = withContext(Dispatchers.Main) { executor.refresh() }
                log(step, StepKind.RESULT, outcome.result.take(120), "")
                actionLog.add("$title -> ${outcome.result.take(80)}")
                val payload = if (outcome.attachScreen || call.name == "read_screen") {
                    mapOf("result" to outcome.result, "screen" to screen.text)
                } else {
                    mapOf("result" to outcome.result)
                }
                responses.add(Content.ToolResponse(call.name, payload))
            }

            finishedSummary?.let {
                end(app, RunStatus.SUCCESS, it, AgentPhase.FINISHED)
                return
            }

            outgoing = Message.tool(Contents.of(responses))

            // Keep the context window bounded: start a fresh conversation with a recap when it grows.
            val tokens = runCatching { conv.getTokenCount() }.getOrDefault(0)
            if (tokens > LlmRuntime.MAX_TOKENS * 6 / 10) {
                conv = newConversation(engine)
                outgoing = Message.user(recapPrompt(goal, actionLog, executor.snapshot.text))
                log(step, StepKind.INFO, "文脈を要約", "トークン数 $tokens のため会話をリセットしました")
            }
        }
        end(app, RunStatus.LIMIT, "ステップ上限（$maxSteps）に達しました。", AgentPhase.FAILED)
    }

    private fun labelFor(executor: ToolExecutor, call: ToolCall): String {
        val id = ToolExecutor.intArg(call.arguments, "id") ?: return ""
        return executor.snapshot.nodes[id]?.label?.let { "対象: $it" } ?: ""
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
            if (now - lastEmit > 120) {
                lastEmit = now
                val shown = sb.toString()
                _state.update { it.copy(streamText = shown.takeLast(400)) }
            }
        }
        _state.update { it.copy(streamText = sb.toString().takeLast(400)) }
        return Reply(sb.toString(), calls)
    }

    private fun firstPrompt(goal: String, screen: String) =
        "Goal: $goal\n\nCurrent screen:\n$screen\n\nCall one tool to make progress."

    private fun recapPrompt(goal: String, log: List<String>, screen: String) = buildString {
        append("Goal: ").append(goal).append("\n\nActions so far:\n")
        log.takeLast(12).forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
        append("\nCurrent screen:\n").append(screen).append("\n\nContinue. Call one tool.")
    }

    private fun log(step: Int, kind: StepKind, title: String, detail: String) {
        if (!::record.isInitialized) return
        record = record.copy(steps = record.steps + StepRecord(step, kind, title, detail))
        PixelOperatorApp.instance.history.upsert(record)
    }

    private fun end(app: PixelOperatorApp, status: RunStatus, message: String, phase: AgentPhase) {
        if (::record.isInitialized) {
            record = record.copy(endedAt = System.currentTimeMillis(), status = status, summary = message)
            app.history.upsert(record)
        }
        _state.update { it.copy(phase = phase, message = message, confirmText = null, currentTool = null) }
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
