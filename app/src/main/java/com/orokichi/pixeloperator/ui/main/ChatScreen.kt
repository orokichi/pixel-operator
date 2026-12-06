@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.orokichi.pixeloperator.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.agent.AgentController
import com.orokichi.pixeloperator.agent.AgentService
import com.orokichi.pixeloperator.agent.PlanPhase
import com.orokichi.pixeloperator.data.AppSettings
import com.orokichi.pixeloperator.model.ModelSpec
import com.orokichi.pixeloperator.ui.Permissions
import com.orokichi.pixeloperator.ui.components.rememberHaptics
import com.orokichi.pixeloperator.ui.theme.AppMotion
import com.orokichi.pixeloperator.ui.theme.JapaneseFamily
import kotlinx.coroutines.launch

private data class Suggestion(val label: String, val text: String, val icon: ImageVector)

private val suggestions = listOf(
    Suggestion("明日の天気", "Chrome で明日の天気を調べて", Icons.Rounded.WbSunny),
    Suggestion("ダークモード", "設定を開いてダークモードをオンにして", Icons.Rounded.DarkMode),
    Suggestion("アラーム 7:00", "時計アプリで 7:00 のアラームを追加して", Icons.Rounded.Alarm),
    Suggestion("今日の予定", "カレンダーで今日の予定を確認して", Icons.Rounded.CalendarMonth),
    Suggestion("YouTube 検索", "YouTube で lo-fi を検索して", Icons.Rounded.MusicNote),
)

/** One chat entry, newest last; the list is drawn bottom-up (reverseLayout) like a messenger. */
private sealed interface Entry {
    val key: String
    data class User(override val key: String, val text: String) : Entry
    data class Turn(override val key: String, val runId: String) : Entry
    data object Plan : Entry { override val key = "plan" }
}

/**
 * Main screen: the conversation with Pixel Operator. Top bar (menu, app name, model chip, new
 * chat), the messages of the current chat (or the greeting), and the composer at the bottom.
 */
@Composable
fun ChatScreen(
    thread: String,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetail: (String) -> Unit,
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
    var goal by rememberSaveable { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    val s = settings ?: AppSettings()
    val spec = settings?.model ?: ModelSpec.E2B
    val modelReady = rev >= 0 && app.models.isDownloaded(spec)
    val permsReady = remember(tick) { Permissions.allGranted(context) }
    val ready = modelReady && permsReady

    val threadRuns = runs.filter { it.thread == thread }.sortedBy { it.startedAt }
    val planHere = planState.phase != PlanPhase.IDLE && planState.threadId == thread
    val entries = buildList<Entry> {
        threadRuns.forEach { r ->
            add(Entry.User("u-${r.id}", r.goal))
            add(Entry.Turn("a-${r.id}", r.id))
        }
        if (planHere) {
            add(Entry.User("u-plan", planState.goal))
            add(Entry.Plan)
        }
    }
    val busy = agent.active || planState.phase == PlanPhase.GENERATING
    val listState = rememberLazyListState()
    // New message or new progress: keep the newest content in view.
    LaunchedEffect(entries.size, agent.phase, agent.step, planState.phase) {
        if (entries.isNotEmpty()) runCatching { listState.animateScrollToItem(0) }
    }

    fun send() {
        val g = goal.trim()
        if (g.isEmpty() || !ready || busy) return
        goal = ""
        if (s.planMode) AgentController.proposePlan(context, g, null, scope, thread)
        else AgentService.start(context, g, thread = thread)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            ChatTopBar(
                modelLabel = if (modelReady) spec.title.removePrefix("Gemma 4 ") else "モデル未準備",
                ready = ready,
                showNewChat = entries.isNotEmpty(),
                onOpenDrawer = onOpenDrawer,
                onNewChat = onNewChat,
                onModel = onOpenSettings,
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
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
                Composer(
                    goal = goal,
                    onGoal = { goal = it },
                    planMode = s.planMode,
                    onPlanMode = { v -> scope.launch { app.settings.update { it.copy(planMode = v) } } },
                    returnToApp = s.returnToApp,
                    onReturnToApp = { v -> scope.launch { app.settings.update { it.copy(returnToApp = v) } } },
                    speedMode = s.speedMode,
                    onSpeedMode = { v -> scope.launch { app.settings.update { it.copy(speedMode = v) } } },
                    running = agent.active,
                    canSend = ready && !busy && goal.isNotBlank(),
                    composeRequest = composeRequest,
                    onSend = ::send,
                    onStop = { AgentService.stop(context) },
                )
            }
        },
    ) { padding ->
        if (entries.isEmpty()) {
            EmptyState(
                Modifier.padding(padding),
                onSuggestion = { goal = it },
            )
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom),
            ) {
                items(entries.reversed().size, key = { i -> entries[entries.lastIndex - i].key }) { i ->
                    val e = entries[entries.lastIndex - i]
                    Box(Modifier.animateItem()) {
                        when (e) {
                            is Entry.User -> UserBubble(e.text)
                            is Entry.Turn -> {
                                val run = threadRuns.firstOrNull { it.id == e.runId }
                                if (run != null) {
                                    AssistantTurn(
                                        run = run,
                                        live = agent.takeIf { it.runId == run.id },
                                        onRetry = { AgentService.retryRun(context, run.goal, run.title, run.plan, run.thread) },
                                        onDetail = { onOpenDetail(run.id) },
                                    )
                                }
                            }
                            Entry.Plan -> PlanMessage(
                                state = planState,
                                onAccept = {
                                    val p = AgentController.takePlan()
                                    AgentService.start(context, p.goal, p.title, p.steps, p.threadId.ifBlank { thread })
                                },
                                onRevise = { feedback -> AgentController.proposePlan(context, planState.goal, feedback, scope, thread) },
                                onCancel = { AgentController.cancelPlan() },
                                onRunWithoutPlan = {
                                    val p = AgentController.takePlan()
                                    if (p.goal.isNotBlank()) AgentService.start(context, p.goal, thread = p.threadId.ifBlank { thread })
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTopBar(
    modelLabel: String,
    ready: Boolean,
    showNewChat: Boolean,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onModel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onOpenDrawer, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Menu, "メニュー")
            }
        },
        title = {
            // Shrinks instead of clipping at large font sizes or narrow widths.
            BasicText(
                "Pixel Operator",
                style = MaterialTheme.typography.titleLarge.copy(color = scheme.onSurface),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize),
            )
        },
        actions = {
            Surface(
                onClick = onModel,
                shape = MaterialTheme.shapes.small,
                color = if (ready) scheme.secondaryContainer else scheme.errorContainer,
                contentColor = if (ready) scheme.onSecondaryContainer else scheme.onErrorContainer,
            ) {
                Row(
                    Modifier.heightIn(min = 32.dp).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (ready) Icons.Rounded.Bolt else Icons.Rounded.WarningAmber, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(modelLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (showNewChat) {
                IconButton(onClick = onNewChat, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.AddComment, "新しいチャット")
                }
            } else Spacer(Modifier.width(8.dp))
        },
    )
}

/** Greeting, what the app does in one line, and a few small suggestion chips. */
@Composable
private fun EmptyState(modifier: Modifier, onSuggestion: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppAvatar(48.dp)
        Spacer(Modifier.height(16.dp))
        Text("何をしましょうか？", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "指示するとGemmaがスマホを操作します",
            style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth(),
        ) {
            suggestions.forEach { s ->
                SuggestionChip(
                    onClick = { haptics.tick(); onSuggestion(s.text) },
                    label = { Text(s.label) },
                    icon = { Icon(s.icon, null, modifier = Modifier.size(SuggestionChipDefaults.IconSize)) },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "すべて端末内で処理されます",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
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
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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

/**
 * Bottom composer: rounded field 「Gemmaに頼む」, the tool chips (プラン, 終わったらアプリに戻る)
 * and the send button, which becomes 停止 while a run is going.
 */
@Composable
private fun Composer(
    goal: String,
    onGoal: (String) -> Unit,
    planMode: Boolean,
    onPlanMode: (Boolean) -> Unit,
    returnToApp: Boolean,
    onReturnToApp: (Boolean) -> Unit,
    speedMode: Boolean,
    onSpeedMode: (Boolean) -> Unit,
    running: Boolean,
    canSend: Boolean,
    composeRequest: Int,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val focus = remember { FocusRequester() }
    LaunchedEffect(composeRequest) { if (composeRequest > 0) runCatching { focus.requestFocus() } }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 8.dp)) {
            TextField(
                value = goal,
                onValueChange = onGoal,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("Gemmaに頼む", fontFamily = JapaneseFamily) },
                minLines = 1, maxLines = 6,
                enabled = !running,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JapaneseFamily),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
            )
            Row(verticalAlignment = Alignment.Bottom) {
                FlowRow(
                    Modifier.weight(1f).padding(start = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = planMode,
                        onClick = { haptics.toggle(!planMode); onPlanMode(!planMode) },
                        label = { Text("プラン") },
                        leadingIcon = { Icon(Icons.Rounded.Checklist, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                    FilterChip(
                        selected = speedMode,
                        onClick = { haptics.toggle(!speedMode); onSpeedMode(!speedMode) },
                        label = { Text("高速化") },
                        leadingIcon = { Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                    FilterChip(
                        selected = returnToApp,
                        onClick = { haptics.toggle(!returnToApp); onReturnToApp(!returnToApp) },
                        label = { Text("終わったらアプリに戻る") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                    )
                }
                Spacer(Modifier.width(8.dp))
                AnimatedContent(
                    targetState = running,
                    transitionSpec = {
                        (fadeIn(AppMotion.defaultEffectsSpec()) + scaleIn(AppMotion.defaultSpatialSpec(), initialScale = 0.8f)) togetherWith
                            fadeOut(AppMotion.fastEffectsSpec())
                    },
                    label = "send",
                    modifier = Modifier.padding(bottom = 4.dp),
                ) { r ->
                    if (r) {
                        Button(
                            onClick = { haptics.reject(); onStop() },
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                            modifier = Modifier.heightIn(min = ButtonDefaults.MinHeight),
                        ) {
                            Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text("停止")
                        }
                    } else {
                        FilledIconButton(
                            onClick = { haptics.confirm(); onSend() },
                            enabled = canSend,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(
                                if (planMode) Icons.Rounded.Checklist else Icons.Rounded.ArrowUpward,
                                if (planMode) "手順を作成" else "送信",
                            )
                        }
                    }
                }
            }
        }
    }
    Text(
        when {
            planMode -> "Gemma が先に手順を提案し、承諾してから操作します"
            speedMode -> "高速化モード: 内蔵スキルの近道で速く操作します"
            else -> "すべて端末内で処理されます"
        },
        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 8.dp, end = 8.dp),
    )
}
