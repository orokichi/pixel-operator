package com.orokichi.pixeloperator.agent

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay

data class ToolOutcome(
    val result: String,
    val finished: Boolean = false,
    val summary: String? = null,
    /** finish only: the information the user asked for, if any. */
    val answer: String? = null,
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
    private val showCursor: Boolean = true,
    /** 高速化モード: slim screen dumps, idle detection instead of fixed waits, launch_shortcut. */
    private val fast: Boolean = false,
    private val gate: RiskGate,
) {
    var snapshot: ScreenSnapshot = ScreenSnapshot.EMPTY
        private set

    private val service: OperatorAccessibilityService
        get() = OperatorAccessibilityService.instance
            ?: throw IllegalStateException("ユーザー補助サービスが無効です。設定で Pixel Operator を有効にしてください。")

    /** Reads the screen again; [full] forces the complete dump even in 高速化モード (for final answers). */
    fun refresh(full: Boolean = false): ScreenSnapshot {
        snapshot = ScreenReader.capture(service, slim = fast && !full)
        return snapshot
    }

    /** Context for starting activities: the accessibility service may start them from the background. */
    private val starter: Context get() = OperatorAccessibilityService.instance ?: context

    suspend fun execute(name: String, args: Map<String, Any?>): ToolOutcome = when (name) {
        "read_screen" -> ToolOutcome("ok")
        "tap" -> tap(idArg(args, snapshot), long = false)
        "long_press" -> tap(idArg(args, snapshot), long = true)
        "type_text" -> typeText(idArg(args, snapshot, preferEditable = true), textArg(args))
        "press_enter" -> pressEnter(idArg(args, snapshot, preferEditable = true))
        "scroll" -> scroll(strArg(args, "direction").lowercase())
        "back" -> global(AccessibilityService.GLOBAL_ACTION_BACK, "戻る")
        "home" -> global(AccessibilityService.GLOBAL_ACTION_HOME, "ホーム")
        "recents" -> global(AccessibilityService.GLOBAL_ACTION_RECENTS, "履歴")
        "open_notifications" -> global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "通知")
        "open_app" -> openApp(strArg(args, "name"))
        "launch_shortcut" -> launchShortcut(
            listOf("name", "id", "shortcut", "target").firstNotNullOfOrNull { k -> strArg(args, k).takeIf { it.isNotBlank() } }.orEmpty(),
            listOf("value", "arg", "query", "text", "time", "number", "to", "destination")
                .firstNotNullOfOrNull { k -> strArg(args, k).takeIf { it.isNotBlank() } }.orEmpty(),
        )
        "wait" -> {
            val s = (args["seconds"]?.let { toInt(it) } ?: 2).coerceIn(1, 10)
            delay(s * 1000L)
            ToolOutcome("waited ${s}s")
        }
        "finish" -> ToolOutcome(
            "done", finished = true,
            summary = strArg(args, "summary").ifBlank { strArg(args, "result") }.ifBlank { "完了しました。" },
            answer = listOf("answer", "info", "information", "reply", "response", "content")
                .firstNotNullOfOrNull { k -> strArg(args, k).takeIf { it.isNotBlank() } },
            attachScreen = false,
        )
        else -> ToolOutcome("error: unknown tool '$name'. Available: ${AgentTools.names.joinToString()}", attachScreen = false)
    }

    private fun node(id: Int?): ScreenNode? = id?.let { snapshot.nodes[it] }

    private fun missing(id: Int?) = ToolOutcome(
        "error: element [$id] is not on the current screen. Use a number from the latest screen.",
    )

    private suspend fun tap(id: Int?, long: Boolean): ToolOutcome {
        val n = node(id) ?: return missing(id)
        if (confirmRisky) {
            val ctxLabel = contextLabel(n)
            if (RiskPolicy.isRisky(ctxLabel)) {
                val verb = if (long) "長押し" else "タップ"
                val ok = gate.approve("「${n.label.ifBlank { ctxLabel.take(30) }}」を$verb します。続けますか？")
                if (!ok) return ToolOutcome("The user declined this action. Do not retry it; choose another way or call finish.")
            }
        }
        val action = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        val fresh = resolve(n)
        cursorClick(fresh, n.bounds, long)
        val target = fresh?.let { clickableAncestor(it, long) }
        val done = target?.performAction(action) == true
        if (!done) {
            val b = fresh?.let { f -> Rect().also { f.getBoundsInScreen(it) } }?.takeIf { !it.isEmpty } ?: n.bounds
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            val ok = service.tapAt(cx, cy, if (long) 800 else 60)
            if (!ok) return ToolOutcome("error: could not tap [$id].")
        }
        settle()
        return ToolOutcome("ok: ${if (long) "long-pressed" else "tapped"} [$id] ${n.label}")
    }

    private suspend fun typeText(id: Int?, text: String): ToolOutcome {
        val requested = node(id)
        Log.d(TAG, "type_text id=$id len=${text.length} found=${requested != null} editable=${requested?.isEditable} pkg=${snapshot.packageName} nodes=${snapshot.nodes.size}")
        var target: AccessibilityNodeInfo? = null
        var how = ""
        if (requested != null) {
            val fresh = resolve(requested)
            Log.d(TAG, "type_text resolved=${fresh != null} cls=${fresh?.className}")
            target = fresh?.let { editableNear(it) }
            if (target != null) how = "requested"
            if (target == null && fresh != null) {
                // Not a text field itself (e.g. a search bar that opens the real field): tap it, then use the focused field.
                tapNode(fresh, requested.bounds)
                target = waitForFocusedInput(1_500)
                if (target != null) how = "after-tap"
            }
        }
        if (target == null) {
            target = service.focusedInput()?.takeIf { it.isEditable }
            if (target != null) how = "focused"
        }
        if (target == null) {
            target = singleEditable()
            if (target != null) how = "only-field"
        }
        if (target == null) {
            Log.w(TAG, "type_text: no editable target for id=$id")
            return if (requested == null) {
                ToolOutcome("error: no text field found. Element [$id] is not on the current screen and no field has the cursor. Tap the input field (marked {input}) on the latest screen, then call type_text with its number.")
            } else {
                ToolOutcome("error: no text field found at [$id]. Tap the input field first (marked {input}), then call type_text with the number of that field on the new screen.")
            }
        }
        Log.d(TAG, "type_text target via $how cls=${target.className} focused=${target.isFocused} password=${target.isPassword}")

        val password = target.isPassword || requested?.isPassword == true
        if (how != "after-tap") cursorClick(target, requested?.bounds, false)
        val result = enterText(target, text, password)
        settle(400)
        val label = requested?.label?.takeIf { how == "requested" }.orEmpty()
        return when (result) {
            InputResult.VERIFIED, InputResult.UNVERIFIED -> {
                val shown = if (password) "" else " The field now contains: \"${text.take(60)}\"."
                ToolOutcome("ok: typed into ${if (how == "requested") "[$id] $label" else "the focused text field"}.$shown To submit, tap the send/search button or call press_enter.")
            }
            InputResult.MISMATCH -> ToolOutcome("error: could not confirm the text in the field. The field shows something else. Tap the field and try type_text again, or use a different field.")
            InputResult.REFUSED -> ToolOutcome("error: the field did not accept text. Tap the field first, then call type_text again.")
        }
    }

    private enum class InputResult { VERIFIED, UNVERIFIED, MISMATCH, REFUSED }

    /**
     * Input chain: focus/click the field, ACTION_SET_TEXT, verify by re-reading the text; then
     * clipboard + ACTION_PASTE; then a real tap on the field and SET_TEXT on whatever got focus.
     */
    private suspend fun enterText(field: AccessibilityNodeInfo, text: String, password: Boolean): InputResult {
        var t = field
        focus(t)
        t.refresh()
        val okSet = setText(t, text)
        delay(250)
        var check = verify(t, text, password)
        Log.d(TAG, "set_text ok=$okSet verify=$check")
        if (check == true || (okSet && check == null)) return if (check == true) InputResult.VERIFIED else InputResult.UNVERIFIED

        // Fallback 1: clipboard + paste (works in apps that ignore SET_TEXT, e.g. some WebView/Flutter fields).
        val okPaste = paste(t, text, password)
        delay(300)
        check = verify(t, text, password)
        Log.d(TAG, "paste ok=$okPaste verify=$check")
        if (check == true || (okPaste && check == null)) return if (check == true) InputResult.VERIFIED else InputResult.UNVERIFIED

        // Fallback 2: a real tap on the field, then SET_TEXT on the node that has the cursor.
        val b = Rect().also { t.getBoundsInScreen(it) }
        if (!b.isEmpty) {
            cursorClick(null, b, false)
            service.tapAt(b.exactCenterX(), b.exactCenterY())
            val f = waitForFocusedInput(1_000)
            if (f != null) {
                t = f
                val ok2 = setText(t, text)
                delay(250)
                check = verify(t, text, password)
                Log.d(TAG, "tap+set_text ok=$ok2 verify=$check")
                if (check == true || (ok2 && check == null)) return if (check == true) InputResult.VERIFIED else InputResult.UNVERIFIED
            }
        }
        return if (okSet || okPaste) InputResult.MISMATCH else InputResult.REFUSED
    }

    private suspend fun focus(n: AccessibilityNodeInfo) {
        if (n.isFocused) return
        val focused = n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (!focused || !n.refresh() || !n.isFocused) {
            if (n.isClickable) n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            else clickableAncestor(n, false)?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        delay(200) // let the keyboard and focus settle
    }

    private fun setText(n: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return runCatching { n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
    }

    private fun paste(n: AccessibilityNodeInfo, text: String, password: Boolean): Boolean {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return false
        return runCatching {
            val clip = ClipData.newPlainText("Pixel Operator", text)
            if (password && Build.VERSION.SDK_INT >= 33) {
                clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            }
            cm.setPrimaryClip(clip)
            n.refresh()
            val len = n.text?.length ?: 0
            if (len > 0 && !n.isShowingHintText) {
                n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, len)
                })
            }
            val ok = n.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            if (password) runCatching { cm.clearPrimaryClip() }
            ok
        }.getOrDefault(false)
    }

    /** true = the field shows the text, false = it shows something else, null = cannot be read (password, no text exposed). */
    private fun verify(n: AccessibilityNodeInfo, text: String, password: Boolean): Boolean? {
        if (!n.refresh()) return null
        if (password || n.isPassword) return null
        val cur = n.text?.toString() ?: return null
        if (n.isShowingHintText) return text.isEmpty()
        fun norm(s: String) = s.filter { it.isLetterOrDigit() }.lowercase()
        val want = norm(text)
        val got = norm(cur)
        return got == want || (want.isNotEmpty() && got.contains(want))
    }

    private suspend fun waitForFocusedInput(timeoutMs: Long): AccessibilityNodeInfo? {
        var waited = 0L
        while (waited <= timeoutMs) {
            service.focusedInput()?.takeIf { it.isEditable }?.let { return it }
            delay(150)
            waited += 150
        }
        return null
    }

    private suspend fun tapNode(n: AccessibilityNodeInfo, fallback: Rect) {
        cursorClick(n, fallback, false)
        val done = clickableAncestor(n, false)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (!done) {
            val b = Rect().also { n.getBoundsInScreen(it) }.takeIf { !it.isEmpty } ?: fallback
            service.tapAt(b.exactCenterX(), b.exactCenterY())
        }
        delay(300)
    }

    /** The editable node at, inside, or just above [n]. */
    private fun editableNear(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isEditable) return n
        findEditable(n)?.let { return it }
        var cur = n.parent
        var hops = 0
        while (cur != null && hops < 3) {
            if (cur.isEditable) return cur
            cur = cur.parent
            hops++
        }
        return null
    }

    /** The only visible text field on screen, when there is exactly one. */
    private fun singleEditable(): AccessibilityNodeInfo? {
        val root = service.appRoot() ?: return null
        val found = mutableListOf<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (found.size > 1 || depth > 40) return
            if (n.isEditable && n.isVisibleToUser) found.add(n)
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        return found.singleOrNull()
    }

    /**
     * A fresh node for [sn]. Cached nodes go stale while the model thinks (the keyboard opens,
     * lists re-render), so the cached node is refreshed, and if it is gone the screen is read
     * again and the same element is looked up by view id, label and position.
     */
    private fun resolve(sn: ScreenNode): AccessibilityNodeInfo? {
        val n = sn.node
        if (runCatching { n.refresh() }.getOrDefault(false) && n.isVisibleToUser) return n
        val now = runCatching { ScreenReader.capture(service) }.getOrNull() ?: return null
        val sameClass = now.nodes.values.filter { it.className == sn.className }
        val match = sameClass.firstOrNull { sn.viewId != null && it.viewId == sn.viewId && (sn.label.isEmpty() || it.label == sn.label) }
            ?: sameClass.firstOrNull { sn.viewId != null && it.viewId == sn.viewId }
            ?: sameClass.firstOrNull { sn.label.isNotEmpty() && it.label == sn.label }
            ?: sameClass.firstOrNull { it.bounds.contains(sn.bounds.centerX(), sn.bounds.centerY()) && (!sn.isEditable || it.isEditable) }
        Log.d(TAG, "resolve [${sn.id}] stale -> ${if (match != null) "re-found" else "not found"}")
        return match?.node
    }

    private suspend fun pressEnter(id: Int?): ToolOutcome {
        val n = node(id)
        if (confirmRisky && RiskPolicy.isMessagingApp(snapshot.packageName)) {
            val ok = gate.approve("メッセージアプリで送信（Enter）します。続けますか？")
            if (!ok) return ToolOutcome("The user declined sending. Call finish or choose another way.")
        }
        val enter = AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
        val fromId = n?.let { resolve(it) }?.let { editableNear(it) ?: it }
        val focused = service.focusedInput()
        Log.d(TAG, "press_enter id=$id fromId=${fromId != null} focused=${focused != null}")
        val ok = (fromId?.performAction(enter) == true) || (focused != null && focused != fromId && focused.performAction(enter))
        settle()
        return when {
            ok -> ToolOutcome("ok: pressed enter")
            n == null && focused == null -> missing(id)
            else -> ToolOutcome("error: enter is not available here. Tap the send/search button instead.")
        }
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
        val p = when (direction) {
            "down" -> floatArrayOf(cx, top + h * 0.78f, cx, top + h * 0.25f)
            "up" -> floatArrayOf(cx, top + h * 0.25f, cx, top + h * 0.78f)
            "right" -> floatArrayOf(left + w * 0.85f, cy, left + w * 0.15f, cy)
            "left" -> floatArrayOf(left + w * 0.15f, cy, left + w * 0.85f, cy)
            else -> return ToolOutcome("error: direction must be down, up, left or right.", attachScreen = false)
        }
        if (showCursor) {
            service.cursor.prepareSwipe(p[0], p[1])
            service.cursor.swipeAlong(p[0], p[1], p[2], p[3], SWIPE_MS)
        }
        val ok = service.swipe(p[0], p[1], p[2], p[3], SWIPE_MS)
        settle(600)
        return if (ok) ToolOutcome("ok: scrolled $direction") else ToolOutcome("error: scroll failed")
    }

    private suspend fun global(action: Int, label: String): ToolOutcome {
        if (showCursor) service.cursor.globalHint()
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
        starter.startActivity(intent)
        settle(1500, quiet = 350)
        return ToolOutcome("ok: opened ${match.first}")
    }

    /** Allowlisted direct jump from the bundled skill pack (高速化モード). */
    private suspend fun launchShortcut(name: String, value: String): ToolOutcome {
        val pack = SkillPack.get(context)
        val sc = pack.shortcut(name)
            ?: return ToolOutcome(
                "error: unknown shortcut '$name'. Known: ${pack.shortcuts.joinToString(", ") { it.id }}. Or use open_app.",
                attachScreen = false,
            )
        if (confirmRisky && sc.risky) {
            val ok = gate.approve("「${sc.label}」${if (value.isNotBlank()) "（$value）" else ""}を開きます。続けますか？")
            if (!ok) return ToolOutcome("The user declined this action. Do not retry it; choose another way or call finish.")
        }
        if (showCursor) service.cursor.globalHint()
        val result = ShortcutLauncher.launch(starter, sc, value)
        Log.d(TAG, "launch_shortcut ${sc.id} -> ${result.take(60)}")
        if (result.startsWith("ok")) settle(1200, quiet = 350)
        return ToolOutcome(result)
    }

    /**
     * Waits for the screen to settle after an action. Normal mode: a fixed [ms]. 高速化モード: until
     * the accessibility events go quiet for [quiet] ms, capped at [ms].
     */
    private suspend fun settle(ms: Long = 900, quiet: Long = 250) {
        if (fast) service.awaitIdle(quiet, ms) else delay(ms)
    }

    /** Moves the virtual cursor to the element's center and shows a click ripple (visual only). */
    private suspend fun cursorClick(n: AccessibilityNodeInfo?, fallback: Rect?, long: Boolean) {
        if (!showCursor) return
        val b = n?.let { f -> Rect().also { runCatching { f.getBoundsInScreen(it) } } }?.takeIf { !it.isEmpty } ?: fallback
        if (b == null || b.isEmpty) return
        service.cursor.clickAt(b.exactCenterX(), b.exactCenterY(), long)
    }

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
        private const val SWIPE_MS = 350L
        fun toInt(v: Any): Int? = when (v) {
            is Number -> v.toInt()
            is String -> v.trim().trim('"', '[', ']').toDoubleOrNull()?.toInt()
            else -> v.toString().toDoubleOrNull()?.toInt()
        }

        fun intArg(args: Map<String, Any?>, key: String): Int? = args[key]?.let { toInt(it) }
        fun strArg(args: Map<String, Any?>, key: String): String = args[key]?.toString().orEmpty().let(::cleanStr)

        private val ID_KEYS = listOf("id", "element", "element_id", "elementId", "index", "idx", "node", "target", "field", "number", "num")
        private val TEXT_KEYS = listOf("text", "value", "content", "query", "input", "string", "message", "keyword", "keywords")

        /** Strips Gemma's string delimiters and quotes that sometimes leak into argument values. */
        fun cleanStr(s: String): String = s.replace("<|\"|>", "").trim().let {
            if (it.length >= 2 && ((it.first() == '"' && it.last() == '"') || (it.first() == '「' && it.last() == '」'))) it.substring(1, it.length - 1) else it
        }

        /**
         * Element number from lenient argument forms: id / element / index ..., "[12]", "12", 12.0.
         * A label instead of a number ("検索") is looked up on [snap]; text fields win when [preferEditable].
         */
        fun idArg(args: Map<String, Any?>, snap: ScreenSnapshot? = null, preferEditable: Boolean = false): Int? {
            for (k in ID_KEYS) {
                val v = args[k] ?: continue
                toInt(v)?.let { return it }
                Regex("\\d+").find(v.toString())?.value?.toIntOrNull()?.let { return it }
                if (snap != null) {
                    val label = cleanStr(v.toString()).trim('[', ']', ' ')
                    if (label.isNotEmpty()) {
                        val hits = snap.nodes.values.filter { it.label.removePrefix("hint:").equals(label, true) || it.label.contains(label) }
                        (if (preferEditable) hits.firstOrNull { it.isEditable } else null)?.let { return it.id }
                        hits.firstOrNull()?.let { return it.id }
                    }
                }
            }
            return null
        }

        fun textArg(args: Map<String, Any?>): String {
            for (k in TEXT_KEYS) args[k]?.let { return cleanStr(it.toString()) }
            // A single unnamed string argument (e.g. {"arg1": "..."}).
            return args.entries.firstOrNull { it.key !in ID_KEYS && it.value is String }?.value?.let { cleanStr(it.toString()) }.orEmpty()
        }

        const val TAG = OperatorAccessibilityService.TAG
    }
}

object RiskPolicy {
    private val risky = Regex(
        "(送信|送る|発信|購入|買う|支払|決済|注文|削除|消去|ゴミ箱|アンインストール|投稿|ポスト|送金|振込|振り込|確定|課金|" +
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
