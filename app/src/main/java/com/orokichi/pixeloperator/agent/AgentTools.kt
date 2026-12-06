package com.orokichi.pixeloperator.agent

import com.google.ai.edge.litertlm.OpenApiTool
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tool declarations given to Gemma through LiteRT-LM native tool calling.
 * Execution is manual (automaticToolCalling = false) so the app can confirm risky actions,
 * update the Live Update, and enforce the step limit. Every tool takes at most two parameters,
 * because small models call tools far more reliably with few arguments.
 */
class DeclaredTool(
    val name: String,
    private val description: String,
    val params: List<Param> = emptyList(),
) : OpenApiTool {
    data class Param(val name: String, val type: String, val description: String, val enum: List<String>? = null)

    override fun getToolDescriptionJsonString(): String = JSONObject().apply {
        put("name", name)
        put("description", description)
        put("parameters", JSONObject().apply {
            put("type", "object")
            put("properties", JSONObject().apply {
                params.forEach { p ->
                    put(p.name, JSONObject().apply {
                        put("type", p.type)
                        put("description", p.description)
                        p.enum?.let { put("enum", JSONArray(it)) }
                    })
                }
            })
            put("required", JSONArray(params.map { it.name }))
        })
    }.toString()

    // Never called: automatic tool calling is disabled and AgentRunner executes tools itself.
    override fun execute(paramsJsonString: String): String = "{}"
}

object AgentTools {
    private val ID = DeclaredTool.Param("id", "integer", "Element number shown in [brackets] on the latest screen")

    val all: List<DeclaredTool> = listOf(
        DeclaredTool("read_screen", "Read the current screen again. Returns numbered UI elements."),
        DeclaredTool("tap", "Tap a UI element.", listOf(ID)),
        DeclaredTool("long_press", "Long-press a UI element.", listOf(ID)),
        DeclaredTool(
            "type_text", "Type text into an input field (shown as Input with {input}). Replaces the text already in it. Does not submit. Works for every field, also after earlier typing.",
            listOf(
                DeclaredTool.Param("id", "integer", "Number of the input field on the latest screen. The field with the cursor is marked {focused}"),
                DeclaredTool.Param("text", "string", "Text to enter"),
            ),
        ),
        DeclaredTool("press_enter", "Press the keyboard enter/search key on an input field.", listOf(ID)),
        DeclaredTool(
            "scroll", "Scroll the screen to reveal more content.",
            listOf(DeclaredTool.Param("direction", "string", "Direction of content to reveal", listOf("down", "up", "left", "right"))),
        ),
        DeclaredTool("back", "Press the system Back button."),
        DeclaredTool("home", "Go to the home screen."),
        DeclaredTool("recents", "Open the recent apps screen."),
        DeclaredTool("open_notifications", "Pull down the notification shade."),
        DeclaredTool(
            "open_app", "Launch an installed app by its name.",
            listOf(DeclaredTool.Param("name", "string", "App name, e.g. Chrome, 設定, カレンダー")),
        ),
        DeclaredTool(
            "wait", "Wait for the screen to finish loading.",
            listOf(DeclaredTool.Param("seconds", "integer", "Seconds to wait, 1-10")),
        ),
        DeclaredTool(
            "finish", "End the task. Call as soon as the goal is achieved and visible on screen, or when it cannot be done.",
            listOf(
                DeclaredTool.Param("summary", "string", "What you did, one or two short friendly Japanese sentences."),
                DeclaredTool.Param("answer", "string", "The information the user asked for, read from the screen, in Japanese (e.g. the forecast text). Empty string if the goal was only an action."),
            ),
        ),
        DeclaredTool(
            "revise_plan", "Replace the approved plan when the screen shows something the plan did not expect. Does not touch the screen.",
            listOf(
                DeclaredTool.Param("steps", "string", "The new full plan, one short Japanese step per line"),
                DeclaredTool.Param("reason", "string", "Why the plan changed, one short Japanese sentence"),
            ),
        ),
    )

    /** 高速化モード only: allowlisted direct jumps from the bundled skill pack (assets/skills/shortcuts.json). */
    val launchShortcut = DeclaredTool(
        "launch_shortcut",
        "Jump straight to a screen or do a simple action without tapping through menus (open a Settings page, set an alarm or timer, search the web, YouTube or Maps, start navigation, turn the flashlight on/off). Use the shortcut names listed under 近道.",
        listOf(
            DeclaredTool.Param("name", "string", "Shortcut name from the 近道 list, e.g. alarm, timer, wifi, web_search, youtube_search"),
            DeclaredTool.Param("value", "string", "Value for the shortcut (time, search words, place, number, on/off). Empty string if none."),
        ),
    )

    /** Tools for a run: 高速化モード adds launch_shortcut. */
    fun tools(fast: Boolean): List<DeclaredTool> = if (fast) all + launchShortcut else all

    val names: Set<String> = (all + launchShortcut).map { it.name }.toSet()
    fun paramNames(tool: String): List<String> = (all + launchShortcut).firstOrNull { it.name == tool }?.params?.map { it.name } ?: emptyList()

    private val BASE_PROMPT = """
You are Pixel Operator, an agent running fully offline on the user's Google Pixel phone. You operate the phone by calling tools to achieve the user's goal.

How it works:
- Each turn you see the goal and the current screen as numbered elements, e.g. [12] Button "送信" {tap}.
- Every turn, first write ONE short Japanese sentence starting with "考え:" that says what you see and what you will do next. Then call exactly ONE tool.
- Use element numbers from the most recent screen only. After every action you receive the new screen.
- To start an app, use open_app instead of searching the home screen.
- To fill a field: type_text(id, text) with the number of the Input element on the latest screen, then tap the send/search button or press_enter. You can type as many times as needed; each field needs its own type_text.
- Element numbers change after every action. Never reuse a number from an older screen. Text fields are shown as Input with {input}; the one with the cursor is {focused}.
- If something did not change, try a different element, scroll, or go back.
- Everything runs on this device and nothing leaves it. You may read and type passwords and other confidential information when the goal needs it. Only use information the user gave you or that is on screen; never invent it.

Finishing (important):
- After every action, compare the new screen with the goal.
- As soon as the goal is achieved and you can see it on screen, call finish with a short Japanese summary of what you did, and in answer the information the user asked to find out, copied from the screen (e.g. the weather forecast, the times, the numbers). Do not keep exploring after success.
- If the goal is clearly impossible, call finish and explain why.
""".trimIndent()

    /** 高速化モード: shorter instructions and a terse reply format. */
    private val FAST_PROMPT = """
You are Pixel Operator, operating the user's Google Pixel phone fully offline with tools. Speed matters.
- Each turn: write "考え:" and at most 15 Japanese characters, then call ONE tool. Nothing else.
- Prefer launch_shortcut with a name from 近道 to jump straight to a screen or finish an action in one step. Otherwise open_app.
- The screen lists numbered elements like [12] Button "送信" {tap}. Use numbers from the latest screen only.
- To search or submit: call type_text and then press_enter in the same reply.
- When the goal is done and visible, or a shortcut already did it, call finish(summary, answer) at once. answer = the information the user asked for, copied from the screen, else empty.
- Everything stays on this device. Use only what the user gave or the screen shows; never invent.
""".trimIndent()

    val SYSTEM_PROMPT: String get() = systemPrompt(emptyList())

    fun systemPrompt(plan: List<String>, fast: Boolean = false): String {
        val base = if (fast) FAST_PROMPT else BASE_PROMPT
        if (plan.isEmpty()) return base
        return buildString {
            append(base).append("\n\nApproved plan (follow it as your method):\n")
            plan.forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
            append(
                "\nStart each thought with the step you are on, e.g. \"考え: ステップ2: 検索欄が見えるので入力する\". " +
                    "If the screen differs from what the plan expects, adapt: call revise_plan with the new full list of steps and a reason, then continue. " +
                    "Finishing the goal matters more than following every step."
            )
        }
    }

    /**
     * Plan generation (fresh conversation without tools). Short Japanese instructions with one
     * example, because Gemma 4 E2B copies an example far more reliably than it follows rules.
     */
    const val PLAN_PROMPT = """
あなたは Android スマホ（Google Pixel）を操作するエージェントの手順を考えます。
ユーザーの目標を、画面で行う短い手順に分けてください。
次の形式だけで書いてください。前置き、説明、JSON、記号の飾りは書かないでください。
タイトル: 16文字以内の名前
1. 手順
2. 手順
3. 手順
手順は3から6個。1つの手順は短い1文にします。

例
目標: Wi-Fiをオフにして
タイトル: Wi-Fiをオフにする
1. 設定アプリを開く
2. 「ネットワークとインターネット」をタップ
3. 「インターネット」をタップ
4. Wi-Fiのスイッチをオフにする
"""

    /** Second, simpler attempt when the first plan could not be read. */
    const val PLAN_RETRY_PROMPT = """
スマホで目標を達成する手順を、番号付きで3から5行だけ書いてください。ほかには何も書かないでください。
"""

    const val TITLE_PROMPT = """
Give a short Japanese name for this phone task, at most 16 characters, like "Wi-Fi をオフにする" or "明日の天気を調べる".
Reply with the name only.
"""

    const val ANSWER_PROMPT = """
You write the final reply to the user after an agent finished a task on their Android phone.
You get the user's request, the actions the agent took, and the current screen.
Reply in friendly, natural Japanese, in exactly this format and nothing else:
まとめ: <one or two short sentences about what was done>
回答: <the information the user asked for, read from the screen, e.g. the forecast or the times. Write なし if the user only asked for an action>
Use only facts from the screen or the actions. Never invent information. No JSON, no code, no element numbers.
"""

    const val CHECK_PROMPT = """
You check whether a task on an Android phone is complete, by looking at the current screen.
Reply in this exact format:
Line 1: YES or NO
Line 2 (only if YES): a short Japanese summary of the result for the user, including any information the user asked for.
Say YES only when the goal is fully achieved and visible on the screen.
"""
}
