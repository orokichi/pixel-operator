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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.agent.ActionKind
import com.orokichi.pixeloperator.agent.Humanizer
import com.orokichi.pixeloperator.data.RunRecord
import com.orokichi.pixeloperator.data.RunStatus
import com.orokichi.pixeloperator.data.StepKind
import com.orokichi.pixeloperator.data.StepRecord
import com.orokichi.pixeloperator.ui.components.ActionBadge
import com.orokichi.pixeloperator.ui.components.BreathingShape
import com.orokichi.pixeloperator.ui.components.CollapsibleDetail
import com.orokichi.pixeloperator.ui.components.ConnectedChoice
import com.orokichi.pixeloperator.ui.components.MorphingShape
import com.orokichi.pixeloperator.ui.components.PlanStepRow
import com.orokichi.pixeloperator.ui.components.ReasoningBlock
import com.orokichi.pixeloperator.ui.components.SectionHeader
import com.orokichi.pixeloperator.ui.components.StepState
import com.orokichi.pixeloperator.ui.components.rememberHaptics
import com.orokichi.pixeloperator.ui.theme.JapaneseFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val timeFmt = SimpleDateFormat("M/d HH:mm", Locale.JAPAN)
private val clockFmt = SimpleDateFormat("HH:mm", Locale.JAPAN)
private val dayFmt = SimpleDateFormat("M月d日（E）", Locale.JAPAN)

@Composable
fun statusColor(status: RunStatus): Pair<Color, Color> {
    val s = MaterialTheme.colorScheme
    return when (status) {
        RunStatus.SUCCESS -> s.tertiary to s.onTertiary
        RunStatus.RUNNING -> s.primary to s.onPrimary
        RunStatus.STOPPED -> s.secondaryContainer to s.onSecondaryContainer
        RunStatus.FAILED, RunStatus.LIMIT -> s.errorContainer to s.onErrorContainer
    }
}

fun statusShape(status: RunStatus): RoundedPolygon = when (status) {
    RunStatus.SUCCESS -> MaterialShapes.Sunny
    RunStatus.RUNNING -> MaterialShapes.SoftBurst
    RunStatus.STOPPED -> MaterialShapes.Square
    RunStatus.FAILED, RunStatus.LIMIT -> MaterialShapes.Slanted
}

fun statusIcon(status: RunStatus): ImageVector = when (status) {
    RunStatus.SUCCESS -> Icons.Rounded.Check
    RunStatus.RUNNING -> Icons.Rounded.TouchApp
    RunStatus.STOPPED -> Icons.Rounded.Close
    else -> Icons.Rounded.ErrorOutline
}

/** Segmented list row for a run; its container transforms into the run detail. */
@Composable
fun RunListItem(run: RunRecord, index: Int, count: Int, onClick: () -> Unit) {
    val (bg, fg) = statusColor(run.status)
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.fillMaxWidth().sharedContainer("run-${run.id}"),
        leadingContent = {
            MorphingShape(statusShape(run.status), 44.dp, bg) {
                Icon(statusIcon(run.status), null, tint = fg, modifier = Modifier.size(22.dp))
            }
        },
        supportingContent = {
            Text(
                "${run.status.label} · ${timeFmt.format(Date(run.startedAt))} · ${run.steps.count { it.kind == StepKind.TOOL }} 操作",
                style = MaterialTheme.typography.labelMedium,
            )
        },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
    ) {
        Text(
            run.title.ifBlank { run.goal }, style = MaterialTheme.typography.titleMediumEmphasized,
            fontFamily = JapaneseFamily, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun dayLabel(time: Long): String {
    val now = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = time }
    val sameYear = now.get(Calendar.YEAR) == c.get(Calendar.YEAR)
    val diff = now.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && diff == 0 -> "今日"
        sameYear && diff == 1 -> "昨日"
        else -> dayFmt.format(Date(time))
    }
}

private val filters = listOf("すべて", "完了", "失敗", "停止")

private fun matches(filter: Int, s: RunStatus) = when (filter) {
    1 -> s == RunStatus.SUCCESS
    2 -> s == RunStatus.FAILED || s == RunStatus.LIMIT
    3 -> s == RunStatus.STOPPED
    else -> true
}

@Composable
fun HistoryScreen(onOpenRun: (String) -> Unit) {
    val app = LocalContext.current.applicationContext as PixelOperatorApp
    val runs by app.history.runs.collectAsState()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val shown = runs.filter { matches(filter, it.status) }
    val groups = shown.groupBy { dayLabel(it.startedAt) }.toList()

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("履歴") },
                subtitle = { Text(if (runs.isEmpty()) "まだありません" else "${runs.size} 件の実行") },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 140.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            if (runs.isNotEmpty()) {
                item(key = "filter") {
                    ConnectedChoice(filters, filter, { filter = it }, Modifier.padding(bottom = 4.dp))
                }
            }
            if (shown.isEmpty()) {
                item(key = "empty") {
                    Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            BreathingShape(
                                150.dp, MaterialTheme.colorScheme.secondaryContainer,
                                from = MaterialShapes.Ghostish, to = MaterialShapes.Puffy, periodMs = 3600,
                            ) {
                                Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(48.dp))
                            }
                            Spacer(Modifier.height(20.dp))
                            Text(
                                if (runs.isEmpty()) "まだ実行履歴はありません" else "該当する実行はありません",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                            )
                        }
                    }
                }
            }
            groups.forEach { (label, list) ->
                item(key = "h-$label") { SectionHeader(label) }
                itemsIndexed(list, key = { _, r -> r.id }) { i, r ->
                    RunListItem(r, i, list.size) { onOpenRun(r.id) }
                }
            }
        }
    }
}

@Composable
fun RunDetailScreen(runId: String, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as PixelOperatorApp
    val runs by app.history.runs.collectAsState()
    val run = runs.firstOrNull { it.id == runId }
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize().sharedContainer("run-$runId").nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        run?.let { it.title.ifBlank { it.goal } } ?: "見つかりません",
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                },
                subtitle = run?.let { r ->
                    "${r.status.label} · ${timeFmt.format(Date(r.startedAt))} · ${r.model}" +
                        if (r.backend.isNotBlank()) " · ${r.backend}" else ""
                }?.let { line -> @Composable { Text(line) } },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る")
                    }
                },
                actions = {
                    if (run != null && run.status == RunStatus.RUNNING) {
                        LoadingIndicator(Modifier.size(40.dp))
                    }
                    if (run != null && run.status != RunStatus.RUNNING) {
                        IconButton(onClick = { haptics.click(); confirmDelete = true }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Delete, "削除")
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        if (run == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("見つかりません") }
            return@Scaffold
        }
        val groups = run.steps.groupBy { it.index }.toList()
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 40.dp,
            ),
        ) {
            item(key = "head") {
                if (run.title.isNotBlank() && run.title != run.goal) {
                    Text(
                        run.goal, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant,
                        fontFamily = JapaneseFamily, modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                }
                if (run.summary.isNotBlank()) {
                    val success = run.status == RunStatus.SUCCESS
                    val (bg, fg) = statusColor(run.status)
                    Surface(
                        shape = MaterialTheme.shapes.extraLargeIncreased,
                        color = if (success) scheme.tertiaryContainer else scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
                            MorphingShape(statusShape(run.status), 52.dp, bg) {
                                Icon(statusIcon(run.status), null, tint = fg)
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (success) "結果" else "終了理由",
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                    color = if (success) scheme.onTertiaryContainer else scheme.primary,
                                )
                                Text(
                                    Humanizer.plain(run.summary), style = MaterialTheme.typography.bodyLargeEmphasized,
                                    fontFamily = JapaneseFamily,
                                )
                            }
                        }
                    }
                }
                if (run.plan.isNotEmpty()) {
                    SectionHeader("プラン")
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            run.plan.forEachIndexed { i, p ->
                                PlanStepRow(i, p, if (run.status == RunStatus.SUCCESS) StepState.DONE else StepState.PENDING)
                            }
                        }
                    }
                }
                SectionHeader("ステップ")
            }
            itemsIndexed(groups, key = { _, g -> g.first }) { i, (index, steps) ->
                StepCard(index, steps, last = i == groups.lastIndex)
            }
        }
    }

    if (confirmDelete && run != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, null) },
            title = { Text("この実行を削除しますか？") },
            text = { Text("履歴から削除します。元に戻せません。") },
            confirmButton = {
                Button(
                    onClick = { haptics.reject(); confirmDelete = false; app.history.delete(run.id); onBack() },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                ) { Text("削除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, shapes = ButtonDefaults.shapes()) { Text("キャンセル") }
            },
        )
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

/** One timeline entry: shaped action badge on a connector line, content in a soft container. */
@Composable
private fun StepCard(index: Int, steps: List<StepRecord>, last: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val tools = steps.filter { it.kind == StepKind.TOOL }.map(::toolView)
    val reasoning = steps.filter { it.kind == StepKind.MODEL }
        .joinToString(" ") { Humanizer.reasoning(it.detail, 600) }.trim()
    val events = steps.mapNotNull(::eventView)
    val lead = tools.firstOrNull()?.kind ?: events.firstOrNull()?.kind ?: ActionKind.THINK
    val lineColor = scheme.outlineVariant
    val time = steps.firstOrNull()?.time

    Row(
        Modifier.fillMaxWidth().drawBehind {
            if (!last) {
                val x = 24.dp.toPx()
                drawLine(lineColor, Offset(x, 52.dp.toPx()), Offset(x, size.height + 4.dp.toPx()), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            }
        }.padding(bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ActionBadge(lead, 48.dp, tools.firstOrNull()?.title.orEmpty())
        Spacer(Modifier.width(12.dp))
        Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerLow, modifier = Modifier.weight(1f)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (index > 0) "ステップ $index" else "準備",
                        style = MaterialTheme.typography.labelMediumEmphasized, color = scheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    if (time != null) Text(clockFmt.format(Date(time)), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                if (tools.isEmpty()) {
                    Text(
                        events.firstOrNull()?.title ?: if (reasoning.isNotEmpty()) "考え中" else "",
                        style = MaterialTheme.typography.titleMediumEmphasized, fontFamily = JapaneseFamily,
                    )
                } else {
                    tools.forEach { t -> Text(t.title, style = MaterialTheme.typography.titleMediumEmphasized, fontFamily = JapaneseFamily) }
                }
                val rest = if (tools.isEmpty()) events.drop(1) else events
                val firstDetail = if (tools.isEmpty()) events.firstOrNull()?.detail.orEmpty() else ""
                if (firstDetail.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    if (events.firstOrNull()?.kind == ActionKind.ERROR) CollapsibleDetail(firstDetail)
                    else Text(firstDetail, style = MaterialTheme.typography.bodySmall, fontFamily = JapaneseFamily, color = scheme.onSurfaceVariant)
                }
                rest.forEach { e ->
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        ActionBadge(e.kind, 28.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f).padding(top = 4.dp)) {
                            Text(
                                e.title, style = MaterialTheme.typography.bodyMedium, fontFamily = JapaneseFamily,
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
}
