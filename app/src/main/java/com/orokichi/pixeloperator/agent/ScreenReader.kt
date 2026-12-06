package com.orokichi.pixeloperator.agent

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

data class ScreenNode(
    val id: Int,
    val node: AccessibilityNodeInfo,
    val bounds: Rect,
    val label: String,
    val isPassword: Boolean,
    val isEditable: Boolean,
    /** View id resource name, used to find the same element again after the screen changed. */
    val viewId: String? = null,
    val className: String = "",
)

class ScreenSnapshot(
    val packageName: String,
    val text: String,
    val nodes: Map<Int, ScreenNode>,
) {
    companion object {
        val EMPTY = ScreenSnapshot("", "(画面を読み取れませんでした。少し待ってから read_screen を呼んでください)", emptyMap())
    }
}

/**
 * Turns the accessibility tree of the active window into a compact, numbered list the model can
 * reference by id. Everything stays on the device, so password fields are listed like any other
 * field (their text is usually already masked by the system).
 */
object ScreenReader {
    private const val MAX_NODES = 110
    private const val MAX_CHARS = 5_000
    private const val MAX_LABEL = 60

    /** Slim dump for 高速化モード: fewer nodes, shorter labels, no indentation, few plain texts. */
    private const val SLIM_NODES = 60
    private const val SLIM_CHARS = 2_400
    private const val SLIM_LABEL = 36
    private const val SLIM_TEXTS = 18

    fun capture(service: OperatorAccessibilityService, slim: Boolean = false): ScreenSnapshot {
        val maxNodes = if (slim) SLIM_NODES else MAX_NODES
        val maxChars = if (slim) SLIM_CHARS else MAX_CHARS
        val maxLabel = if (slim) SLIM_LABEL else MAX_LABEL
        var plainTexts = 0
        val root = service.appRoot() ?: return ScreenSnapshot.EMPTY
        val pkg = root.packageName?.toString() ?: "?"
        val nodes = LinkedHashMap<Int, ScreenNode>()
        val lines = StringBuilder()
        lines.append("app: ").append(pkg).append('\n')
        var nextId = 1

        fun visit(n: AccessibilityNodeInfo, depth: Int) {
            if (nodes.size >= maxNodes || lines.length >= maxChars) return
            if (!n.isVisibleToUser) return
            val password = n.isPassword
            // An empty field may report its hint as text; show it as a hint instead.
            val text = if (n.isShowingHintText) "" else n.text?.toString()?.trim().orEmpty()
            val desc = n.contentDescription?.toString()?.trim().orEmpty()
            val hint = n.hintText?.toString()?.trim().orEmpty()
                .ifEmpty { if (n.isShowingHintText) n.text?.toString()?.trim().orEmpty() else "" }
            val interactive = n.isClickable || n.isLongClickable || n.isEditable || n.isScrollable || n.isCheckable
            val hasContent = text.isNotEmpty() || desc.isNotEmpty()

            // Slim: every interactive element, but only a few plain texts (still enough to read an answer).
            val listed = interactive || (hasContent && (!slim || plainTexts++ < SLIM_TEXTS))
            if (listed) {
                val id = nextId++
                val r = Rect().also { n.getBoundsInScreen(it) }
                val label = when {
                    text.isNotEmpty() -> text
                    desc.isNotEmpty() -> desc
                    hint.isNotEmpty() -> "hint:$hint"
                    else -> ""
                }.replace('\n', ' ').take(maxLabel)
                nodes[id] = ScreenNode(id, n, r, label, password, n.isEditable, n.viewIdResourceName, n.className?.toString().orEmpty())

                val flags = buildList {
                    if (n.isClickable) add("tap")
                    if (n.isLongClickable) add("long")
                    if (n.isEditable) add("input")
                    if (n.isEditable && n.isFocused) add("focused")
                    if (n.isScrollable) add("scroll")
                    if (n.isCheckable) add(if (n.isChecked) "on" else "off")
                    if (!n.isEnabled) add("disabled")
                    if (n.isSelected) add("selected")
                }
                if (!slim) lines.append("  ".repeat(depth.coerceAtMost(6)))
                    .append('[').append(id).append("] ")
                    .append(typeOf(n))
                if (label.isNotEmpty()) lines.append(" \"").append(label).append('"')
                if (password) lines.append(" (password)")
                if (n.isEditable && hint.isNotEmpty() && !label.startsWith("hint:")) {
                    lines.append(" (hint: ").append(hint.take(30)).append(')')
                }
                if (!slim && desc.isNotEmpty() && text.isNotEmpty() && desc != text) {
                    lines.append(" (").append(desc.take(40)).append(')')
                }
                if (flags.isNotEmpty()) lines.append(" {").append(flags.joinToString(",")).append('}')
                lines.append('\n')
            }
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                visit(c, depth + if (listed) 1 else 0)
            }
        }

        visit(root, 0)
        if (nodes.size >= maxNodes || lines.length >= maxChars) {
            lines.append("(画面の一部のみ表示。必要なら scroll してください)\n")
        }
        return ScreenSnapshot(pkg, lines.toString(), nodes)
    }

    private fun typeOf(n: AccessibilityNodeInfo): String {
        val cls = n.className?.toString()?.substringAfterLast('.') ?: "View"
        return when {
            n.isEditable || cls.contains("EditText") -> "Input"
            cls.contains("Switch") -> "Switch"
            cls.contains("CheckBox") -> "Checkbox"
            cls.contains("RadioButton") -> "Radio"
            cls.contains("Button") -> "Button"
            cls.contains("Image") -> if (n.isClickable) "IconButton" else "Image"
            cls.contains("RecyclerView") || cls.contains("ListView") || cls.contains("ScrollView") -> "List"
            cls.contains("TextView") -> if (n.isClickable) "Item" else "Text"
            n.isClickable -> "Item"
            else -> "View"
        }
    }
}
