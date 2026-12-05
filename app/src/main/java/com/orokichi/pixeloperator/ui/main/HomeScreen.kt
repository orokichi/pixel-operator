@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.agent.ActionKind
import com.orokichi.pixeloperator.agent.AgentController
import com.orokichi.pixeloperator.agent.AgentPhase
import com.orokichi.pixeloperator.agent.AgentService
import com.orokichi.pixeloperator.agent.AgentUiState
import com.orokichi.pixeloperator.agent.PlanPhase
import com.orokichi.pixeloperator.agent.PlanUiState
import com.orokichi.pixeloperator.model.ModelSpec
import com.orokichi.pixeloperator.ui.Permissions
import com.orokichi.pixeloperator.ui.components.ActionBadge
import com.orokichi.pixeloperator.ui.components.ErrorBanner
import com.orokichi.pixeloperator.ui.components.MorphingBlob
import com.orokichi.pixeloperator.ui.components.PlanSegments
import com.orokichi.pixeloperator.ui.components.PlanStepRow
import com.orokichi.pixeloperator.ui.components.PrivacyNote
import com.orokichi.pixeloperator.ui.components.ReasoningBlock
import com.orokichi.pixeloperator.ui.components.ShapeBadge
import com.orokichi.pixeloperator.ui.components.StepState
import com.orokichi.pixeloperator.ui.theme.JapaneseFamily

private val suggestions = listOf(
    "設定を開いてダークモードをオンにして",
    "Chrome で明日の天気を調べて",
    "時計アプリで 7:00 のアラームを追加して",
    "カレンダーで今日の予定を確認して",
    "YouTube で lo-fi を検索して",
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(onOpenRun: (String) -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PixelOperatorApp
    val agent by AgentController.state.collectAsState()
    val planState by AgentController.plan.collectAsState()
    val runs by app.history.runs.collectAsState()
    val settings by app.settings.flow.collectAsState(initial = null)
    val rev by app.models.revision.collectAsState()
    val scope = rememberCoroutineScope()
    var goal by rememberSaveable { mutableStateOf("") }
    var planMode by rememberSaveable { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    val spec = settings?.model ?: ModelSpec.E2B
    val modelReady = rev >= 0 && app.models.isDownloaded(spec)
    val permsReady = remember(tick) { Permissions.allGranted(context) }
    val ready = modelReady && permsReady
    val scheme = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pixel Operator", style = MaterialTheme.typography.displaySmall)
                Text(
                    "${spec.title} · オフライン",
                    style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
                )
            }
            MorphingBlob(56.dp, scheme.primaryContainer, from = MaterialShapes.Cookie7Sided, to = MaterialShapes.Clover4Leaf, periodMs = 4000)
        }
        Spacer(Modifier.height(20.dp))

        AnimatedVisibility(!ready, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = scheme.errorContainer),
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = scheme.onErrorContainer)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                !modelReady -> "${spec.title} がまだダウンロードされていません"
                                else -> "必要な権限が足りません"
                            },
                            style = MaterialTheme.typography.titleSmall, color = scheme.onErrorContainer,
                        )
                        Text("設定から準備できます。", style = MaterialTheme.typography.bodySmall, color = scheme.onErrorContainer)
                    }
                    FilledTonalButton(onClick = onOpenSettings, shapes = ButtonDefaults.shapes()) { Text("設定") }
                }
            }
        }

        AnimatedContent(
            targetState = agent.active || agent.phase in setOf(AgentPhase.FINISHED, AgentPhase.FAILED, AgentPhase.STOPPED),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "live",
        ) { showLive ->
            if (showLive) {
                LiveRunCard(
                    onStop = { AgentService.stop(context) },
                    onRetry = { AgentService.retry(context) },
                    onOpen = { agent.runId?.let(onOpenRun) },
                    onDismiss = { AgentController.reset() },
                )
            } else {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text("何をしますか？", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = goal, onValueChange = { goal = it },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3, maxLines = 6,
                            shape = MaterialTheme.shapes.large,
                            placeholder = { Text("例: 設定を開いて Wi-Fi をオフにして") },
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            suggestions.forEach { s ->
                                SuggestionChip(onClick = { goal = s }, label = { Text(s) }, shape = MaterialTheme.shapes.medium)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ToggleButton(
                                checked = planMode,
                                onCheckedChange = { planMode = it },
                                modifier = Modifier.height(64.dp),
                            ) {
                                Icon(Icons.Rounded.Checklist, null)
                                Spacer(Modifier.width(6.dp))
                                Text("プラン", style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.width(10.dp))
                            Button(
                                onClick = {
                                    val g = goal.trim()
                                    if (planMode) AgentController.proposePlan(context, g, null, scope)
                                    else AgentService.start(context, g)
                                },
                                enabled = ready && goal.isNotBlank() && planState.phase == PlanPhase.IDLE,
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.weight(1f).height(64.dp),
                            ) {
                                Icon(if (planMode) Icons.Rounded.Checklist else Icons.Rounded.PlayArrow, null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (planMode) "プランを作成" else "実行する", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        AnimatedVisibility(planMode) {
                            Text(
                                "Gemma が先に手順を提案します。承諾するとその手順に沿って操作します。",
                                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        PrivacyNote()

        if (runs.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            Text("最近の実行", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            runs.take(3).forEach { r ->
                RunRow(r, onClick = { onOpenRun(r.id) })
                Spacer(Modifier.height(10.dp))
            }
        }
        Spacer(Modifier.height(120.dp))
    }

    if (planState.phase != PlanPhase.IDLE) {
        PlanSheet(
            state = planState,
            onAccept = {
                val p = AgentController.takePlan()
                AgentService.start(context, p.goal, p.title, p.steps)
            },
            onRevise = { feedback -> AgentController.proposePlan(context, planState.goal, feedback, scope) },
            onCancel = { AgentController.cancelPlan() },
        )
    }

    agent.confirmText?.let { text ->
        AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Rounded.VerifiedUser, null) },
            title = { Text("操作の確認") },
            text = { Text(text, fontFamily = JapaneseFamily) },
            confirmButton = {
                Button(onClick = { AgentController.answerConfirm(true) }, shapes = ButtonDefaults.shapes()) { Text("許可") }
            },
            dismissButton = {
                OutlinedButton(onClick = { AgentController.answerConfirm(false) }, shapes = ButtonDefaults.shapes()) { Text("拒否") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlanSheet(
    state: PlanUiState,
    onAccept: () -> Unit,
    onRevise: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    var editing by rememberSaveable { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onCancel, sheetState = sheetState, containerColor = scheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding()
                .animateContentSize(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.phase == PlanPhase.GENERATING) {
                    LoadingIndicator(Modifier.size(56.dp))
                } else {
                    ShapeBadge(MaterialShapes.Clover4Leaf, 56.dp, scheme.tertiaryContainer) {
                        Icon(Icons.Rounded.Checklist, null, tint = scheme.onTertiaryContainer)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (state.phase) {
                            PlanPhase.GENERATING -> "プランを考えています"
                            PlanPhase.ERROR -> "プランを作成できませんでした"
                            else -> "プランの提案"
                        },
                        style = MaterialTheme.typography.labelLarge, color = scheme.primary,
                    )
                    Text(
                        state.title.ifBlank { state.goal },
                        style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))

            when (state.phase) {
                PlanPhase.GENERATING -> {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    Text(
                        state.stream.ifBlank { "Gemma が手順を組み立てています…" },
                        style = MaterialTheme.typography.bodyMedium, fontFamily = JapaneseFamily,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("キャンセル") }
                }
                PlanPhase.ERROR -> {
                    Text(state.error.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = scheme.error)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCancel, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) { Text("キャンセル") }
                        Button(onClick = { onRevise("") }, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) { Text("もう一度") }
                    }
                }
                else -> {
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            state.steps.forEachIndexed { i, s -> PlanStepRow(i, s) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "実行中に画面が想定と違うときは、Gemma がプランを自動で調整します。",
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                    )
                    AnimatedVisibility(editing) {
                        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = feedback, onValueChange = { feedback = it },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.large,
                                placeholder = { Text("どう直しますか？ 例: Chrome ではなく Google アプリで") },
                                maxLines = 4,
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = { val f = feedback.trim(); feedback = ""; editing = false; onRevise(f) },
                                enabled = feedback.isNotBlank(),
                                modifier = Modifier.size(56.dp),
                            ) { Icon(Icons.AutoMirrored.Rounded.Send, "送信") }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("キャンセル")
                        }
                        Spacer(Modifier.weight(1f))
                        FilledTonalButton(onClick = { editing = !editing }, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(56.dp)) {
                            Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("修正")
                        }
                        Button(onClick = onAccept, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(56.dp)) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("承諾")
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LiveRunCard(onStop: () -> Unit, onRetry: () -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val s by AgentController.state.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val done = s.phase == AgentPhase.FINISHED
    val failed = s.phase == AgentPhase.FAILED
    val onCard = if (s.active) scheme.onPrimaryContainer else scheme.onSurface
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = if (s.active) scheme.primaryContainer else scheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        onClick = onOpen,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.active) {
                    LoadingIndicator(Modifier.size(52.dp))
                } else {
                    ShapeBadge(
                        if (done) MaterialShapes.Sunny else MaterialShapes.Slanted, 52.dp,
                        if (done) scheme.primary else scheme.errorContainer,
                    ) {
                        Icon(
                            if (done) Icons.Rounded.Checklist else Icons.Rounded.Stop, null,
                            tint = if (done) scheme.onPrimary else scheme.onErrorContainer,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        s.phase.label + if (s.active && s.backend.isNotBlank()) " · ${s.backend}" else "",
                        style = MaterialTheme.typography.labelLarge, color = onCard.copy(alpha = 0.8f),
                    )
                    Text(s.title.ifBlank { s.goal }, style = MaterialTheme.typography.titleLarge, color = onCard, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            if (s.active) {
                AnimatedVisibility(s.error != null) {
                    val e = s.error
                    if (e != null) ErrorBanner(e.message, e.recovery.label, e.detail, Modifier.padding(top = 16.dp))
                }
                Spacer(Modifier.height(16.dp))
                CurrentAction(s)
                if (s.reasoning.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    ReasoningBlock(s.reasoning, onColor = onCard)
                }
                Spacer(Modifier.height(16.dp))
                ProgressSection(s, onCard)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onStop, shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Icon(Icons.Rounded.Stop, null); Spacer(Modifier.width(8.dp)); Text("停止")
                }
            } else {
                if (s.plan.isNotEmpty() && done) {
                    Spacer(Modifier.height(14.dp))
                    PlanSegments(s.plan.size, s.plan.size, finished = true)
                }
                val err = s.error
                if (failed && err != null) {
                    Spacer(Modifier.height(14.dp))
                    ErrorBanner(err.message, err.recovery.label, err.detail)
                } else if (s.message.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Surface(shape = MaterialTheme.shapes.large, color = if (done) scheme.secondaryContainer else scheme.surfaceContainerHighest) {
                        Text(
                            s.message, Modifier.padding(16.dp).fillMaxWidth(), style = MaterialTheme.typography.bodyLarge,
                            fontFamily = JapaneseFamily,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (!done && s.goal.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onDismiss, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                            Text("新しい指示")
                        }
                        Button(onClick = onRetry, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("再試行")
                        }
                    }
                } else {
                    FilledTonalButton(onClick = onDismiss, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                        Text("新しい指示を入力")
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentAction(s: AgentUiState) {
    val scheme = MaterialTheme.colorScheme
    val action = s.action
    Surface(shape = MaterialTheme.shapes.large, color = scheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(targetState = action?.kind ?: ActionKind.THINK, label = "kind") { k ->
                ActionBadge(k, 44.dp, action?.text.orEmpty())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("いまの操作", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                AnimatedContent(targetState = if (s.phase == AgentPhase.CONFIRM) "確認待ち" else action?.text ?: s.phase.label, label = "act") { t ->
                    Text(t, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ProgressSection(s: AgentUiState, onCard: androidx.compose.ui.graphics.Color) {
    if (s.plan.isNotEmpty()) {
        val current = s.planIndex.coerceIn(0, s.plan.lastIndex)
        PlanSegments(s.plan.size, current, finished = false)
        Spacer(Modifier.height(10.dp))
        Text("ステップ ${current + 1}/${s.plan.size}", style = MaterialTheme.typography.labelLarge, color = onCard)
        PlanStepRow(current, s.plan[current], StepState.CURRENT)
        s.planNote?.let {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth()) {
                Text("プランを変更: $it", style = MaterialTheme.typography.bodySmall, color = onCard.copy(alpha = 0.8f))
            }
        }
    } else {
        LinearWavyProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Text("操作 ${s.step} / 上限 ${s.maxSteps}", style = MaterialTheme.typography.labelLarge, color = onCard)
    }
}
