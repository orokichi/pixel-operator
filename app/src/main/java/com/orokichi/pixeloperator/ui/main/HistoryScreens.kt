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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerifiedUser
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
import com.orokichi.pixeloperator.ui.components.ShapeBadge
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
                Text(run.goal, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(run.goal, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                val (bg, fg) = statusColor(run.status)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = MaterialTheme.shapes.small, color = bg) {
                        Text(run.status.label, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = fg, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "${timeFmt.format(Date(run.startedAt))} · ${run.model}" + if (run.backend.isNotBlank()) " · ${run.backend}" else "",
                        style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
                    )
                    if (run.status == RunStatus.RUNNING) {
                        Spacer(Modifier.width(8.dp)); LoadingIndicator(Modifier.size(28.dp))
                    }
                }
                if (run.summary.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = scheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(run.summary, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge, fontFamily = JapaneseFamily)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("ステップログ", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
            }
            items(run.steps) { s -> StepItem(s) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepItem(s: StepRecord) {
    val scheme = MaterialTheme.colorScheme
    val (icon, color) = when (s.kind) {
        StepKind.MODEL -> Icons.Rounded.Psychology to scheme.tertiaryContainer
        StepKind.TOOL -> Icons.Rounded.TouchApp to scheme.primaryContainer
        StepKind.RESULT -> Icons.Rounded.Check to scheme.surfaceContainerHigh
        StepKind.CONFIRM -> Icons.Rounded.VerifiedUser to scheme.secondaryContainer
        StepKind.ERROR -> Icons.Rounded.ErrorOutline to scheme.errorContainer
        StepKind.INFO -> Icons.Rounded.Info to scheme.surfaceContainerHigh
    }
    Row(verticalAlignment = Alignment.Top) {
        ShapeBadge(if (s.kind == StepKind.TOOL) MaterialShapes.Cookie4Sided else MaterialShapes.Circle, 36.dp, color) {
            Icon(icon, null, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 6.dp)) {
            Text(
                (if (s.index > 0) "#${s.index} " else "") + s.title,
                style = if (s.kind == StepKind.TOOL) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            )
            if (s.detail.isNotBlank()) {
                Text(
                    s.detail, style = MaterialTheme.typography.bodySmall, fontFamily = JapaneseFamily,
                    color = scheme.onSurfaceVariant, maxLines = 12, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
