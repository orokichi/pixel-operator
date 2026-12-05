@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.ArrowUpward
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
import androidx.compose.material3.ContainedLoadingIndicator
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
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
import androidx.graphics.shapes.RoundedPolygon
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
import com.orokichi.pixeloperator.ui.components.ConnectedChoice
import com.orokichi.pixeloperator.ui.components.ErrorBanner
import com.orokichi.pixeloperator.ui.components.GroupAction
import com.orokichi.pixeloperator.ui.components.GroupStyle
import com.orokichi.pixeloperator.ui.components.MorphButton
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

private data class Suggestion(val text: String, val icon: ImageVector, val shape: RoundedPolygon)

private val suggestions = listOf(
    Suggestion("設定を開いてダークモードをオンにして", Icons.Rounded.DarkMode, MaterialShapes.Cookie6Sided),
    Suggestion("Chrome で明日の天気を調べて", Icons.Rounded.WbSunny, MaterialShapes.Sunny),
    Suggestion("時計アプリで 7:00 のアラームを追加して", Icons.Rounded.Alarm, MaterialShapes.Clover4Leaf),
    Suggestion("カレンダーで今日の予定を確認して", Icons.Rounded.CalendarMonth, MaterialShapes.Pentagon),
    Suggestion("YouTube で lo-fi を検索して", Icons.Rounded.MusicNote, MaterialShapes.Gem),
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
        Spacer(Modifier.height(12.dp))
        HomeHeader(spec.title, ready, agent)
        Spacer(Modifier.height(20.dp))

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
                (fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = 0.92f)) togetherWith
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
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
                TextButton(onClick = onOpenHistory, shapes = ButtonDefaults.shapes(), modifier = Modifier.padding(top = 12.dp)) {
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
        Spacer(Modifier.height(132.dp))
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
            icon = {
                MorphingShape(MaterialShapes.Gem, 56.dp, scheme.secondaryContainer) {
                    Icon(Icons.Rounded.VerifiedUser, null, tint = scheme.onSecondaryContainer)
                }
            },
            title = { Text("操作の確認", style = MaterialTheme.typography.headlineSmallEmphasized) },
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

@Composable
private fun HomeHeader(modelTitle: String, ready: Boolean, agent: AgentUiState) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Pixel Operator", style = MaterialTheme.typography.labelLargeEmphasized, color = scheme.primary)
            Spacer(Modifier.height(2.dp))
            AnimatedContent(
                targetState = when {
                    agent.active -> "実行中"
                    agent.phase == AgentPhase.FINISHED -> "完了しました"
                    else -> "何をしますか？"
                },
                transitionSpec = {
                    (slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it / 2 } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec())) togetherWith
                        (slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { -it / 2 } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()))
                },
                label = "greeting",
            ) { t -> Text(t, style = MaterialTheme.typography.displaySmallEmphasized) }
        }
        Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerHigh) {
            Row(Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                MorphingShape(
                    if (ready) MaterialShapes.Cookie9Sided else MaterialShapes.Slanted, 28.dp,
                    if (ready) scheme.primary else scheme.error,
                ) {
                    Icon(
                        if (ready) Icons.Rounded.Bolt else Icons.Rounded.WarningAmber, null,
                        tint = if (ready) scheme.onPrimary else scheme.onError, modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(modelTitle.removePrefix("Gemma 4 "), style = MaterialTheme.typography.labelLargeEmphasized)
                    Text("オフライン", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ReadinessBanner(text: String, onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(MaterialShapes.Slanted, 44.dp, scheme.error) {
                Icon(Icons.Rounded.WarningAmber, null, tint = scheme.onError, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleSmallEmphasized, color = scheme.onErrorContainer)
                Text("設定から準備できます。", style = MaterialTheme.typography.bodySmall, color = scheme.onErrorContainer)
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onOpenSettings, shapes = ButtonDefaults.shapes()) { Text("設定") }
        }
    }
}

/** Hero composer: big goal field, suggestion carousel, mode group and the morphing run button. */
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
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 20.dp)) {
            TextField(
                value = goal,
                onValueChange = onGoal,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).focusRequester(focus),
                minLines = 3, maxLines = 6,
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = JapaneseFamily),
                placeholder = {
                    Text(
                        "例: 設定を開いて Wi-Fi をオフにして",
                        style = MaterialTheme.typography.headlineSmall, fontFamily = JapaneseFamily,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            Spacer(Modifier.height(8.dp))
            SuggestionCarousel { s -> haptics.tick(); onGoal(s) }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    ConnectedChoice(
                        options = listOf("すぐ実行", "プラン"),
                        selectedIndex = if (planMode) 1 else 0,
                        onSelect = { onPlanMode(it == 1) },
                        icons = listOf(Icons.Rounded.Bolt, Icons.Rounded.Checklist),
                        height = ButtonDefaults.MediumContainerHeight,
                    )
                    AnimatedContent(
                        targetState = planMode,
                        transitionSpec = { fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) togetherWith fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) },
                        label = "modeHint",
                    ) { p ->
                        Text(
                            if (p) "Gemma が先に手順を提案します" else "すぐに操作を始めます",
                            style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                MorphButton(
                    onClick = { haptics.confirm(); onRun() },
                    size = 88.dp,
                    color = if (planMode) scheme.tertiary else scheme.primary,
                    enabled = canRun,
                    rest = if (planMode) MaterialShapes.Clover4Leaf else MaterialShapes.Cookie9Sided,
                    pressed = if (planMode) MaterialShapes.Clover8Leaf else MaterialShapes.Circle,
                    disabledShape = MaterialShapes.Square,
                    contentDescription = if (planMode) "プランを作成" else "実行する",
                ) {
                    val tint by animateColorAsState(
                        when {
                            !canRun -> scheme.onSurfaceVariant.copy(alpha = 0.6f)
                            planMode -> scheme.onTertiary
                            else -> scheme.onPrimary
                        },
                        MaterialTheme.motionScheme.defaultEffectsSpec(), label = "runTint",
                    )
                    AnimatedContent(
                        targetState = planMode,
                        transitionSpec = {
                            scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), initialScale = 0.3f) togetherWith
                                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
                        },
                        label = "runIcon",
                    ) { p ->
                        Icon(
                            if (p) Icons.Rounded.Checklist else Icons.Rounded.ArrowUpward,
                            if (p) "プランを作成" else "実行する",
                            tint = tint, modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionCarousel(onPick: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val containers = listOf(
        scheme.primaryContainer to scheme.onPrimaryContainer,
        scheme.tertiaryContainer to scheme.onTertiaryContainer,
        scheme.secondaryContainer to scheme.onSecondaryContainer,
    )
    HorizontalUncontainedCarousel(
        state = rememberCarouselState { suggestions.size },
        itemWidth = 168.dp,
        itemSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = Modifier.fillMaxWidth().height(124.dp),
    ) { i ->
        val s = suggestions[i]
        val (bg, fg) = containers[i % containers.size]
        Surface(
            onClick = { onPick(s.text) },
            color = bg,
            modifier = Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge),
        ) {
            Column(Modifier.padding(14.dp)) {
                ShapeBadge(s.shape, 34.dp, fg) {
                    Icon(s.icon, null, tint = bg, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    s.text, style = MaterialTheme.typography.bodyMedium, fontFamily = JapaneseFamily, color = fg,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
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
        shape = MaterialTheme.shapes.extraExtraLarge,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    when (state.phase) {
                        PlanPhase.GENERATING -> ContainedLoadingIndicator(
                            Modifier.size(64.dp),
                            containerColor = scheme.tertiaryContainer,
                            indicatorColor = scheme.onTertiaryContainer,
                        )
                        PlanPhase.ERROR -> MorphingShape(MaterialShapes.Slanted, 60.dp, scheme.errorContainer) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = scheme.onErrorContainer)
                        }
                        else -> MorphingShape(MaterialShapes.Clover4Leaf, 60.dp, scheme.tertiary) {
                            Icon(Icons.Rounded.Checklist, null, tint = scheme.onTertiary)
                        }
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (state.phase) {
                            PlanPhase.GENERATING -> "プランを考えています"
                            PlanPhase.ERROR -> "プランを作成できませんでした"
                            else -> "プランの提案 · ${state.steps.size} ステップ"
                        },
                        style = MaterialTheme.typography.labelLargeEmphasized, color = scheme.tertiary,
                    )
                    Text(
                        state.title.ifBlank { state.goal },
                        style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))

            when (state.phase) {
                PlanPhase.GENERATING -> {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth(), color = scheme.tertiary)
                    Spacer(Modifier.height(16.dp))
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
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
                                state.steps.size == 1 -> MaterialTheme.shapes.extraLarge
                                i == 0 -> androidx.compose.foundation.shape.RoundedCornerShape(28.dp, 28.dp, 6.dp, 6.dp)
                                i == state.steps.lastIndex -> androidx.compose.foundation.shape.RoundedCornerShape(6.dp, 6.dp, 28.dp, 28.dp)
                                else -> androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
                            }
                            Surface(shape = shape, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                                PlanStepRow(i, s, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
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
                                shape = MaterialTheme.shapes.extraLarge,
                                placeholder = { Text("どう直しますか？ 例: Chrome ではなく Google アプリで") },
                                maxLines = 4,
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = { haptics.confirm(); val f = feedback.trim(); feedback = ""; editing = false; onRevise(f) },
                                enabled = feedback.isNotBlank(),
                                shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
                                modifier = Modifier.size(56.dp),
                            ) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "送信") }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    ActionGroup(
                        listOf(
                            GroupAction("キャンセル", onCancel, Icons.Rounded.Close, GroupStyle.TEXT, weight = 1f),
                            GroupAction("修正", { editing = !editing }, Icons.Rounded.Edit, GroupStyle.TONAL, weight = 1f),
                            GroupAction("承諾", onAccept, Icons.Rounded.Check, GroupStyle.FILLED, weight = 1.3f),
                        ),
                        height = ButtonDefaults.MediumContainerHeight,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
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
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = container,
        contentColor = onCard,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusOrb(s)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        s.phase.label + if (s.active && s.backend.isNotBlank()) " · ${s.backend}" else "",
                        style = MaterialTheme.typography.labelLargeEmphasized, color = onCard.copy(alpha = 0.8f),
                    )
                    Text(
                        s.title.ifBlank { s.goal }, style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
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
                    if (e != null) ErrorBanner(e.message, e.recovery.label, e.detail, Modifier.padding(top = 16.dp))
                }
                Spacer(Modifier.height(16.dp))
                CurrentAction(s)
                if (s.reasoning.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    ReasoningBlock(s.reasoning, onColor = onCard)
                }
                Spacer(Modifier.height(18.dp))
                ProgressSection(s, onCard)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onStop,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight, hasStartIcon = true),
                    modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight),
                ) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonDefaults.MediumContainerHeight)))
                    Spacer(Modifier.width(8.dp))
                    Text("停止", style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
                }
            } else {
                if (s.plan.isNotEmpty() && done) {
                    Spacer(Modifier.height(16.dp))
                    PlanSegments(s.plan.size, s.plan.size, finished = true)
                }
                val err = s.error
                if (failed && err != null) {
                    Spacer(Modifier.height(16.dp))
                    ErrorBanner(err.message, err.recovery.label, err.detail)
                } else if (s.message.isNotBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerLowest.copy(alpha = 0.7f)) {
                        Text(
                            s.message, Modifier.padding(16.dp).fillMaxWidth(),
                            style = MaterialTheme.typography.bodyLargeEmphasized, fontFamily = JapaneseFamily,
                            color = scheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                val actions = buildList {
                    add(GroupAction(if (done) "新しい指示を入力" else "新しい指示", onDismiss, Icons.Rounded.Edit, GroupStyle.TONAL))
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
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = s.active,
            transitionSpec = {
                scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = 0.5f) togetherWith
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
            },
            label = "orb",
        ) { active ->
            if (active) {
                ContainedLoadingIndicator(
                    Modifier.size(64.dp),
                    containerColor = scheme.primary,
                    indicatorColor = scheme.onPrimary,
                )
            } else {
                val (shape, bg, fg) = when (s.phase) {
                    AgentPhase.FINISHED -> Triple(MaterialShapes.Sunny, scheme.tertiary, scheme.onTertiary)
                    AgentPhase.FAILED -> Triple(MaterialShapes.Slanted, scheme.error, scheme.onError)
                    else -> Triple(MaterialShapes.Square, scheme.secondary, scheme.onSecondary)
                }
                MorphingShape(shape, 60.dp, bg) {
                    Icon(
                        when (s.phase) {
                            AgentPhase.FINISHED -> Icons.Rounded.Check
                            AgentPhase.FAILED -> Icons.Rounded.WarningAmber
                            else -> Icons.Rounded.Stop
                        },
                        null, tint = fg, modifier = Modifier.size(28.dp),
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
    Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionBadge(
                if (s.phase == AgentPhase.CONFIRM) ActionKind.CONFIRM else action?.kind ?: ActionKind.THINK,
                56.dp, action?.text.orEmpty(),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("いまの操作", style = MaterialTheme.typography.labelMediumEmphasized, color = scheme.onSurfaceVariant)
                AnimatedContent(
                    targetState = if (s.phase == AgentPhase.CONFIRM) "確認待ち" else action?.text ?: s.phase.label,
                    transitionSpec = {
                        (slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec())) togetherWith
                            (slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { -it } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()))
                    },
                    label = "act",
                ) { t ->
                    Text(
                        t, style = MaterialTheme.typography.titleLargeEmphasized, fontFamily = JapaneseFamily,
                        color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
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
            Text("ステップ", style = MaterialTheme.typography.labelLargeEmphasized, color = onCard.copy(alpha = 0.8f))
            Spacer(Modifier.width(6.dp))
            AnimatedContent(
                targetState = current + 1,
                transitionSpec = {
                    (slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeIn()) togetherWith
                        (slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { -it } + fadeOut())
                },
                label = "stepNo",
            ) { n -> Text("$n", style = MaterialTheme.typography.titleLargeEmphasized, color = onCard) }
            Text(" / ${s.plan.size}", style = MaterialTheme.typography.titleMedium, color = onCard.copy(alpha = 0.8f))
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
        Text("操作 ${s.step} / 上限 ${s.maxSteps}", style = MaterialTheme.typography.labelLargeEmphasized, color = onCard)
    }
}

@Suppress("unused")
private val unusedOutlined = 0
