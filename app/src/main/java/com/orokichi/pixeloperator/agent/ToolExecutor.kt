package com.orokichi.pixeloperator.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay

data class ToolOutcome(
    val result: String,
    val finished: Boolean = false,
    val summary: String? = null,
    /** Whether a fresh screen should be attached to the tool response. */
    val attachScreen: Boolean = true,
)

/** Asks the user to approve an action. Returns true when approved. */
fun interface RiskGate {
    suspend fun approve(description: String): Boolean
}

class ToolExecutor(
    private val context: Context,
    private val confirmRisky: Boolean,
    private val gate: RiskGate,
) {
    var snapshot: ScreenSnapshot = ScreenSnapshot.EMPTY
        private set

    private val service: OperatorAccessibilityService
        get() = OperatorAccessibilityService.instance
            ?: throw IllegalStateException("ユーザー補助サービスが無効です。設定で Pixel Operator を有効にしてください。")

    fun refresh(): ScreenSnapshot {
        snapshot = ScreenReader.capture(service)
        return snapshot
    }

    suspend fun execute(name: String, args: Map<String, Any?>): ToolOutcome = when (name) {
        "read_screen" -> ToolOutcome("ok")
        "tap" -> tap(intArg(args, "id"), long = false)
        "long_press" -> tap(intArg(args, "id"), long = true)
        "type_text" -> typeText(intArg(args, "id"), strArg(args, "text"))
        "press_enter" -> pressEnter(intArg(args, "id"))
        "scroll" -> scroll(strArg(args, "direction").lowercase())
        "back" -> global(AccessibilityService.GLOBAL_ACTION_BACK, "戻る")
        "home" -> global(AccessibilityService.GLOBAL_ACTION_HOME, "ホーム")
        "recents" -> global(AccessibilityService.GLOBAL_ACTION_RECENTS, "履歴")
        "open_notifications" -> global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "通知")
        "open_app" -> openApp(strArg(args, "name"))
        "wait" -> {
            val s = (args["seconds"]?.let { toInt(it) } ?: 2).coerceIn(1, 10)
            delay(s * 1000L)
            ToolOutcome("waited ${s}s")
        }
        "finish" -> ToolOutcome("done", finished = true, summary = strArg(args, "summary").ifBlank { "完了しました。" }, attachScreen = false)
        else -> ToolOutcome("error: unknown tool '$name'. Available: ${AgentTools.names.joinToString()}", attachScreen = false)
    }

    private fun node(id: Int?): ScreenNode? = id?.let { snapshot.nodes[it] }

    private fun missing(id: Int?) = ToolOutcome(
        "error: element [$id] is not on the current screen. Use a number from the latest screen.",
    )

    private suspend fun tap(id: Int?, long: Boolean): ToolOutcome {
        val n = node(id) ?: return missing(id)
        if (n.isPassword) return ToolOutcome("refused: password fields are off limits.")
        if (confirmRisky) {
            val ctxLabel = contextLabel(n)
            if (RiskPolicy.isRisky(ctxLabel)) {
                val verb = if (long) "長押し" else "タップ"
                val ok = gate.approve("「${n.label.ifBlank { ctxLabel.take(30) }}」を$verb します。続けますか？")
                if (!ok) return ToolOutcome("The user declined this action. Do not retry it; choose another way or call finish.")
            }
        }
        val action = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        val target = clickableAncestor(n.node, long)
        val done = target?.performAction(action) == true
        if (!done) {
            val cx = n.bounds.exactCenterX()
            val cy = n.bounds.exactCenterY()
            val ok = service.tapAt(cx, cy, if (long) 800 else 60)
            if (!ok) return ToolOutcome("error: could not tap [$id].")
        }
        settle()
        return ToolOutcome("ok: ${if (long) "long-pressed" else "tapped"} [$id] ${n.label}")
    }

    private suspend fun typeText(id: Int?, text: String): ToolOutcome {
        val n = node(id) ?: return missing(id)
        if (n.isPassword) return ToolOutcome("refused: never type into password fields.")
        var target: AccessibilityNodeInfo? = if (n.node.isEditable) n.node else findEditable(n.node)
        if (target == null) {
            clickableAncestor(n.node, false)?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            delay(400)
            target = service.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        }
        if (target == null) return ToolOutcome("error: [$id] is not a text field.")
        if (target.isPassword) return ToolOutcome("refused: never type into password fields.")
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        settle(400)
        return if (ok) ToolOutcome("ok: typed into [$id]") else ToolOutcome("error: the field did not accept text.")
    }

    private suspend fun pressEnter(id: Int?): ToolOutcome {
        val n = node(id) ?: return missing(id)
        if (n.isPassword) return ToolOutcome("refused: password fields are off limits.")
        if (confirmRisky && RiskPolicy.isMessagingApp(snapshot.packageName)) {
            val ok = gate.approve("メッセージアプリで送信（Enter）します。続けますか？")
            if (!ok) return ToolOutcome("The user declined sending. Call finish or choose another way.")
        }
        val target = if (n.node.isEditable) n.node else findEditable(n.node) ?: n.node
        val ok = target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        settle()
        return if (ok) ToolOutcome("ok: pressed enter") else ToolOutcome("error: enter is not available here. Tap the send/search button instead.")
    }

    private suspend fun scroll(direction: String): ToolOutcome {
        val dm = context.resources.displayMetrics
        val area = snapshot.nodes.values
            .filter { it.node.isScrollable }
            .maxByOrNull { it.bounds.width().toLong() * it.bounds.height() }
            ?.bounds
        val left = (area?.left ?: 0).toFloat()
        val top = (area?.top ?: 0).toFloat()
        val w = (area?.width() ?: dm.widthPixels).toFloat()
        val h = (area?.height() ?: dm.heightPixels).toFloat()
        val cx = left + w / 2
        val cy = top + h / 2
        val ok = when (direction) {
            "down" -> service.swipe(cx, top + h * 0.78f, cx, top + h * 0.25f)
            "up" -> service.swipe(cx, top + h * 0.25f, cx, top + h * 0.78f)
            "right" -> service.swipe(left + w * 0.85f, cy, left + w * 0.15f, cy)
            "left" -> service.swipe(left + w * 0.15f, cy, left + w * 0.85f, cy)
            else -> return ToolOutcome("error: direction must be down, up, left or right.", attachScreen = false)
        }
        settle(600)
        return if (ok) ToolOutcome("ok: scrolled $direction") else ToolOutcome("error: scroll failed")
    }

    private suspend fun global(action: Int, label: String): ToolOutcome {
        val ok = service.performGlobalAction(action)
        settle(700)
        return if (ok) ToolOutcome("ok: $label") else ToolOutcome("error: $label failed")
    }

    private suspend fun openApp(name: String): ToolOutcome {
        if (name.isBlank()) return ToolOutcome("error: name is empty", attachScreen = false)
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0).map {
            it.loadLabel(pm).toString() to it.activityInfo.packageName
        }.filter { it.second != context.packageName }
        val q = name.trim().lowercase()
        val match = apps.firstOrNull { it.first.lowercase() == q }
            ?: apps.firstOrNull { it.first.lowercase().startsWith(q) }
            ?: apps.firstOrNull { it.first.lowercase().contains(q) }
            ?: apps.firstOrNull { q.contains(it.first.lowercase()) && it.first.length >= 2 }
            ?: apps.firstOrNull { it.second.lowercase().contains(q.replace(" ", "")) }
        if (match == null) {
            val names = apps.map { it.first }.sorted().take(60).joinToString(", ")
            return ToolOutcome("error: no app named '$name'. Installed apps: $names", attachScreen = false)
        }
        val intent = pm.getLaunchIntentForPackage(match.second)
            ?: return ToolOutcome("error: ${match.first} cannot be launched")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        context.startActivity(intent)
        settle(1500)
        return ToolOutcome("ok: opened ${match.first}")
    }

    private suspend fun settle(ms: Long = 900) = delay(ms)

    private fun clickableAncestor(n: AccessibilityNodeInfo, long: Boolean): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = n
        var hops = 0
        while (cur != null && hops < 6) {
            if (if (long) cur.isLongClickable else cur.isClickable) return cur
            cur = cur.parent
            hops++
        }
        return null
    }

    private fun findEditable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isEditable) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            findEditable(c)?.let { return it }
        }
        return null
    }

    /** Label of the node plus nearby text, used to judge whether an action is risky. */
    private fun contextLabel(n: ScreenNode): String {
        val parts = mutableListOf(n.label)
        n.node.contentDescription?.let { parts.add(it.toString()) }
        n.node.viewIdResourceName?.let { parts.add(it.substringAfterLast('/')) }
        clickableAncestor(n.node, false)?.let { a ->
            a.text?.let { parts.add(it.toString()) }
            a.contentDescription?.let { parts.add(it.toString()) }
        }
        return parts.joinToString(" ")
    }

    companion object {
        fun toInt(v: Any): Int? = when (v) {
            is Number -> v.toInt()
            is String -> v.trim().trim('"', '[', ']').toDoubleOrNull()?.toInt()
            else -> v.toString().toDoubleOrNull()?.toInt()
        }

        fun intArg(args: Map<String, Any?>, key: String): Int? = args[key]?.let { toInt(it) }
        fun strArg(args: Map<String, Any?>, key: String): String = args[key]?.toString().orEmpty()
    }
}

object RiskPolicy {
    private val risky = Regex(
        "(送信|送る|購入|買う|支払|決済|注文|削除|消去|ゴミ箱|アンインストール|投稿|ポスト|送金|振込|振り込|確定|課金|" +
            "\\bsend\\b|\\bbuy\\b|purchase|\\bpay\\b|checkout|place order|\\border\\b|delete|remove|trash|uninstall|" +
            "\\bpost\\b|tweet|transfer|subscribe|confirm purchase)",
        RegexOption.IGNORE_CASE,
    )
    private val messaging = setOf(
        "com.google.android.apps.messaging", "jp.naver.line.android", "com.whatsapp", "com.discord",
        "org.telegram.messenger", "com.google.android.gm", "com.twitter.android", "com.instagram.android",
        "com.facebook.orca", "com.slack", "com.microsoft.teams", "com.google.android.apps.dynamite",
    )

    fun isRisky(label: String) = risky.containsMatchIn(label)
    fun isMessagingApp(pkg: String) = pkg in messaging
}
