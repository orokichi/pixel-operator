package com.orokichi.pixeloperator.agent

/** What kind of action a step is. Drives the icon in the UI and the chip in the Live Update. */
enum class ActionKind(val chip: String) {
    SCREEN("認識中"),
    THINK("考え中"),
    TAP("タップ"),
    LONG_PRESS("長押し"),
    TYPE("入力"),
    ENTER("確定"),
    SCROLL("スクロール"),
    BACK("戻る"),
    HOME("ホーム"),
    RECENTS("アプリ"),
    NOTIFICATIONS("通知"),
    OPEN_APP("起動"),
    WAIT("待機"),
    FINISH("完了"),
    PLAN("プラン"),
    CHECK("確認中"),
    CONFIRM("確認待ち"),
    INFO("情報"),
    ERROR("エラー");

    companion object {
        fun of(name: String?): ActionKind? = entries.firstOrNull { it.name == name }
    }
}

/** A user-facing description of an action. Never contains tool names or JSON. */
data class ActionDisplay(val kind: ActionKind, val text: String)

/**
 * Turns tool calls and raw model output into natural Japanese. Everything the user sees about a run
 * (app UI, history, notification) goes through here, so raw function names and JSON never leak.
 */
object Humanizer {
    private const val MAX_LABEL = 22

    val reading = ActionDisplay(ActionKind.SCREEN, "画面を認識中")
    val thinking = ActionDisplay(ActionKind.THINK, "次の操作を考え中")
    val checking = ActionDisplay(ActionKind.CHECK, "目標を達成できたか確認中")
    val loading = ActionDisplay(ActionKind.INFO, "モデルを準備中")
    val answering = ActionDisplay(ActionKind.FINISH, "回答をまとめています")

    fun describe(name: String, args: Map<String, Any?>, snapshot: ScreenSnapshot): ActionDisplay {
        val node = ToolExecutor.idArg(args, snapshot, preferEditable = name == "type_text" || name == "press_enter")?.let { snapshot.nodes[it] }
        val label = node?.let { cleanLabel(it.label) }.orEmpty()
        return when (name) {
            "read_screen" -> reading
            "tap" -> ActionDisplay(ActionKind.TAP, if (label.isNotEmpty()) "「$label」をタップ" else "画面の項目をタップ")
            "long_press" -> ActionDisplay(ActionKind.LONG_PRESS, if (label.isNotEmpty()) "「$label」を長押し" else "画面の項目を長押し")
            "type_text" -> {
                val text = ToolExecutor.textArg(args)
                val field = if (node?.isPassword == true) "パスワード" else label
                val value = when {
                    node?.isPassword == true -> ""
                    text.isBlank() -> ""
                    else -> "「${ellipsize(text.replace('\n', ' '), 16)}」と"
                }
                ActionDisplay(ActionKind.TYPE, if (field.isNotEmpty()) "「$field」欄に${value}入力" else "入力欄に${value}入力")
            }
            "press_enter" -> ActionDisplay(ActionKind.ENTER, "入力を確定")
            "scroll" -> ActionDisplay(
                ActionKind.SCROLL,
                when (ToolExecutor.strArg(args, "direction").lowercase()) {
                    "up" -> "上にスクロール"
                    "left" -> "左にスクロール"
                    "right" -> "右にスクロール"
                    else -> "下にスクロール"
                },
            )
            "back" -> ActionDisplay(ActionKind.BACK, "前の画面に戻る")
            "home" -> ActionDisplay(ActionKind.HOME, "ホーム画面に移動")
            "recents" -> ActionDisplay(ActionKind.RECENTS, "最近使ったアプリを表示")
            "open_notifications" -> ActionDisplay(ActionKind.NOTIFICATIONS, "通知を開く")
            "open_app" -> {
                val app = cleanLabel(ToolExecutor.strArg(args, "name"))
                ActionDisplay(ActionKind.OPEN_APP, if (app.isNotEmpty()) "「$app」を開く" else "アプリを開く")
            }
            "wait" -> {
                val s = (args["seconds"]?.let { ToolExecutor.toInt(it) } ?: 2).coerceIn(1, 10)
                ActionDisplay(ActionKind.WAIT, "読み込みを待機（${s} 秒）")
            }
            "launch_shortcut" -> {
                val raw = listOf("name", "id", "shortcut").firstNotNullOfOrNull { k -> ToolExecutor.strArg(args, k).takeIf { it.isNotBlank() } }.orEmpty()
                val label = SkillPack.labelOf(raw) ?: cleanLabel(raw)
                val value = listOf("value", "arg", "query", "text", "time")
                    .firstNotNullOfOrNull { k -> ToolExecutor.strArg(args, k).takeIf { it.isNotBlank() } }
                    ?.let { "（${ellipsize(it, 16)}）" }.orEmpty()
                ActionDisplay(ActionKind.OPEN_APP, if (label.isNotEmpty()) "近道で「$label」$value" else "近道で移動")
            }
            "finish" -> ActionDisplay(ActionKind.FINISH, "完了を報告")
            "revise_plan" -> ActionDisplay(ActionKind.PLAN, "プランを変更")
            else -> ActionDisplay(ActionKind.INFO, "操作を実行")
        }
    }

    /** Friendly line for a failed tool result. Returns null when the action succeeded. */
    fun failure(result: String): String? {
        val r = result.lowercase()
        return when {
            r.startsWith("ok") || r.startsWith("waited") || r == "done" || r == "finished" -> null
            "declined" in r -> "ユーザーが拒否しました"
            "no text field" in r -> "文字を入力する欄が見つかりませんでした"
            "not on the current screen" in r -> "対象が画面に見つかりませんでした"
            "no app named" in r -> "そのアプリが見つかりませんでした"
            "not a text field" in r -> "文字を入力する欄が見つかりませんでした"
            "did not accept text" in r -> "入力欄が文字を受け付けませんでした"
            "could not confirm the text" in r -> "入力した文字を確認できませんでした"
            "enter is not available" in r -> "確定キーが使えませんでした"
            "scroll" in r -> "スクロールできませんでした"
            r.startsWith("error") || r.startsWith("refused") -> "操作できませんでした"
            else -> null
        }
    }

    private val toolCallText = Regex("\\b[a-z_]{3,}\\s*\\([^()]*\\)")
    private val jsonBlock = Regex("\\{[^{}]*\\}")
    private val tags = Regex("<[^<>]{1,40}>")
    private val fences = Regex("```[a-zA-Z]*")
    private val prefix = Regex("^\\s*(考え|思考|thought|thinking|reasoning)\\s*[:：]\\s*", RegexOption.IGNORE_CASE)
    private val stepPrefix = Regex("^\\s*(ステップ|step)\\s*(\\d+)\\s*[:：.、]?\\s*", RegexOption.IGNORE_CASE)
    private val stepAnywhere = Regex("(ステップ|step)\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val toolWords = Regex("\\b(tool_?call|function_?call|tool_?code|call:|arguments|read_screen|type_text|press_enter|long_press|open_app|open_notifications|revise_plan|launch_shortcut)\\b", RegexOption.IGNORE_CASE)

    /** Short, display-safe version of the model's reasoning. */
    fun reasoning(raw: String, max: Int = 90): String {
        if (raw.isBlank()) return ""
        var t = raw
        // Anything after a JSON-looking start is tool output, not reasoning.
        val brace = t.indexOf('{')
        if (brace >= 0) t = t.substring(0, brace)
        t = t.replace(tags, " ").replace(fences, " ").replace(jsonBlock, " ").replace(toolCallText, " ")
            .replace(toolWords, " ")
        val lines = t.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var s = lines.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        s = s.replace(prefix, "").replace(stepPrefix, "").replace(prefix, "").trim()
        s = s.trim('"', '\'', '`', '*', '-', ' ')
        return ellipsize(s, max)
    }

    /** Plan step number the model says it is on ("ステップ2: ..."), 1-based. */
    fun stepNumber(raw: String): Int? = stepAnywhere.find(raw.take(160))?.groupValues?.get(2)?.toIntOrNull()

    /** Display-safe text for anything else coming from the model (summaries, plan steps). */
    fun plain(raw: String, max: Int = 400): String {
        var t = raw.replace(tags, " ").replace(fences, " ").replace(jsonBlock, " ").replace(toolCallText, " ")
        t = t.replace(Regex("[ \\t]+"), " ").trim()
        return ellipsize(t, max)
    }

    fun cleanLabel(raw: String): String {
        val s = raw.removePrefix("hint:").replace('\n', ' ').trim().trim('"', '「', '」')
        return ellipsize(s, MAX_LABEL)
    }

    fun ellipsize(s: String, max: Int): String = if (s.length <= max) s else s.take(max - 1).trimEnd() + "…"

    /** Short task name from the goal when the model does not provide one. */
    fun fallbackTitle(goal: String): String {
        val first = goal.trim().lines().firstOrNull().orEmpty()
            .replace(Regex("(して(ください)?|してほしい|お願い(します)?)[。.!！]*$"), "")
            .trim()
        return ellipsize(first.ifEmpty { "タスク" }, 20)
    }

    private val legacyCall = Regex("^([a-z_]+)\\((.*)\\)$")

    /**
     * History written by v1.0 stored raw calls like `tap(id=12)` with detail `対象: Wi-Fi`.
     * Rewrites such entries for display.
     */
    fun legacy(title: String, detail: String): ActionDisplay? {
        val m = legacyCall.find(title.trim()) ?: return null
        val name = m.groupValues[1]
        val args = m.groupValues[2].split(',').mapNotNull {
            val kv = it.split('=', limit = 2); if (kv.size == 2) kv[0].trim() to kv[1].trim() else null
        }.toMap()
        val target = detail.removePrefix("対象:").trim()
        val d = describe(name, args, ScreenSnapshot("", "", emptyMap()))
        return if (target.isNotEmpty() && (name == "tap" || name == "long_press" || name == "type_text")) {
            val t = cleanLabel(target)
            when (name) {
                "tap" -> ActionDisplay(ActionKind.TAP, "「$t」をタップ")
                "long_press" -> ActionDisplay(ActionKind.LONG_PRESS, "「$t」を長押し")
                else -> ActionDisplay(ActionKind.TYPE, "「$t」欄に入力")
            }
        } else d
    }

    /** Old result lines ("ok: tapped [12] ...") carry nothing for the user, except failures. */
    fun legacyResult(title: String): String? = failure(title)
}
