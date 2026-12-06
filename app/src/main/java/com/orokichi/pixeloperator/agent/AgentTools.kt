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

    val names: Set<String> = all.map { it.name }.toSet()
    fun paramNames(tool: String): List<String> = all.firstOrNull { it.name == tool }?.params?.map { it.name } ?: emptyList()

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

    val SYSTEM_PROMPT: String get() = systemPrompt(emptyList())

    fun systemPrompt(plan: List<String>): String {
        if (plan.isEmpty()) return BASE_PROMPT
        return buildString {
            append(BASE_PROMPT).append("\n\nApproved plan (follow it as your method):\n")
            plan.forEachIndexed { i, s -> append(i + 1).append(". ").append(s).append('\n') }
            append(
                "\nStart each thought with the step you are on, e.g. \"考え: ステップ2: 検索欄が見えるので入力する\". " +
                    "If the screen differs from what the plan expects, adapt: call revise_plan with the new full list of steps and a reason, then continue. " +
                    "Finishing the goal matters more than following every step."
            )
        }
    }

    const val PLAN_PROMPT = """
You plan tasks for an agent that operates an Android phone (Google Pixel) by tapping, typing, scrolling and opening apps.
Write a short plan in Japanese for the user's goal. Use exactly this format and nothing else:
タイトル: <task name, at most 16 characters>
1. <step>
2. <step>
...
Use 2 to 8 steps. Each step is one short sentence about what to do on screen, e.g. "設定アプリを開く".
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
