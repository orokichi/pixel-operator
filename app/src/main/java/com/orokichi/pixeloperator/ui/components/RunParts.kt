@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.orokichi.pixeloperator.agent.ActionKind
import com.orokichi.pixeloperator.ui.theme.JapaneseFamily

fun ActionKind.icon(text: String = ""): ImageVector = when (this) {
    ActionKind.SCREEN -> Icons.Rounded.Visibility
    ActionKind.THINK -> Icons.Rounded.Psychology
    ActionKind.TAP -> Icons.Rounded.TouchApp
    ActionKind.LONG_PRESS -> Icons.Rounded.PanTool
    ActionKind.TYPE -> Icons.Rounded.Keyboard
    ActionKind.ENTER -> Icons.AutoMirrored.Rounded.KeyboardReturn
    ActionKind.SCROLL -> if (text.startsWith("左") || text.startsWith("右")) Icons.Rounded.Swipe else Icons.Rounded.SwipeVertical
    ActionKind.BACK -> Icons.AutoMirrored.Rounded.ArrowBack
    ActionKind.HOME -> Icons.Rounded.Home
    ActionKind.RECENTS -> Icons.Rounded.Layers
    ActionKind.NOTIFICATIONS -> Icons.Rounded.Notifications
    ActionKind.OPEN_APP -> Icons.Rounded.Apps
    ActionKind.WAIT -> Icons.Rounded.HourglassTop
    ActionKind.FINISH -> Icons.Rounded.CheckCircle
    ActionKind.PLAN -> Icons.Rounded.Checklist
    ActionKind.CHECK -> Icons.Rounded.TaskAlt
    ActionKind.CONFIRM -> Icons.Rounded.VerifiedUser
    ActionKind.INFO -> Icons.Rounded.Info
    ActionKind.ERROR -> Icons.Rounded.ErrorOutline
}

/** Each action family gets its own Material shape so the log reads at a glance. */
fun ActionKind.shape(): RoundedPolygon = when (this) {
    ActionKind.TAP, ActionKind.LONG_PRESS -> MaterialShapes.Cookie4Sided
    ActionKind.TYPE, ActionKind.ENTER -> MaterialShapes.Pill
    ActionKind.SCROLL -> MaterialShapes.Oval
    ActionKind.BACK, ActionKind.HOME, ActionKind.RECENTS, ActionKind.NOTIFICATIONS -> MaterialShapes.Square
    ActionKind.OPEN_APP -> MaterialShapes.Cookie6Sided
    ActionKind.WAIT -> MaterialShapes.Ghostish
    ActionKind.FINISH, ActionKind.CHECK -> MaterialShapes.Sunny
    ActionKind.PLAN -> MaterialShapes.Clover4Leaf
    ActionKind.THINK, ActionKind.SCREEN -> MaterialShapes.Cookie9Sided
    ActionKind.CONFIRM -> MaterialShapes.Gem
    ActionKind.INFO -> MaterialShapes.Circle
    ActionKind.ERROR -> MaterialShapes.Slanted
}

@Composable
fun ActionKind.container(): Pair<Color, Color> {
    val s = MaterialTheme.colorScheme
    return when (this) {
        ActionKind.TAP, ActionKind.LONG_PRESS, ActionKind.OPEN_APP -> s.primaryContainer to s.onPrimaryContainer
        ActionKind.TYPE, ActionKind.ENTER -> s.tertiaryContainer to s.onTertiaryContainer
        ActionKind.SCROLL, ActionKind.BACK, ActionKind.HOME, ActionKind.RECENTS, ActionKind.NOTIFICATIONS, ActionKind.WAIT ->
            s.secondaryContainer to s.onSecondaryContainer
        ActionKind.FINISH, ActionKind.CHECK -> s.primary to s.onPrimary
        ActionKind.PLAN -> s.tertiary to s.onTertiary
        ActionKind.CONFIRM -> s.secondary to s.onSecondary
        ActionKind.ERROR -> s.errorContainer to s.onErrorContainer
        else -> s.surfaceContainerHighest to s.onSurfaceVariant
    }
}

@Composable
fun ActionBadge(kind: ActionKind, size: Dp, text: String = "", modifier: Modifier = Modifier) {
    val (bg, fg) = kind.container()
    val animated by animateColorAsState(bg, label = "badge")
    ShapeBadge(kind.shape(), size, animated, modifier) {
        Icon(kind.icon(text), null, tint = fg, modifier = Modifier.size(size * 0.5f))
    }
}

/** Reasoning text that is two lines when collapsed and expands on tap. */
@Composable
fun ReasoningBlock(text: String, modifier: Modifier = Modifier, initiallyExpanded: Boolean = false, onColor: Color? = null) {
    var expanded by rememberSaveable(text.hashCode()) { mutableStateOf(initiallyExpanded) }
    val scheme = MaterialTheme.colorScheme
    val tint = onColor ?: scheme.onSurfaceVariant
    Surface(
        onClick = { expanded = !expanded },
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerHighest.copy(alpha = if (onColor != null) 0.35f else 1f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp).animateContentSize(), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.Psychology, null, tint = tint, modifier = Modifier.size(18.dp).padding(top = 1.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = JapaneseFamily,
                color = tint,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (expanded) "閉じる" else "開く", tint = tint)
        }
    }
}

/** Error banner: friendly message + what happens next, with technical details collapsed. */
@Composable
fun ErrorBanner(message: String, recovery: String, detail: String, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(message.hashCode() + detail.hashCode()) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = scheme.errorContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = scheme.onErrorContainer, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("エラー · $recovery", style = MaterialTheme.typography.labelMedium, color = scheme.onErrorContainer.copy(alpha = 0.8f))
                    Text(message, style = MaterialTheme.typography.titleSmall, fontFamily = JapaneseFamily, color = scheme.onErrorContainer)
                }
                if (detail.isNotBlank()) {
                    Surface(onClick = { expanded = !expanded }, shape = MaterialTheme.shapes.small, color = Color.Transparent) {
                        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("詳細", style = MaterialTheme.typography.labelMedium, color = scheme.onErrorContainer)
                            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = scheme.onErrorContainer)
                        }
                    }
                }
            }
            if (expanded && detail.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onErrorContainer.copy(alpha = 0.8f))
            }
        }
    }
}

/** Technical detail line that stays collapsed until tapped (used in the history log). */
@Composable
fun CollapsibleDetail(detail: String, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(detail.hashCode()) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Column(modifier.animateContentSize()) {
        Surface(onClick = { expanded = !expanded }, shape = MaterialTheme.shapes.small, color = Color.Transparent) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (expanded) "詳細を閉じる" else "詳細を表示", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
        if (expanded) Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

/** Segmented progress: one rounded segment per plan step; the current one is emphasized. */
@Composable
fun PlanSegments(count: Int, current: Int, finished: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(count) { i ->
            val color by animateColorAsState(
                when {
                    finished || i < current -> scheme.primary
                    i == current -> scheme.tertiary
                    else -> scheme.surfaceContainerHighest
                },
                label = "seg",
            )
            Box(
                Modifier.weight(if (i == current && !finished) 1.6f else 1f).height(if (i == current && !finished) 10.dp else 6.dp)
                    .align(Alignment.CenterVertically)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}

/** Numbered plan step row used by the plan sheet and the run card. */
@Composable
fun PlanStepRow(index: Int, text: String, state: StepState = StepState.PENDING) {
    val scheme = MaterialTheme.colorScheme
    val shapes = listOf(MaterialShapes.Cookie4Sided, MaterialShapes.Cookie6Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Pentagon)
    val (bg, fg) = when (state) {
        StepState.DONE -> scheme.primary to scheme.onPrimary
        StepState.CURRENT -> scheme.tertiary to scheme.onTertiary
        StepState.PENDING -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        ShapeBadge(shapes[index % shapes.size], 36.dp, bg) {
            Text("${index + 1}", style = MaterialTheme.typography.labelLarge, color = fg)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text, style = if (state == StepState.CURRENT) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge,
            fontFamily = JapaneseFamily,
            color = if (state == StepState.DONE) scheme.onSurfaceVariant else scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

enum class StepState { DONE, CURRENT, PENDING }

/** "Everything stays on this device" note. */
@Composable
fun PrivacyNote(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = scheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(MaterialShapes.Clover4Leaf, 36.dp, scheme.secondaryContainer) {
                Icon(Icons.Rounded.Lock, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("すべて端末内で処理", style = MaterialTheme.typography.titleSmall)
                Text(
                    "パスワードなどの機密情報も扱えます。画面の内容や入力した情報が端末の外に送られることはありません。",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
