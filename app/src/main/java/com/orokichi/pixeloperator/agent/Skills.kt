package com.orokichi.pixeloperator.agent

import android.accessibilityservice.AccessibilityService
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/** One operation skill: a SKILL.md (Agent Skills format) bundled in assets/skills/<id>/. */
data class Skill(
    val id: String,
    val description: String,
    val keywords: List<String>,
    val packages: List<String>,
    val shortcuts: List<String>,
    /** Markdown body without the front matter. */
    val body: String,
)

/** An allowlisted direct jump: a Settings screen, an app intent, or a built-in action. */
data class Shortcut(
    val id: String,
    val label: String,
    val keywords: List<String>,
    val action: String?,
    val uri: String?,
    val pkg: String?,
    val special: String?,
    val fallback: String?,
    val arg: String?,
    val extras: Map<String, String>,
    val risky: Boolean,
)

/**
 * Bundled operation skills for Android 16/17 on Pixel (assets/skills, versioned in manifest.json).
 * Used by 高速化モード (snippets injected into the prompt, launch_shortcut tool) and by planning.
 */
object SkillPack {
    private const val TAG = "PixelOpSkills"

    class Pack(val version: String, val skills: List<Skill>, val shortcuts: List<Shortcut>) {
        fun shortcut(raw: String): Shortcut? {
            val q = raw.trim().lowercase().replace('-', '_').replace(' ', '_')
            if (q.isEmpty()) return null
            return shortcuts.firstOrNull { it.id == q }
                ?: shortcuts.firstOrNull { it.label == raw.trim() }
                ?: shortcuts.firstOrNull { s -> s.keywords.any { SkillPack.norm(it) == SkillPack.norm(raw) } }
                ?: shortcuts.firstOrNull { q.length >= 3 && (it.id.startsWith(q) || q.startsWith(it.id)) }
        }
    }

    @Volatile private var pack: Pack? = null

    fun get(context: Context): Pack {
        pack?.let { return it }
        synchronized(this) {
            pack?.let { return it }
            val p = runCatching { load(context.applicationContext) }.getOrElse {
                Log.w(TAG, "skill pack failed to load: ${it.javaClass.simpleName} ${it.message}")
                Pack("0", emptyList(), emptyList())
            }
            Log.i(TAG, "skill pack ${p.version}: ${p.skills.size} skills, ${p.shortcuts.size} shortcuts")
            pack = p
            return p
        }
    }

    private fun load(context: Context): Pack {
        val am = context.assets
        fun read(path: String) = am.open(path).bufferedReader().use { it.readText() }
        val manifest = JSONObject(read("skills/manifest.json"))
        val skills = manifest.getJSONArray("skills").objects().map { o ->
            val md = read("skills/" + o.getString("file"))
            val (front, body) = splitFrontMatter(md)
            Skill(
                id = o.getString("id"),
                description = front["description"].orEmpty(),
                keywords = o.optJSONArray("keywords").strings(),
                packages = o.optJSONArray("packages").strings(),
                shortcuts = o.optJSONArray("shortcuts").strings(),
                body = body.trim(),
            )
        }
        val sj = JSONObject(read("skills/shortcuts.json"))
        val shortcuts = sj.getJSONArray("shortcuts").objects().map { o ->
            val ex = o.optJSONObject("extras")
            Shortcut(
                id = o.getString("id"),
                label = o.optString("label"),
                keywords = o.optJSONArray("keywords").strings(),
                action = o.optString("action").ifBlank { null },
                uri = o.optString("uri").ifBlank { null },
                pkg = o.optString("package").ifBlank { null },
                special = o.optString("special").ifBlank { null },
                fallback = o.optString("fallback").ifBlank { null },
                arg = o.optString("arg").ifBlank { null },
                extras = ex?.keys()?.asSequence()?.associateWith { ex.optString(it) }.orEmpty(),
                risky = o.optBoolean("risky", false),
            )
        }
        return Pack(manifest.optString("version", "0"), skills, shortcuts)
    }

    /** Minimal YAML front matter split: top-level `key: value` lines only. */
    private fun splitFrontMatter(md: String): Pair<Map<String, String>, String> {
        val lines = md.lines()
        if (lines.firstOrNull()?.trim() != "---") return emptyMap<String, String>() to md
        val end = lines.drop(1).indexOfFirst { it.trim() == "---" }
        if (end < 0) return emptyMap<String, String>() to md
        val map = lines.subList(1, end + 1).mapNotNull { l ->
            if (l.startsWith(" ")) null else l.split(':', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() }
        }.toMap()
        return map to lines.drop(end + 2).joinToString("\n")
    }

    /** Display label of a shortcut when the pack is already loaded (no disk access). */
    fun labelOf(name: String): String? = pack?.shortcut(name)?.label

    fun norm(s: String): String = s.lowercase().replace(Regex("[\\s\\-・_]"), "")

    private fun score(skill: Skill, text: String, pkg: String?): Int {
        var s = if (pkg != null && pkg in skill.packages) 6 else 0
        skill.keywords.forEach { k -> if (text.contains(norm(k))) s += 2 }
        return s
    }

    /** The skills that match [goal] and the app on screen, best first. */
    fun relevant(context: Context, goal: String, pkg: String?, max: Int = 2): List<Skill> {
        val text = norm(goal)
        return get(context).skills
            .map { it to score(it, text, pkg) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(max)
            .map { it.first }
    }

    /** Shortcuts whose keywords appear in [goal], plus those the chosen skills list. */
    fun relevantShortcuts(context: Context, goal: String, skills: List<Skill>, max: Int = 6): List<Shortcut> {
        val p = get(context)
        val text = norm(goal)
        val byKeyword = p.shortcuts
            .map { s -> s to s.keywords.count { text.contains(norm(it)) } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
        val fromSkills = skills.flatMap { it.shortcuts }.mapNotNull { id -> p.shortcuts.firstOrNull { it.id == id } }
        return (byKeyword + fromSkills).distinctBy { it.id }.take(max)
    }

    /**
     * Prompt block for 高速化モード: the matching skills (trimmed to [budget] characters) and the
     * matching shortcut ids. Empty when nothing matches, to keep tokens small.
     */
    fun snippet(context: Context, goal: String, pkg: String?, budget: Int = 1100, exclude: Set<String> = emptySet()): Pair<String, List<String>> {
        val skills = relevant(context, goal, pkg).filter { it.id !in exclude }
        val shortcuts = relevantShortcuts(context, goal, skills)
        if (skills.isEmpty() && shortcuts.isEmpty()) return "" to emptyList()
        val sb = StringBuilder()
        if (shortcuts.isNotEmpty()) {
            sb.append("近道 launch_shortcut(name, value):\n")
            shortcuts.forEach { s ->
                sb.append("- ").append(s.id).append(": ").append(s.label)
                s.arg?.let { sb.append("（value: ").append(it).append('）') }
                sb.append('\n')
            }
        }
        val per = if (skills.isEmpty()) 0 else ((budget - sb.length) / skills.size).coerceAtLeast(200)
        skills.forEach { sk ->
            sb.append("スキル ").append(sk.id).append(":\n").append(Humanizer.ellipsize(sk.body, per)).append('\n')
        }
        return sb.toString().trim() to skills.map { it.id }
    }

    /** Short hints for planning: matching app knowledge without tool names. */
    fun planHints(context: Context, goal: String, budget: Int = 600): String {
        val skills = relevant(context, goal, null, max = 2)
        if (skills.isEmpty()) return ""
        val per = budget / skills.size
        return skills.joinToString("\n") { sk ->
            val lines = sk.body.lines().filter { it.isNotBlank() && "launch_shortcut" !in it }.joinToString("\n")
            Humanizer.ellipsize(lines, per)
        }
    }

    /** Main app of the best matching skill, for heuristic plans ("「時計」を開く"). */
    fun appFor(context: Context, goal: String): String? = when (relevant(context, goal, null, 1).firstOrNull()?.id) {
        "settings" -> "設定"
        "quick-settings" -> "クイック設定"
        "chrome" -> "Chrome"
        "google-search" -> "Google"
        "gmail" -> "Gmail"
        "maps" -> "マップ"
        "youtube" -> "YouTube"
        "messages" -> "メッセージ"
        "phone" -> "電話"
        "camera" -> "カメラ"
        "clock" -> "時計"
        "calendar" -> "カレンダー"
        "play-store" -> "Play ストア"
        "files" -> "Files"
        "photos" -> "フォト"
        else -> null
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
}

/**
 * Builds and starts the intent for an allowlisted [Shortcut]. Only the actions and URI schemes
 * below can be started, never ACTION_CALL or anything that sends, pays or deletes by itself.
 */
object ShortcutLauncher {
    private const val TAG = "PixelOpSkills"

    private val ACTIONS = listOf(
        "android.settings.", "android.intent.action.VIEW", "android.intent.action.WEB_SEARCH",
        "android.intent.action.DIAL", "android.intent.action.SENDTO", "android.intent.action.INSERT",
        "android.media.action.STILL_IMAGE_CAMERA", "android.media.action.VIDEO_CAMERA",
        "android.intent.action.SET_WALLPAPER", "android.intent.action.VIEW_DOWNLOADS",
        "android.intent.action.SHOW_ALARMS", "android.intent.action.SHOW_TIMERS",
        "android.intent.action.POWER_USAGE_SUMMARY",
    )
    private val SCHEMES = setOf("http", "https", "geo", "google.navigation", "tel", "smsto", "mailto", "market", "content", "package")

    private fun allowed(action: String) = ACTIONS.any { if (it.endsWith(".")) action.startsWith(it) else action == it }

    /** Starts [sc] with [value]. Returns a tool result line ("ok: ..." or "error: ..."). */
    fun launch(context: Context, sc: Shortcut, value: String): String {
        val v = value.trim()
        return try {
            when (sc.special) {
                null -> start(context, sc, v)
                "quick_settings" -> global(context, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "opened quick settings")
                "notifications" -> global(context, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "opened the notification shade")
                "screenshot" -> global(context, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "took a screenshot")
                "flashlight" -> torch(context, v)
                "media_volume" -> volume(context, v)
                "alarm" -> alarm(context, v)
                "timer" -> timer(context, v)
                "web_search" -> {
                    if (v.isBlank()) return "error: value (search words) is empty"
                    val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, v)
                    if (!startOrFalse(context, i)) {
                        startOrFalse(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(v))))
                    }
                    "ok: opened search results for \"$v\". Read the answer on the new screen."
                }
                "open_url" -> {
                    val url = if (v.startsWith("http://") || v.startsWith("https://")) v else "https://$v"
                    val u = Uri.parse(url)
                    if (u.scheme !in setOf("http", "https") || u.host.isNullOrBlank()) return "error: not a web address"
                    if (!startOrFalse(context, Intent(Intent.ACTION_VIEW, u))) return "error: no app can open this address"
                    "ok: opened $url"
                }
                "app_info" -> {
                    val pkg = packageFor(context, v) ?: return "error: no app named '$v'"
                    val i = Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:$pkg"))
                    if (!startOrFalse(context, i)) return "error: app info screen is not available"
                    "ok: opened app info of $v"
                }
                "play_app" -> {
                    val pkg = if (Regex("^[a-zA-Z][\\w]*(\\.[\\w]+)+$").matches(v)) v else packageFor(context, v)
                    val uri = if (pkg != null) "market://details?id=$pkg" else "market://search?q=" + Uri.encode(v)
                    if (!startOrFalse(context, Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage("com.android.vending"))) {
                        return "error: Play Store is not available"
                    }
                    "ok: opened Play Store"
                }
                "sms" -> {
                    val m = Regex("^([+0-9()\\-\\s]{3,})\\s*[:：|、,]?\\s*(.*)$").find(v)
                    val num = m?.groupValues?.get(1)?.filter { it.isDigit() || it == '+' }.orEmpty()
                    val body = m?.groupValues?.get(2).orEmpty()
                    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num)))
                    if (body.isNotBlank()) i.putExtra("sms_body", body)
                    if (!startOrFalse(context, i)) return "error: no messaging app"
                    "ok: opened a new message${if (num.isNotEmpty()) " to $num" else ""}. Nothing was sent; the user must approve sending."
                }
                "email" -> {
                    val addr = v.filter { it.isLetterOrDigit() || it in "@._%+-" }
                    if (!startOrFalse(context, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$addr")))) return "error: no mail app"
                    "ok: opened a new email${if (addr.isNotEmpty()) " to $addr" else ""}. Nothing was sent."
                }
                else -> "error: unsupported shortcut"
            }
        } catch (t: Exception) {
            Log.w(TAG, "shortcut ${sc.id} failed: ${t.javaClass.simpleName} ${t.message}")
            "error: ${sc.id} failed (${t.javaClass.simpleName}). Use open_app instead."
        }
    }

    private fun fill(template: String, v: String): String = template
        .replace("{q}", Uri.encode(v))
        .replace("{num}", Uri.encode(v.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }))
        .replace("{now}", System.currentTimeMillis().toString())
        .replace("{text}", v)

    private fun start(context: Context, sc: Shortcut, v: String): String {
        val action = sc.action ?: return "error: shortcut has no action"
        if (!allowed(action)) return "error: shortcut not allowed"
        if (sc.uri != null && "{q}" in sc.uri && v.isBlank()) return "error: value is empty. Give ${sc.arg ?: "a value"}."
        val uri = sc.uri?.let { Uri.parse(fill(it, v)) }
        if (uri != null && uri.scheme !in SCHEMES) return "error: shortcut not allowed"
        fun build(a: String, withPackage: Boolean) = Intent(a).apply {
            if (uri != null) data = uri
            if (withPackage && sc.pkg != null) setPackage(sc.pkg)
            sc.extras.forEach { (k, t) -> putExtra(k, fill(t, v)) }
        }
        val ok = startOrFalse(context, build(action, true)) ||
            (sc.pkg != null && startOrFalse(context, build(action, false))) ||
            (sc.fallback != null && allowed(sc.fallback) && startOrFalse(context, Intent(sc.fallback)))
        return if (ok) "ok: opened ${sc.label}" else "error: ${sc.id} is not available on this phone. Use open_app instead."
    }

    private fun startOrFalse(context: Context, intent: Intent): Boolean = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    private fun global(context: Context, action: Int, done: String): String {
        val svc = context as? AccessibilityService ?: OperatorAccessibilityService.instance ?: return "error: accessibility service is off"
        return if (svc.performGlobalAction(action)) "ok: $done" else "error: could not do that"
    }

    private fun torch(context: Context, v: String): String {
        val on = !Regex("off|オフ|消|けし|消灯|止").containsMatchIn(v.lowercase())
        val cm = context.getSystemService(CameraManager::class.java) ?: return "error: no camera service"
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return "error: this phone has no flashlight"
        cm.setTorchMode(id, on)
        return "ok: flashlight turned ${if (on) "on" else "off"}. The goal may be done; call finish."
    }

    private fun volume(context: Context, v: String): String {
        val am = context.getSystemService(AudioManager::class.java) ?: return "error: no audio service"
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val digits = v.filter { it.isDigit() }.toIntOrNull()
        val pct = digits?.coerceIn(0, 100)
            ?: (if (Regex("ミュート|mute|消音|消して").containsMatchIn(v.lowercase())) 0 else null)
            ?: return "error: give the volume as 0-100"
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * pct + 50) / 100, AudioManager.FLAG_SHOW_UI)
        return "ok: media volume set to $pct%."
    }

    /** "7:00", "7時30分", "午後7時", "19時" -> hour and minute. */
    fun parseTime(v: String): Pair<Int, Int>? {
        val s = v.replace('：', ':').replace(Regex("[０-９]")) { (it.value[0] - '０').toString() }
        val pm = Regex("午後|pm|PM|夜").containsMatchIn(s)
        val am = Regex("午前|am|AM|朝").containsMatchIn(s)
        val m = Regex("(\\d{1,2})\\s*(?::|時)\\s*(\\d{1,2})?").find(s) ?: Regex("(\\d{1,2})").find(s) ?: return null
        var h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues.getOrNull(2)?.toIntOrNull() ?: if ("半" in s) 30 else 0
        if (pm && h < 12) h += 12
        if (am && h == 12) h = 0
        if (h !in 0..23 || min !in 0..59) return null
        return h to min
    }

    /** "5分", "90秒", "1時間30分", "300s", "5" (minutes) -> seconds. */
    fun parseDuration(v: String): Int? {
        val s = v.replace(Regex("[０-９]")) { (it.value[0] - '０').toString() }.lowercase()
        var total = 0
        var found = false
        Regex("(\\d+)\\s*(時間|h|hour)").find(s)?.let { total += it.groupValues[1].toInt() * 3600; found = true }
        Regex("(\\d+)\\s*(分|m(?!s)|min)").find(s)?.let { total += it.groupValues[1].toInt() * 60; found = true }
        Regex("(\\d+)\\s*(秒|s|sec)").find(s)?.let { total += it.groupValues[1].toInt(); found = true }
        if (!found) total = (Regex("\\d+").find(s)?.value?.toIntOrNull() ?: return null) * 60
        return total.takeIf { it in 1..86_400 }
    }

    private fun alarm(context: Context, v: String): String {
        val (h, m) = parseTime(v) ?: return "error: give the time like 7:00"
        val label = v.replace(Regex("[0-9０-９:：時分半午前後amp\\s]", RegexOption.IGNORE_CASE), "").trim()
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        if (label.length >= 2) i.putExtra(AlarmClock.EXTRA_MESSAGE, label)
        if (!startOrFalse(context, i)) return "error: no clock app"
        return "ok: alarm set for %d:%02d in the Clock app. The goal is done unless more was asked; call finish.".format(h, m)
    }

    private fun timer(context: Context, v: String): String {
        val sec = parseDuration(v) ?: return "error: give the length like 5分"
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, sec)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        if (!startOrFalse(context, i)) return "error: no clock app"
        val text = if (sec % 60 == 0) "${sec / 60} min" else "$sec s"
        return "ok: timer started for $text. The goal is done unless more was asked; call finish."
    }

    /** Package of the launchable app whose name matches [name]. */
    private fun packageFor(context: Context, name: String): String? {
        if (name.isBlank()) return null
        val pm = context.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        val q = name.trim().lowercase()
        return (apps.firstOrNull { it.first.lowercase() == q }
            ?: apps.firstOrNull { it.first.lowercase().contains(q) }
            ?: apps.firstOrNull { it.second == name.trim() })?.second
    }
}
