@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.data.RunRecord
import com.orokichi.pixeloperator.data.RunStatus
import com.orokichi.pixeloperator.data.StepKind
import com.orokichi.pixeloperator.data.StepRecord
import com.orokichi.pixeloperator.agent.ActionKind
import com.orokichi.pixeloperator.agent.Humanizer
import com.orokichi.pixeloperator.ui.components.ActionBadge
import com.orokichi.pixeloperator.ui.components.PlanStepRow
import com.orokichi.pixeloperator.ui.components.CollapsibleDetail
import com.orokichi.pixeloperator.ui.components.ReasoningBlock
import com.orokichi.pixeloperator.ui.components.ShapeBadge
import com.orokichi.pixeloperator.ui.components.StepState
import com.orokichi.pixeloperator.ui.theme.JapaneseFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val timeFmt = SimpleDateFormat("M/d HH:mm", Locale.JAPAN)

@Composable
fun statusColor(status: RunStatus): Pair<Color, Color> {
    val s = MaterialTheme.colorScheme
    return when (status) {
        RunStatus.SUCCESS -> s.primary to s.onPrimary
        RunStatus.RUNNING -> s.tertiary to s.onTertiary
        RunStatus.STOPPED -> s.secondaryContainer to s.onSecondaryContainer
        RunStatus.FAILED, RunStatus.LIMIT -> s.errorContainer to s.onErrorContainer
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RunRow(run: RunRecord, onClick: () -> Unit) {
    val (bg, fg) = statusColor(run.status)
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(
                when (run.status) {
                    RunStatus.SUCCESS -> MaterialShapes.Cookie9Sided
                    RunStatus.RUNNING -> MaterialShapes.SoftBurst
                    else -> MaterialShapes.Square
                }, 44.dp, bg,
            ) {
                Icon(
                    when (run.status) {
                        RunStatus.SUCCESS -> Icons.Rounded.Check
                        RunStatus.RUNNING -> Icons.Rounded.TouchApp
                        RunStatus.STOPPED -> Icons.Rounded.Close
                        else -> Icons.Rounded.ErrorOutline
                    }, null, tint = fg, modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(run.title.ifBlank { run.goal }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${run.status.label} · ${timeFmt.format(Date(run.startedAt))} · ${run.steps.count { it.kind == StepKind.TOOL }} 操作",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun HistoryScreen(onOpenRun: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as PixelOperatorApp
    val runs by app.history.runs.collectAsState()
    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("履歴", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(8.dp))
        }
        if (runs.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ShapeBadge(MaterialShapes.Ghostish, 120.dp, MaterialTheme.colorScheme.secondaryContainer)
                        Spacer(Modifier.height(16.dp))
                        Text("まだ実行履歴はありません", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        items(runs, key = { it.id }) { r -> RunRow(r) { onOpenRun(r.id) } }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RunDetailScreen(runId: String, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as PixelOperatorApp
    val runs by app.history.runs.collectAsState()
    val run = runs.firstOrNull { it.id == runId }
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る") }
            Spacer(Modifier.weight(1f))
            if (run != null && run.status != RunStatus.RUNNING) {
                IconButton(onClick = { app.history.delete(run.id); onBack() }) { Icon(Icons.Rounded.Delete, "削除") }
            }
        }
        if (run == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("見つかりません") }
            return@Column
        }
        val groups = run.steps.groupBy { it.index }.toList()
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(run.title.ifBlank { run.goal }, style = MaterialTheme.typography.headlineMedium)
                if (run.title.isNotBlank() && run.title != run.goal) {
                    Spacer(Modifier.height(4.dp))
                    Text(run.goal, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, fontFamily = JapaneseFamily)
                }
                Spacer(Modifier.height(10.dp))
                val (bg, fg) = statusColor(run.status)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = MaterialTheme.shapes.small, color = bg) {
                        Text(run.status.label, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = fg, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "${timeFmt.format(Date(run.startedAt))} · ${run.model}" + if (run.backend.isNotBlank()) " · ${run.backend}" else "",
                        style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (run.status == RunStatus.RUNNING) {
                        Spacer(Modifier.width(8.dp)); LoadingIndicator(Modifier.size(28.dp))
                    }
                }
                if (run.summary.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    val success = run.status == RunStatus.SUCCESS
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = if (success) scheme.primaryContainer else scheme.surfaceContainerHigh),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.Top) {
                            ActionBadge(if (success) ActionKind.FINISH else ActionKind.INFO, 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (success) "結果" else "終了理由", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                                Text(Humanizer.plain(run.summary), style = MaterialTheme.typography.bodyLarge, fontFamily = JapaneseFamily)
                            }
                        }
                    }
                }
                if (run.plan.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("プラン", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            run.plan.forEachIndexed { i, p ->
                                PlanStepRow(i, p, if (run.status == RunStatus.SUCCESS) StepState.DONE else StepState.PENDING)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("ステップ", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(2.dp))
            }
            items(groups, key = { it.first }) { (index, steps) -> StepCard(index, steps) }
        }
    }
}

/** A user-facing line derived from a stored step. Raw tool calls never reach the screen. */
private data class StepView(val kind: ActionKind, val title: String, val detail: String)

private fun toolView(s: StepRecord): StepView {
    ActionKind.of(s.action)?.let { return StepView(it, s.title, "") }
    val legacy = Humanizer.legacy(s.title, s.detail)
    return StepView(legacy?.kind ?: ActionKind.TAP, legacy?.text ?: "操作を実行", "")
}

private fun eventView(s: StepRecord): StepView? = when (s.kind) {
    StepKind.RESULT -> {
        val text = if (s.action.isEmpty() && (s.title.startsWith("ok") || s.title.startsWith("error") || s.title.startsWith("refused") || s.title.startsWith("waited"))) {
            Humanizer.legacyResult(s.title)
        } else s.title
        text?.let { StepView(ActionKind.ERROR, it, "") }
    }
    StepKind.CONFIRM -> StepView(ActionKind.CONFIRM, s.title, Humanizer.plain(s.detail))
    StepKind.CHECK -> StepView(ActionKind.CHECK, s.title, Humanizer.plain(s.detail))
    StepKind.PLAN -> StepView(ActionKind.PLAN, s.title, Humanizer.plain(s.detail, 800))
    StepKind.ERROR -> StepView(ActionKind.ERROR, s.title, Humanizer.plain(s.detail))
    StepKind.INFO -> StepView(
        ActionKind.INFO,
        if (s.title == "文脈を要約") "これまでの流れを要約しました" else s.title,
        if (s.detail.startsWith("トークン数")) "" else Humanizer.plain(s.detail),
    )
    else -> null
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepCard(index: Int, steps: List<StepRecord>) {
    val scheme = MaterialTheme.colorScheme
    val tools = steps.filter { it.kind == StepKind.TOOL }.map(::toolView)
    val reasoning = steps.filter { it.kind == StepKind.MODEL }
        .joinToString(" ") { Humanizer.reasoning(it.detail, 600) }.trim()
    val events = steps.mapNotNull(::eventView)
    val lead = tools.firstOrNull()?.kind ?: events.firstOrNull()?.kind ?: ActionKind.THINK

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActionBadge(lead, 44.dp, tools.firstOrNull()?.title.orEmpty())
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (index > 0) "ステップ $index" else "準備",
                        style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                    )
                    if (tools.isEmpty()) {
                        Text(
                            events.firstOrNull()?.title ?: if (reasoning.isNotEmpty()) "考え中" else "",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    } else {
                        tools.forEach { t -> Text(t.title, style = MaterialTheme.typography.titleMedium, fontFamily = JapaneseFamily) }
                    }
                }
            }
            val rest = if (tools.isEmpty()) events.drop(1) else events
            val firstDetail = if (tools.isEmpty()) events.firstOrNull()?.detail.orEmpty() else ""
            if (firstDetail.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                if (events.firstOrNull()?.kind == ActionKind.ERROR) CollapsibleDetail(firstDetail)
                else Text(firstDetail, style = MaterialTheme.typography.bodySmall, fontFamily = JapaneseFamily, color = scheme.onSurfaceVariant)
            }
            rest.forEach { e ->
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top) {
                    ActionBadge(e.kind, 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).padding(top = 4.dp)) {
                        Text(
                            e.title, style = MaterialTheme.typography.bodyMedium,
                            color = if (e.kind == ActionKind.ERROR) scheme.error else scheme.onSurface,
                        )
                        if (e.detail.isNotBlank()) {
                            if (e.kind == ActionKind.ERROR) CollapsibleDetail(e.detail)
                            else Text(e.detail, style = MaterialTheme.typography.bodySmall, fontFamily = JapaneseFamily, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (reasoning.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                ReasoningBlock(reasoning)
            }
        }
    }
}
