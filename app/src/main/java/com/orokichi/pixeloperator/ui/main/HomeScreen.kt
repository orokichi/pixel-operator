@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.agent.AgentController
import com.orokichi.pixeloperator.agent.AgentPhase
import com.orokichi.pixeloperator.agent.AgentService
import com.orokichi.pixeloperator.model.ModelSpec
import com.orokichi.pixeloperator.ui.Permissions
import com.orokichi.pixeloperator.ui.components.MorphingBlob
import com.orokichi.pixeloperator.ui.components.ShapeBadge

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
    val runs by app.history.runs.collectAsState()
    val settings by app.settings.flow.collectAsState(initial = null)
    val rev by app.models.revision.collectAsState()
    var goal by rememberSaveable { mutableStateOf("") }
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
                LiveRunCard(onStop = { AgentService.stop(context) }, onOpen = { agent.runId?.let(onOpenRun) }, onDismiss = { AgentController.reset() })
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
                        Button(
                            onClick = { AgentService.start(context, goal.trim()) },
                            enabled = ready && goal.isNotBlank(),
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(8.dp))
                            Text("実行する", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }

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
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LiveRunCard(onStop: () -> Unit, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val s by AgentController.state.collectAsState()
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = if (s.active) scheme.primaryContainer else scheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.active) LoadingIndicator(Modifier.size(56.dp))
                else ShapeBadge(
                    if (s.phase == AgentPhase.FINISHED) MaterialShapes.Sunny else MaterialShapes.Square, 52.dp,
                    if (s.phase == AgentPhase.FINISHED) scheme.primary else scheme.errorContainer,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.phase.label, style = MaterialTheme.typography.titleLarge)
                    Text(s.goal, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (s.active) {
                Spacer(Modifier.height(14.dp))
                LinearWavyProgressIndicator(
                    progress = { if (s.maxSteps > 0) s.step.toFloat() / s.maxSteps else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "ステップ ${s.step}/${s.maxSteps}" + (s.currentTool?.let { " · $it" } ?: "") +
                        (if (s.backend.isNotBlank()) " · ${s.backend}" else ""),
                    style = MaterialTheme.typography.labelLarge,
                )
                if (s.streamText.isNotBlank()) {
                    Text(s.streamText, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onStop, shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Icon(Icons.Rounded.Stop, null); Spacer(Modifier.width(8.dp)); Text("停止")
                }
            } else {
                if (s.message.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(s.message, style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.height(14.dp))
                FilledTonalButton(onClick = onDismiss, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                    Text("新しい指示を入力")
                }
            }
        }
    }
}
