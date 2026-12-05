@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.orokichi.pixeloperator.ui.main

import com.orokichi.pixeloperator.ui.theme.AppMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.orokichi.pixeloperator.ui.components.ActionGroup
import com.orokichi.pixeloperator.ui.components.ErrorBanner
import com.orokichi.pixeloperator.ui.components.GroupAction
import com.orokichi.pixeloperator.ui.components.GroupStyle
import com.orokichi.pixeloperator.ui.components.MorphingShape
import com.orokichi.pixeloperator.ui.components.PlanSegments
import com.orokichi.pixeloperator.ui.components.PlanStepRow
import com.orokichi.pixeloperator.ui.components.PrivacyNote
import com.orokichi.pixeloperator.ui.components.ReasoningBlock
import com.orokichi.pixeloperator.ui.components.SectionHeader
import com.orokichi.pixeloperator.ui.components.ShapeBadge
import com.orokichi.pixeloperator.ui.components.StepState
import com.orokichi.pixeloperator.ui.components.rememberHaptics
import com.orokichi.pixeloperator.ui.components.stepShape
import com.orokichi.pixeloperator.ui.theme.JapaneseFamily

private data class Suggestion(val label: String, val text: String, val icon: ImageVector)

private val suggestions = listOf(
    Suggestion("ダークモード", "設定を開いてダークモードをオンにして", Icons.Rounded.DarkMode),
    Suggestion("明日の天気", "Chrome で明日の天気を調べて", Icons.Rounded.WbSunny),
    Suggestion("アラーム 7:00", "時計アプリで 7:00 のアラームを追加して", Icons.Rounded.Alarm),
    Suggestion("今日の予定", "カレンダーで今日の予定を確認して", Icons.Rounded.CalendarMonth),
    Suggestion("YouTube 検索", "YouTube で lo-fi を検索して", Icons.Rounded.MusicNote),
)

@Composable
fun HomeScreen(
    onOpenRun: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    composeRequest: Int,
) {
    val context = LocalContext.current
    val app = context.applicationContext as PixelOperatorApp
    val agent by AgentController.state.collectAsState()
    val planState by AgentController.plan.collectAsState()
    val runs by app.history.runs.collectAsState()
    val settings by app.settings.flow.collectAsState(initial = null)
    val rev by app.models.revision.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var goal by rememberSaveable { mutableStateOf("") }
    var planMode by rememberSaveable { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    val spec = settings?.model ?: ModelSpec.E2B
    val modelReady = rev >= 0 && app.models.isDownloaded(spec)
    val permsReady = remember(tick) { Permissions.allGranted(context) }
    val ready = modelReady && permsReady
    val scheme = MaterialTheme.colorScheme
    val showLive = agent.active || agent.phase in setOf(AgentPhase.FINISHED, AgentPhase.FAILED, AgentPhase.STOPPED)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        HomeHeader(spec.title, modelReady, ready)
        Spacer(Modifier.height(16.dp))

        AnimatedVisibility(
            !ready,
            enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
        ) {
            ReadinessBanner(
                text = if (!modelReady) "${spec.title} がまだダウンロードされていません" else "必要な権限が足りません",
                onOpenSettings = onOpenSettings,
            )
        }

        AnimatedContent(
            targetState = showLive,
            transitionSpec = {
                (fadeIn(AppMotion.defaultEffectsSpec()) +
                    scaleIn(AppMotion.defaultSpatialSpec(), initialScale = 0.92f)) togetherWith
                    fadeOut(AppMotion.fastEffectsSpec())
            },
            label = "hero",
        ) { live ->
            Box(Modifier.sharedContainer("hero", this@AnimatedContent)) {
                if (live) {
                    LiveRunCard(
                        onStop = { haptics.reject(); AgentService.stop(context) },
                        onRetry = { AgentService.retry(context) },
                        onOpen = { agent.runId?.let(onOpenRun) },
                        onDismiss = { AgentController.reset() },
                    )
                } else {
                    Composer(
                        goal = goal,
                        onGoal = { goal = it },
                        planMode = planMode,
                        onPlanMode = { planMode = it },
                        enabled = ready && planState.phase == PlanPhase.IDLE,
                        composeRequest = composeRequest,
                        onRun = {
                            val g = goal.trim()
                            if (planMode) AgentController.proposePlan(context, g, null, scope)
                            else AgentService.start(context, g)
                        },
                    )
                }
            }
        }

        val recent = runs.filter { it.id != agent.runId }.take(3)
        if (recent.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("最近の実行", Modifier.weight(1f))
                TextButton(onClick = onOpenHistory, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(top = 8.dp)) {
                    Text("すべて見る")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(androidx.compose.material3.ListItemDefaults.SegmentedGap)) {
                recent.forEachIndexed { i, r -> RunListItem(r, i, recent.size) { onOpenRun(r.id) } }
            }
        }
        Spacer(Modifier.height(16.dp))
        PrivacyNote()
        Spacer(Modifier.height(24.dp))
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
        LaunchedEffect(text) { haptics.click() }
        AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Rounded.VerifiedUser, null) },
            title = { Text("操作の確認") },
            text = { Text(text, fontFamily = JapaneseFamily, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                Button(
                    onClick = { haptics.confirm(); AgentController.answerConfirm(true) },
                    shapes = ButtonDefaults.shapes(),
                ) { Text("許可") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { haptics.reject(); AgentController.answerConfirm(false) },
                    shapes = ButtonDefaults.shapes(),
                ) { Text("拒否") }
            },
        )
    }
}

/** Clear header: app name, what it does in one line, and a small model status chip. */
@Composable
private fun HomeHeader(modelTitle: String, modelReady: Boolean, ready: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Pixel Operator", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                "指示すると Gemma がスマホを操作します",
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = MaterialTheme.shapes.small,
            color = if (ready) scheme.secondaryContainer else scheme.errorContainer,
            contentColor = if (ready) scheme.onSecondaryContainer else scheme.onErrorContainer,
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Row(Modifier.heightIn(min = 32.dp).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (ready) Icons.Rounded.Bolt else Icons.Rounded.WarningAmber, null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (modelReady) modelTitle.removePrefix("Gemma 4 ") else "モデル未準備",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ReadinessBanner(text: String, onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WarningAmber, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleSmall)
                Text("設定から準備できます。", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onOpenSettings, shapes = ButtonDefaults.shapes()) { Text("設定") }
        }
    }
}

/** Composer: goal field first, then the run button with a small plan switch, then small example chips. */
@Composable
private fun Composer(
    goal: String,
    onGoal: (String) -> Unit,
    planMode: Boolean,
    onPlanMode: (Boolean) -> Unit,
    enabled: Boolean,
    composeRequest: Int,
    onRun: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val focus = remember { FocusRequester() }
    LaunchedEffect(composeRequest) { if (composeRequest > 0) runCatching { focus.requestFocus() } }
    val canRun = enabled && goal.isNotBlank()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = goal,
                onValueChange = onGoal,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("やりたいこと") },
                placeholder = { Text("例: 設定を開いて Wi-Fi をオフにして", fontFamily = JapaneseFamily) },
                minLines = 2, maxLines = 6,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JapaneseFamily),
                shape = MaterialTheme.shapes.small,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .toggleable(value = planMode, role = Role.Switch, onValueChange = { haptics.toggle(it); onPlanMode(it) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Switch(checked = planMode, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text("先に手順を確認", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { haptics.confirm(); onRun() },
                    enabled = canRun,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    Icon(
                        if (planMode) Icons.Rounded.Checklist else Icons.Rounded.PlayArrow, null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(if (planMode) "手順を作成" else "実行")
                }
            }
            Text(
                if (planMode) "Gemma が先に手順を提案し、承諾してから操作します" else "すぐに操作を始めます",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text("例", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { s ->
                    SuggestionChip(
                        onClick = { haptics.tick(); onGoal(s.text) },
                        label = { Text(s.label) },
                        icon = { Icon(s.icon, null, modifier = Modifier.size(SuggestionChipDefaults.IconSize)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanSheet(
    state: PlanUiState,
    onAccept: () -> Unit,
    onRevise: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    var editing by rememberSaveable { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.phase) { if (state.phase == PlanPhase.READY) haptics.confirm() }

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    when (state.phase) {
                        PlanPhase.GENERATING -> LoadingIndicator(Modifier.size(40.dp), color = scheme.tertiary)
                        PlanPhase.ERROR -> MorphingShape(MaterialShapes.Slanted, 40.dp, scheme.errorContainer) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = scheme.onErrorContainer, modifier = Modifier.size(20.dp))
                        }
                        else -> MorphingShape(MaterialShapes.Clover4Leaf, 40.dp, scheme.tertiaryContainer) {
                            Icon(Icons.Rounded.Checklist, null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (state.phase) {
                            PlanPhase.GENERATING -> "プランを考えています"
                            PlanPhase.ERROR -> "プランを作成できませんでした"
                            else -> "プランの提案 · ${state.steps.size} ステップ"
                        },
                        style = MaterialTheme.typography.labelLarge, color = scheme.tertiary,
                    )
                    Text(
                        state.title.ifBlank { state.goal },
                        style = MaterialTheme.typography.titleLarge, fontFamily = JapaneseFamily,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            when (state.phase) {
                PlanPhase.GENERATING -> {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth(), color = scheme.tertiary)
                    Spacer(Modifier.height(16.dp))
                    Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            state.stream.ifBlank { "Gemma が手順を組み立てています…" },
                            style = MaterialTheme.typography.bodyMedium, fontFamily = JapaneseFamily,
                            color = scheme.onSurfaceVariant, modifier = Modifier.padding(16.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    ActionGroup(listOf(GroupAction("キャンセル", onCancel, Icons.Rounded.Close, GroupStyle.OUTLINED)))
                }
                PlanPhase.ERROR -> {
                    Text(state.error.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = scheme.error)
                    Spacer(Modifier.height(16.dp))
                    ActionGroup(
                        listOf(
                            GroupAction("キャンセル", onCancel, Icons.Rounded.Close, GroupStyle.OUTLINED),
                            GroupAction("もう一度", { onRevise("") }, Icons.Rounded.Refresh, GroupStyle.FILLED),
                        ),
                    )
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(androidx.compose.material3.ListItemDefaults.SegmentedGap)) {
                        state.steps.forEachIndexed { i, s ->
                            val shape = when {
                                state.steps.size == 1 -> MaterialTheme.shapes.medium
                                i == 0 -> androidx.compose.foundation.shape.RoundedCornerShape(16.dp, 16.dp, 4.dp, 4.dp)
                                i == state.steps.lastIndex -> androidx.compose.foundation.shape.RoundedCornerShape(4.dp, 4.dp, 16.dp, 16.dp)
                                else -> androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                            }
                            Surface(shape = shape, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                                PlanStepRow(i, s, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "実行中に画面が想定と違うときは、Gemma がプランを自動で調整します。",
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    AnimatedVisibility(
                        editing,
                        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                        exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                    ) {
                        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
                            ) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "送信") }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    ActionGroup(
                        listOf(
                            GroupAction("キャンセル", onCancel, null, GroupStyle.TEXT, weight = 1f),
                            GroupAction("修正", { editing = !editing }, Icons.Rounded.Edit, GroupStyle.TONAL, weight = 1f),
                            GroupAction("承諾", onAccept, Icons.Rounded.Check, GroupStyle.FILLED, weight = 1f),
                        ),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Live run card: the second hero moment. */
@Composable
private fun LiveRunCard(onStop: () -> Unit, onRetry: () -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val s by AgentController.state.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val done = s.phase == AgentPhase.FINISHED
    val failed = s.phase == AgentPhase.FAILED
    LaunchedEffect(s.phase) {
        when (s.phase) {
            AgentPhase.FINISHED -> haptics.confirm()
            AgentPhase.FAILED -> haptics.reject()
            else -> Unit
        }
    }
    val container by animateColorAsState(
        when {
            s.active -> scheme.primaryContainer
            done -> scheme.tertiaryContainer
            failed -> scheme.surfaceContainerHighest
            else -> scheme.surfaceContainerHigh
        },
        MaterialTheme.motionScheme.slowEffectsSpec(), label = "card",
    )
    val onCard = when {
        s.active -> scheme.onPrimaryContainer
        done -> scheme.onTertiaryContainer
        else -> scheme.onSurface
    }
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = container,
        contentColor = onCard,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusOrb(s)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        s.phase.label + if (s.active && s.backend.isNotBlank()) " · ${s.backend}" else "",
                        style = MaterialTheme.typography.labelMedium, color = onCard.copy(alpha = 0.8f),
                    )
                    Text(
                        s.title.ifBlank { s.goal }, style = MaterialTheme.typography.titleMedium, fontFamily = JapaneseFamily,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, "詳細", tint = onCard.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
            }

            if (s.active) {
                AnimatedVisibility(
                    s.error != null,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    val e = s.error
                    if (e != null) ErrorBanner(e.message, e.recovery.label, e.detail, Modifier.padding(top = 12.dp))
                }
                Spacer(Modifier.height(12.dp))
                CurrentAction(s)
                if (s.reasoning.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    ReasoningBlock(s.reasoning, onColor = onCard)
                }
                Spacer(Modifier.height(12.dp))
                ProgressSection(s, onCard)
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = onStop,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("停止")
                }
            } else {
                if (s.plan.isNotEmpty() && done) {
                    Spacer(Modifier.height(12.dp))
                    PlanSegments(s.plan.size, s.plan.size, finished = true)
                }
                val err = s.error
                if (failed && err != null) {
                    Spacer(Modifier.height(16.dp))
                    ErrorBanner(err.message, err.recovery.label, err.detail)
                } else if (s.message.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainerLowest.copy(alpha = 0.7f)) {
                        Text(
                            s.message, Modifier.padding(12.dp).fillMaxWidth(),
                            style = MaterialTheme.typography.bodyLarge, fontFamily = JapaneseFamily,
                            color = scheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                val actions = buildList {
                    add(GroupAction("新しい指示", onDismiss, Icons.Rounded.Edit, GroupStyle.TONAL))
                    if (!done && s.goal.isNotBlank()) add(GroupAction("再試行", onRetry, Icons.Rounded.Refresh, GroupStyle.FILLED))
                }
                ActionGroup(actions)
            }
        }
    }
}

/** Status orb: contained morphing loading indicator while working, a shaped status when ended. */
@Composable
private fun StatusOrb(s: AgentUiState) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = s.active,
            transitionSpec = {
                scaleIn(AppMotion.defaultSpatialSpec(), initialScale = 0.5f) togetherWith
                    fadeOut(AppMotion.fastEffectsSpec())
            },
            label = "orb",
        ) { active ->
            if (active) {
                LoadingIndicator(Modifier.size(40.dp), color = scheme.primary)
            } else {
                val (shape, bg, fg) = when (s.phase) {
                    AgentPhase.FINISHED -> Triple(MaterialShapes.Sunny, scheme.tertiary, scheme.onTertiary)
                    AgentPhase.FAILED -> Triple(MaterialShapes.Slanted, scheme.error, scheme.onError)
                    else -> Triple(MaterialShapes.Square, scheme.secondary, scheme.onSecondary)
                }
                MorphingShape(shape, 40.dp, bg) {
                    Icon(
                        when (s.phase) {
                            AgentPhase.FINISHED -> Icons.Rounded.Check
                            AgentPhase.FAILED -> Icons.Rounded.WarningAmber
                            else -> Icons.Rounded.Stop
                        },
                        null, tint = fg, modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentAction(s: AgentUiState) {
    val scheme = MaterialTheme.colorScheme
    val action = s.action
    Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionBadge(
                if (s.phase == AgentPhase.CONFIRM) ActionKind.CONFIRM else action?.kind ?: ActionKind.THINK,
                36.dp, action?.text.orEmpty(),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("いまの操作", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                AnimatedContent(
                    targetState = if (s.phase == AgentPhase.CONFIRM) "確認待ち" else action?.text ?: s.phase.label,
                    transitionSpec = {
                        (slideInVertically(AppMotion.defaultSpatialSpec()) { it } + fadeIn(AppMotion.defaultEffectsSpec())) togetherWith
                            (slideOutVertically(AppMotion.defaultSpatialSpec()) { -it } + fadeOut(AppMotion.fastEffectsSpec()))
                    },
                    label = "act",
                ) { t ->
                    Text(
                        t, style = MaterialTheme.typography.titleMedium, fontFamily = JapaneseFamily,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressSection(s: AgentUiState, onCard: Color) {
    if (s.plan.isNotEmpty()) {
        val current = s.planIndex.coerceIn(0, s.plan.lastIndex)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("ステップ", style = MaterialTheme.typography.labelLarge, color = onCard.copy(alpha = 0.8f))
            Spacer(Modifier.width(4.dp))
            AnimatedContent(
                targetState = current + 1,
                transitionSpec = {
                    (slideInVertically(AppMotion.fastSpatialSpec()) { it } + fadeIn()) togetherWith
                        (slideOutVertically(AppMotion.fastSpatialSpec()) { -it } + fadeOut())
                },
                label = "stepNo",
            ) { n -> Text("$n", style = MaterialTheme.typography.labelLarge, color = onCard) }
            Text(" / ${s.plan.size}", style = MaterialTheme.typography.labelLarge, color = onCard.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(8.dp))
        PlanSegments(s.plan.size, current, finished = false, error = s.error != null)
        Spacer(Modifier.height(10.dp))
        PlanStepRow(current, s.plan[current], StepState.CURRENT)
        s.planNote?.let {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapeBadge(stepShape(current), 18.dp, onCard.copy(alpha = 0.5f))
                Spacer(Modifier.width(8.dp))
                Text("プランを変更: $it", style = MaterialTheme.typography.bodySmall, color = onCard.copy(alpha = 0.8f))
            }
        }
    } else {
        val animated by androidx.compose.animation.core.animateFloatAsState(
            s.progress, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "prog",
        )
        LinearWavyProgressIndicator(
            progress = { animated.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = if (s.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Text("操作 ${s.step} / 上限 ${s.maxSteps}", style = MaterialTheme.typography.labelLarge, color = onCard)
    }
}

@Suppress("unused")
private val unusedOutlined = 0
