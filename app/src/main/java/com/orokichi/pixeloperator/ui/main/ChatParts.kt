@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orokichi.pixeloperator.R
import com.orokichi.pixeloperator.agent.ActionKind
import com.orokichi.pixeloperator.agent.AgentPhase
import com.orokichi.pixeloperator.agent.AgentUiState
import com.orokichi.pixeloperator.agent.Humanizer
import com.orokichi.pixeloperator.agent.PlanPhase
import com.orokichi.pixeloperator.agent.PlanUiState
import com.orokichi.pixeloperator.data.RunRecord
import com.orokichi.pixeloperator.data.RunStatus
import com.orokichi.pixeloperator.data.StepKind
import com.orokichi.pixeloperator.data.StepRecord
import com.orokichi.pixeloperator.ui.components.ActionBadge
import com.orokichi.pixeloperator.ui.components.ActionGroup
import com.orokichi.pixeloperator.ui.components.CollapsibleDetail
import com.orokichi.pixeloperator.ui.components.ErrorBanner
import com.orokichi.pixeloperator.ui.components.GroupAction
import com.orokichi.pixeloperator.ui.components.GroupStyle
import com.orokichi.pixeloperator.ui.components.PlanSegments
import com.orokichi.pixeloperator.ui.components.PlanStepRow
import com.orokichi.pixeloperator.ui.components.ReasoningBlock
import com.orokichi.pixeloperator.ui.components.StepState
import com.orokichi.pixeloperator.ui.components.rememberHaptics
import com.orokichi.pixeloperator.ui.theme.AppMotion
import com.orokichi.pixeloperator.ui.theme.JapaneseFamily

/** App icon in a circle: the avatar of Pixel Operator's messages. */
@Composable
fun AppAvatar(size: Dp = 32.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
            modifier = Modifier.requiredSize(size * 1.5f),
        )
    }
}

/** The user's instruction: right-aligned bubble. */
@Composable
fun UserBubble(text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(start = 48.dp), horizontalArrangement = Arrangement.End) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomEnd = 20.dp, bottomStart = 20.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.weight(1f, fill = false),
        ) {
            SelectionContainer {
                Text(
                    text, Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge, fontFamily = JapaneseFamily,
                )
            }
        }
    }
}

/** Left side of a Pixel Operator message: the avatar, or the loading indicator while Gemma works. */
@Composable
private fun AssistantLead(working: Boolean) {
    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = working,
            transitionSpec = {
                scaleIn(AppMotion.defaultSpatialSpec(), initialScale = 0.6f) togetherWith fadeOut(AppMotion.fastEffectsSpec())
            },
            label = "lead",
        ) { w ->
            if (w) LoadingIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.primary)
            else AppAvatar(32.dp)
        }
    }
}

@Composable
private fun AssistantFrame(working: Boolean, status: String, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        AssistantLead(working)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Pixel Operator", style = MaterialTheme.typography.labelLarge)
                if (status.isNotBlank()) {
                    Text(
                        "  ·  $status", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                    )
                }
            }
            content()
        }
    }
}

/**
 * Pixel Operator's reply to one instruction: plan, compact progress steps, then the final answer
 * with copy / 再試行 / 詳細. [live] is the agent state when this run is the one in progress.
 */
@Composable
fun AssistantTurn(
    run: RunRecord,
    live: AgentUiState?,
    onRetry: () -> Unit,
    onDetail: () -> Unit,
) {
    val active = live?.active == true
    val tools = run.steps.count { it.kind == StepKind.TOOL }
    val status = when {
        active -> live!!.phase.label
        else -> run.status.label + if (tools > 0) " · $tools 操作" else ""
    }
    AssistantFrame(working = active, status = status) {
        if (run.plan.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            PlanSummary(run, live)
        }
        val shown = run.steps.filter(::visibleStep)
        if (shown.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            StepsBlock(run.id, shown, running = active)
        }
        if (active && live != null) {
            Spacer(Modifier.height(8.dp))
            LiveBlock(live)
        } else {
            Spacer(Modifier.height(8.dp))
            ResultBlock(run, live)
            Spacer(Modifier.height(4.dp))
            ResultActions(run, onRetry, onDetail)
        }
    }
}

private fun visibleStep(s: StepRecord): Boolean = when (s.kind) {
    StepKind.TOOL, StepKind.ERROR, StepKind.CONFIRM, StepKind.MODEL -> true
    StepKind.PLAN -> s.title.startsWith("プランを変更")
    StepKind.INFO -> s.title != "モデル準備完了"
    else -> false
}

/** Approved plan of a run, collapsed to one line. */
@Composable
private fun PlanSummary(run: RunRecord, live: AgentUiState?) {
    var open by rememberSaveable(run.id + "plan") { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val plan = live?.plan?.takeIf { it.isNotEmpty() && live.active } ?: run.plan
    Column {
        DisclosureRow(Icons.Rounded.Checklist, "プラン · ${plan.size} ステップ", open) { open = !open }
        AnimatedVisibility(
            open,
            enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    plan.forEachIndexed { i, p ->
                        val state = when {
                            run.status == RunStatus.SUCCESS -> StepState.DONE
                            live != null && live.active && i < live.planIndex -> StepState.DONE
                            live != null && live.active && i == live.planIndex -> StepState.CURRENT
                            else -> StepState.PENDING
                        }
                        PlanStepRow(i, p, state)
                    }
                }
            }
        }
    }
}

/** Small tappable header with a chevron, used to fold the plan and the progress steps. */
@Composable
private fun DisclosureRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, open: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val turn by animateFloatAsState(if (open) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "chev")
    Surface(
        onClick = { haptics.toggle(!open); onClick() },
        shape = MaterialTheme.shapes.small,
        color = Color.Transparent,
    ) {
        Row(Modifier.heightIn(min = 36.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            Icon(
                Icons.Rounded.ExpandMore, if (open) "閉じる" else "開く", tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn },
            )
        }
    }
}

/**
 * Progress steps of the run: one compact row per action with a friendly Japanese label, errors in
 * the error color, Gemma's reasoning folded behind 「考えを表示」. Open while running, folded after.
 */
@Composable
private fun StepsBlock(runId: String, steps: List<StepRecord>, running: Boolean) {
    var open by rememberSaveable(runId + "steps") { mutableStateOf(running) }
    LaunchedEffect(running) { open = running }
    var thoughts by rememberSaveable(runId + "thoughts") { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val actions = steps.count { it.kind == StepKind.TOOL }
    val errors = steps.count { it.kind == StepKind.ERROR }
    val hasThoughts = steps.any { it.kind == StepKind.MODEL }
    val label = buildString {
        append(if (actions > 0) "操作 $actions 件" else "進行状況")
        if (errors > 0) append(" · エラー $errors 件")
    }
    Column {
        DisclosureRow(Icons.Rounded.TouchApp, label, open) { open = !open }
        AnimatedVisibility(
            open,
            enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.forEach { s ->
                        if (s.kind == StepKind.MODEL) {
                            if (thoughts) ThoughtRow(Humanizer.reasoning(s.detail, 600))
                        } else StepRow(s)
                    }
                    if (hasThoughts) {
                        TextButton(
                            onClick = { thoughts = !thoughts },
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
                        ) {
                            Icon(Icons.Rounded.Psychology, null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(if (thoughts) "考えを隠す" else "考えを表示")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThoughtRow(text: String) {
    if (text.isBlank()) return
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Psychology, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text, style = MaterialTheme.typography.bodySmall, fontFamily = JapaneseFamily,
            color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(top = 3.dp),
        )
    }
}

@Composable
private fun StepRow(s: StepRecord) {
    val scheme = MaterialTheme.colorScheme
    val kind = when (s.kind) {
        StepKind.TOOL -> ActionKind.of(s.action) ?: Humanizer.legacy(s.title, s.detail)?.kind ?: ActionKind.TAP
        StepKind.ERROR -> ActionKind.ERROR
        StepKind.CONFIRM -> ActionKind.CONFIRM
        StepKind.PLAN -> ActionKind.PLAN
        else -> ActionKind.INFO
    }
    val title = if (s.kind == StepKind.TOOL && ActionKind.of(s.action) == null) {
        Humanizer.legacy(s.title, s.detail)?.text ?: "操作を実行"
    } else s.title
    Row(verticalAlignment = Alignment.Top) {
        ActionBadge(kind, 24.dp, title)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(top = 2.dp)) {
            Text(
                title, style = MaterialTheme.typography.bodyMedium, fontFamily = JapaneseFamily,
                color = if (kind == ActionKind.ERROR) scheme.error else scheme.onSurface,
            )
            if (s.kind == StepKind.ERROR && s.detail.isNotBlank()) CollapsibleDetail(s.detail)
        }
    }
}

/** While the run is going: what Gemma is doing now, its current thought, progress and errors. */
@Composable
private fun LiveBlock(s: AgentUiState) {
    val scheme = MaterialTheme.colorScheme
    Column {
        AnimatedVisibility(
            s.error != null,
            enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            val e = s.error
            if (e != null) ErrorBanner(e.message, e.recovery.label, e.detail, Modifier.padding(bottom = 8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ActionBadge(
                if (s.phase == AgentPhase.CONFIRM) ActionKind.CONFIRM else s.action?.kind ?: ActionKind.THINK,
                28.dp, s.action?.text.orEmpty(),
            )
            Spacer(Modifier.width(10.dp))
            AnimatedContent(
                targetState = if (s.phase == AgentPhase.CONFIRM) "確認待ち: " + s.confirmText.orEmpty() else s.action?.text ?: s.phase.label,
                transitionSpec = {
                    (slideInVertically(AppMotion.defaultSpatialSpec()) { it / 2 } + fadeIn(AppMotion.defaultEffectsSpec())) togetherWith
                        (slideOutVertically(AppMotion.defaultSpatialSpec()) { -it / 2 } + fadeOut(AppMotion.fastEffectsSpec()))
                },
                label = "act",
                modifier = Modifier.weight(1f),
            ) { t ->
                Text(t, style = MaterialTheme.typography.titleSmall, fontFamily = JapaneseFamily)
            }
        }
        if (s.reasoning.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            ReasoningBlock(s.reasoning)
        }
        Spacer(Modifier.height(10.dp))
        if (s.plan.isNotEmpty()) {
            val current = s.planIndex.coerceIn(0, s.plan.lastIndex)
            PlanSegments(s.plan.size, current, finished = false, error = s.error != null)
            Spacer(Modifier.height(4.dp))
            Text(
                "ステップ ${current + 1} / ${s.plan.size}: ${s.plan[current]}",
                style = MaterialTheme.typography.bodySmall, fontFamily = JapaneseFamily, color = scheme.onSurfaceVariant,
            )
            s.planNote?.let {
                Text("プランを変更: $it", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        } else {
            val animated by animateFloatAsState(s.progress, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "prog")
            LinearWavyProgressIndicator(
                progress = { animated.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = if (s.error != null) scheme.error else scheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (s.step > 0) "操作 ${s.step} / 上限 ${s.maxSteps}" + if (s.backend.isNotBlank()) " · ${s.backend}" else ""
                else s.phase.label,
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
        }
    }
}

/** The final message: the answer the user asked for first, then what was done. */
@Composable
private fun ResultBlock(run: RunRecord, live: AgentUiState?) {
    val scheme = MaterialTheme.colorScheme
    when (run.status) {
        RunStatus.SUCCESS -> {
            val answer = run.answer
            val summary = Humanizer.plain(run.summary, 600)
            SelectionContainer {
                Column {
                    if (answer.isNotBlank()) {
                        Text(answer, style = MaterialTheme.typography.bodyLarge, fontFamily = JapaneseFamily)
                        if (summary.isNotBlank() && summary != answer) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                summary, style = MaterialTheme.typography.bodyMedium, fontFamily = JapaneseFamily,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(summary.ifBlank { "完了しました。" }, style = MaterialTheme.typography.bodyLarge, fontFamily = JapaneseFamily)
                    }
                }
            }
        }
        RunStatus.FAILED, RunStatus.LIMIT -> {
            val err = live?.error?.takeIf { live.runId == run.id }
            val detail = err?.detail ?: run.steps.lastOrNull { it.kind == StepKind.ERROR }?.detail.orEmpty()
            ErrorBanner(
                err?.message ?: run.summary.trimEnd('。').ifBlank { "エラーが発生しました" },
                "停止しました", detail,
            )
        }
        RunStatus.STOPPED -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.StopCircle, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    Humanizer.plain(run.summary).ifBlank { "停止しました。" },
                    style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant,
                )
            }
        }
        RunStatus.RUNNING -> {
            Text("実行中です。", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ResultActions(run: RunRecord, onRetry: () -> Unit, onDetail: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val copyText = listOf(run.answer, Humanizer.plain(run.summary, 600)).filter { it.isNotBlank() }.distinct().joinToString("\n\n")
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (copyText.isNotBlank()) {
            IconButton(
                onClick = { haptics.click(); copy(context, copyText) },
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.Rounded.ContentCopy, "コピー", modifier = Modifier.size(20.dp)) }
        }
        TextButton(
            onClick = { haptics.confirm(); onRetry() },
            shapes = ButtonDefaults.shapes(),
            contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
        ) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("再試行")
        }
        TextButton(
            onClick = { haptics.click(); onDetail() },
            shapes = ButtonDefaults.shapes(),
            contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ListAlt, null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("詳細")
        }
    }
}

private fun copy(context: Context, text: String) {
    runCatching {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Pixel Operator", text))
    }
}

/** A plan waiting for approval, shown inline as Pixel Operator's message with 承諾 / 修正 / キャンセル. */
@Composable
fun PlanMessage(
    state: PlanUiState,
    onAccept: () -> Unit,
    onRevise: (String) -> Unit,
    onCancel: () -> Unit,
    onRunWithoutPlan: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    var editing by rememberSaveable { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.phase) { if (state.phase == PlanPhase.READY) haptics.confirm() }
    val status = when (state.phase) {
        PlanPhase.GENERATING -> "プランを作成中"
        PlanPhase.ERROR -> "プランを作成できませんでした"
        else -> "プランの提案"
    }
    AssistantFrame(working = state.phase == PlanPhase.GENERATING, status = status) {
        Spacer(Modifier.height(4.dp))
        when (state.phase) {
            PlanPhase.GENERATING -> {
                if (state.feedback.isNotBlank()) {
                    Text(
                        "修正: ${state.feedback}",
                        style = MaterialTheme.typography.bodySmall, fontFamily = JapaneseFamily, color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    state.stream.ifBlank { "Gemma が手順を組み立てています" },
                    style = MaterialTheme.typography.bodyMedium, fontFamily = JapaneseFamily, color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth(), color = scheme.tertiary)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) { Text("キャンセル") }
            }
            PlanPhase.ERROR -> {
                Text(state.error.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = scheme.error)
                Spacer(Modifier.height(12.dp))
                Text(
                    "もう一度作るか、プランなしでそのまま実行できます。",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                ActionGroup(
                    listOf(
                        GroupAction("キャンセル", onCancel, null, GroupStyle.TEXT),
                        GroupAction("プランなしで実行", onRunWithoutPlan, null, GroupStyle.OUTLINED, weight = 1.4f),
                        GroupAction("再試行", { onRevise("") }, Icons.Rounded.Refresh, GroupStyle.FILLED),
                    ),
                )
            }
            else -> {
                Text(
                    state.title.ifBlank { state.goal }, style = MaterialTheme.typography.titleMedium, fontFamily = JapaneseFamily,
                )
                Text(
                    "この手順で進めてよいですか？", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        state.steps.forEachIndexed { i, s -> PlanStepRow(i, s) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                state.note?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    "画面が想定と違うときは、実行中に Gemma が手順を調整します。",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
                AnimatedVisibility(
                    editing,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = feedback, onValueChange = { feedback = it },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small,
                            label = { Text("どう直しますか？") },
                            placeholder = { Text("例: Chrome ではなく Google アプリで") },
                            maxLines = 4,
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledIconButton(
                            onClick = { haptics.confirm(); val f = feedback.trim(); feedback = ""; editing = false; onRevise(f) },
                            enabled = feedback.isNotBlank(),
                            shapes = IconButtonDefaults.shapes(),
                        ) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "送信") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                ActionGroup(
                    listOf(
                        GroupAction("キャンセル", onCancel, null, GroupStyle.TEXT),
                        GroupAction("修正", { editing = !editing }, Icons.Rounded.Edit, GroupStyle.TONAL),
                        GroupAction("承諾", onAccept, Icons.Rounded.Check, GroupStyle.FILLED),
                    ),
                )
            }
        }
    }
}
