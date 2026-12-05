package com.orokichi.pixeloperator.agent

import com.google.ai.edge.litertlm.OpenApiTool
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tool declarations given to Gemma through LiteRT-LM native tool calling.
 * Execution is manual (automaticToolCalling = false) so the app can confirm risky actions,
 * update the overlay, and enforce the step limit. Every tool takes at most two parameters,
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
            "type_text", "Replace the text of an input field. Does not submit.",
            listOf(ID, DeclaredTool.Param("text", "string", "Text to enter")),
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
            "finish", "End the task. Call when the goal is done or cannot be done.",
            listOf(DeclaredTool.Param("summary", "string", "Short result for the user, in Japanese")),
        ),
    )

    val names: Set<String> = all.map { it.name }.toSet()
    fun paramNames(tool: String): List<String> = all.firstOrNull { it.name == tool }?.params?.map { it.name } ?: emptyList()

    val SYSTEM_PROMPT = """
You are Pixel Operator, an agent running fully on the user's Google Pixel phone. You operate the phone by calling tools to achieve the user's goal.

How it works:
- Each turn you see the goal and the current screen as numbered elements, e.g. [12] Button "送信" {tap}.
- Call exactly ONE tool per turn. Use element numbers from the most recent screen only.
- After every action you receive the new screen. Check it before acting again.
- To start an app, use open_app instead of searching the home screen.
- To fill a field: type_text, then tap the send/search button or press_enter.
- If something did not change, try a different element, scroll, or go back.
- Never touch password fields. Do not invent information.
- When the goal is complete, or clearly impossible, call finish with a short Japanese summary.
""".trimIndent()
}
