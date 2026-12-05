@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.components

import com.orokichi.pixeloperator.ui.theme.AppMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.graphicsLayer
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
    MorphingShape(kind.shape(), size, bg, modifier) {
        AnimatedContent(
            targetState = kind.icon(text),
            transitionSpec = {
                (scaleIn(AppMotion.fastSpatialSpec(), initialScale = 0.4f) + fadeIn(AppMotion.fastEffectsSpec())) togetherWith
                    fadeOut(AppMotion.fastEffectsSpec())
            },
            label = "badgeIcon",
        ) { icon -> Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.48f)) }
    }
}

/** Reasoning text: two lines collapsed, expands on tap with a spatial spring. */
@Composable
fun ReasoningBlock(text: String, modifier: Modifier = Modifier, initiallyExpanded: Boolean = false, onColor: Color? = null) {
    var expanded by rememberSaveable(text.hashCode()) { mutableStateOf(initiallyExpanded) }
    val scheme = MaterialTheme.colorScheme
    val tint = onColor ?: scheme.onSurfaceVariant
    val haptics = rememberHaptics()
    Surface(
        onClick = { expanded = !expanded; haptics.toggle(expanded) },
        shape = MaterialTheme.shapes.large,
        color = if (onColor != null) onColor.copy(alpha = 0.08f) else scheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Rounded.Psychology, null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("考え", style = MaterialTheme.typography.labelMediumEmphasized, color = tint)
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = JapaneseFamily,
                    color = tint,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val turn by animateFloatAsState(if (expanded) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "chev")
            Icon(
                Icons.Rounded.ExpandMore, if (expanded) "閉じる" else "開く", tint = tint,
                modifier = Modifier.graphicsLayer { rotationZ = turn },
            )
        }
    }
}

/** Error banner (v1.1.1): friendly message + what happens next, technical details collapsed. */
@Composable
fun ErrorBanner(message: String, recovery: String, detail: String, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(message.hashCode() + detail.hashCode()) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.largeIncreased, color = scheme.errorContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapeBadge(MaterialShapes.Slanted, 40.dp, scheme.error) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = scheme.onError, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("エラー · $recovery", style = MaterialTheme.typography.labelMediumEmphasized, color = scheme.onErrorContainer.copy(alpha = 0.85f))
                    Text(message, style = MaterialTheme.typography.titleSmallEmphasized, fontFamily = JapaneseFamily, color = scheme.onErrorContainer)
                }
                if (detail.isNotBlank()) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        colors = ButtonDefaults.textButtonColors(contentColor = scheme.onErrorContainer),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("詳細")
                        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                    }
                }
            }
            if (expanded && detail.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(shape = MaterialTheme.shapes.medium, color = scheme.onErrorContainer.copy(alpha = 0.08f)) {
                    Text(
                        detail, Modifier.padding(10.dp).fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall, color = scheme.onErrorContainer.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

/** Technical detail line that stays collapsed until tapped (history log). */
@Composable
fun CollapsibleDetail(detail: String, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(detail.hashCode()) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Column(modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
        Surface(onClick = { expanded = !expanded }, shape = MaterialTheme.shapes.small, color = Color.Transparent) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Text(if (expanded) "詳細を閉じる" else "詳細を表示", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
        if (expanded) Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

/**
 * Segmented plan progress: one pill per plan step. Done = primary, current = tertiary and wider
 * (springs open), pending = track. Height and width animate with the spatial spring.
 */
@Composable
fun PlanSegments(count: Int, current: Int, finished: Boolean, modifier: Modifier = Modifier, error: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val isCurrent = i == current && !finished
            val color by animateColorAsState(
                when {
                    finished || i < current -> scheme.primary
                    isCurrent && error -> scheme.error
                    isCurrent -> scheme.tertiary
                    else -> scheme.secondaryContainer
                },
                MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "seg",
            )
            val weight by animateFloatAsState(if (isCurrent) 2.2f else 1f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "w")
            val h by animateDpAsState(if (isCurrent) 14.dp else 8.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "h")
            Box(
                Modifier.weight(weight).height(h)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}

private val stepShapes = listOf(
    MaterialShapes.Cookie4Sided, MaterialShapes.Cookie6Sided, MaterialShapes.Clover4Leaf,
    MaterialShapes.Sunny, MaterialShapes.Pentagon, MaterialShapes.Gem, MaterialShapes.Arch,
)

fun stepShape(index: Int) = stepShapes[index.mod(stepShapes.size)]

/** Numbered plan step row used by the plan sheet, the run card and the run detail. */
@Composable
fun PlanStepRow(index: Int, text: String, state: StepState = StepState.PENDING, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (state) {
        StepState.DONE -> scheme.primary to scheme.onPrimary
        StepState.CURRENT -> scheme.tertiary to scheme.onTertiary
        StepState.PENDING -> scheme.secondaryContainer to scheme.onSecondaryContainer
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        MorphingShape(if (state == StepState.DONE) MaterialShapes.Sunny else stepShape(index), 36.dp, bg) {
            if (state == StepState.DONE) Icon(Icons.Rounded.Check, null, tint = fg, modifier = Modifier.size(18.dp))
            else Text("${index + 1}", style = MaterialTheme.typography.labelLargeEmphasized, color = fg)
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text,
            style = if (state == StepState.CURRENT) MaterialTheme.typography.titleSmallEmphasized else MaterialTheme.typography.bodyLarge,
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
    Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(MaterialShapes.Clover4Leaf, 40.dp, scheme.secondaryContainer) {
                Icon(Icons.Rounded.Lock, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("すべて端末内で処理", style = MaterialTheme.typography.titleSmallEmphasized)
                Text(
                    "パスワードなどの機密情報も扱えます。画面の内容や入力した情報が端末の外に送られることはありません。",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Section header: emphasized label in primary, generous top spacing (content grouping). */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 8.dp, top = 24.dp, bottom = 10.dp),
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
    )
}
