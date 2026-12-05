@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.orokichi.pixeloperator.model.DownloadState
import com.orokichi.pixeloperator.model.ModelSpec
import com.orokichi.pixeloperator.model.formatBytes

/**
 * Permission item. Its status shape morphs from a square (missing) into a Cookie9Sided check
 * (granted) with the spatial spring; the container brightens to primaryContainer.
 */
@Composable
fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    extra: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val container by animateColorAsState(
        if (granted) scheme.primaryContainer else scheme.surfaceContainerHigh,
        MaterialTheme.motionScheme.defaultEffectsSpec(), label = "perm",
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = container,
    ) {
        Column(Modifier.padding(16.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MorphingShape(
                    target = if (granted) MaterialShapes.Cookie9Sided else MaterialShapes.Square,
                    size = 40.dp,
                    color = if (granted) scheme.primary else scheme.secondaryContainer,
                ) {
                    Icon(
                        if (granted) Icons.Rounded.Check else icon, null,
                        tint = if (granted) scheme.onPrimary else scheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (granted) "許可済み" else description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (granted) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    )
                }
            }
            AnimatedVisibility(
                !granted,
                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
            ) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { haptics.click(); onAction() }, shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(actionLabel, textAlign = TextAlign.Center) }
                    extra()
                }
            }
        }
    }
}

/** Selectable model card: the badge morphs Clover4Leaf -> Clover8Leaf / Cookie when selected. */
@Composable
fun ModelChoiceCard(
    spec: ModelSpec,
    selected: Boolean,
    recommended: Boolean,
    downloaded: Boolean,
    deviceRamGb: Double,
    onSelect: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val container by animateColorAsState(
        if (selected) scheme.primaryContainer else scheme.surfaceContainer,
        MaterialTheme.motionScheme.defaultEffectsSpec(), label = "model",
    )
    Surface(
        selected = selected,
        onClick = { haptics.tick(); onSelect() },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = container,
        border = if (selected) BorderStroke(2.dp, scheme.primary) else null,
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            MorphingShape(
                target = when {
                    selected && spec == ModelSpec.E2B -> MaterialShapes.Cookie9Sided
                    selected -> MaterialShapes.Clover8Leaf
                    spec == ModelSpec.E2B -> MaterialShapes.Pill
                    else -> MaterialShapes.Clover4Leaf
                },
                size = 40.dp,
                color = if (selected) scheme.primary else scheme.tertiaryContainer,
            ) {
                Icon(Icons.Rounded.Memory, null, tint = if (selected) scheme.onPrimary else scheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.title, style = MaterialTheme.typography.titleMedium)
                    if (recommended) {
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = MaterialTheme.shapes.small, color = scheme.tertiary) {
                            Text(
                                "推奨", Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelMedium, color = scheme.onTertiary,
                            )
                        }
                    }
                }
                Text(spec.tagline, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                val ramWarn = deviceRamGb + 0.5 < spec.recommendedRamGb
                Text(
                    "サイズ ${formatBytes(spec.sizeBytes)} · 推奨 RAM ${spec.recommendedRamGb}GB 以上" +
                        (if (downloaded) " · ダウンロード済み" else ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (ramWarn) scheme.error else scheme.onSurfaceVariant,
                )
                if (ramWarn) {
                    Text(
                        "この端末の RAM は約 %.0fGB です。動作が重くなる可能性があります。".format(deviceRamGb),
                        style = MaterialTheme.typography.labelMedium, color = scheme.error,
                    )
                }
            }
        }
    }
}

/** Download panel: big circular wavy progress with an emphasized percentage, linear wavy bar, pause/resume. */
@Composable
fun DownloadPanel(
    spec: ModelSpec,
    state: DownloadState,
    downloaded: Boolean,
    partialBytes: Long,
    freeBytes: Long,
    requiredBytes: Long,
    onStart: () -> Unit,
    onCancel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val running = state as? DownloadState.Running
    val density = LocalDensity.current
    val thick = with(density) { Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            when {
                downloaded -> MorphingShape(MaterialShapes.Sunny, 72.dp, scheme.primaryContainer) {
                    Icon(Icons.Rounded.Check, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
                }
                running != null -> {
                    val animated by animateFloatAsState(running.fraction, MaterialTheme.motionScheme.slowEffectsSpec(), label = "dl")
                    CircularWavyProgressIndicator(
                        progress = { animated },
                        modifier = Modifier.size(104.dp),
                        stroke = thick,
                        trackStroke = thick,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(running.fraction * 100).toInt()}%", style = MaterialTheme.typography.headlineSmall, color = scheme.primary)
                    }
                }
                else -> MorphingShape(
                    if (state is DownloadState.Failed) MaterialShapes.Slanted else MaterialShapes.Cookie6Sided,
                    72.dp,
                    if (state is DownloadState.Failed) scheme.errorContainer else scheme.secondaryContainer,
                ) {
                    Icon(
                        Icons.Rounded.Download, null,
                        tint = if (state is DownloadState.Failed) scheme.onErrorContainer else scheme.onSecondaryContainer,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            downloaded -> Text("${spec.title} の準備ができました", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            running != null -> {
                Text("ダウンロード中", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Text(
                    "${formatBytes(running.downloaded)} / ${formatBytes(running.total)}",
                    style = MaterialTheme.typography.titleMedium,
                )
                val mbps = running.bytesPerSecond / 1_000_000.0
                val remain = if (running.bytesPerSecond > 0) (running.total - running.downloaded) / running.bytesPerSecond else -1
                Text(
                    "%.1f MB/s".format(mbps) + if (remain >= 0) " · 残り約 ${formatEta(remain)}" else "",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                LinearWavyProgressIndicator(
                    progress = { running.fraction },
                    modifier = Modifier.fillMaxWidth(),
                    amplitude = WavyProgressIndicatorDefaults.indicatorAmplitude,
                )
                Spacer(Modifier.height(16.dp))
                FilledTonalButton(
                    onClick = { haptics.click(); onCancel() }, shapes = ButtonDefaults.shapes(),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("一時停止")
                }
            }
            else -> {
                if (state is DownloadState.Failed) {
                    Text(state.message, style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                    Spacer(Modifier.height(8.dp))
                }
                val enough = freeBytes >= requiredBytes
                Text(
                    "必要な空き容量 ${formatBytes(requiredBytes)} · 空き ${formatBytes(freeBytes)}",
                    style = if (enough) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyMediumEmphasized,
                    color = if (enough) scheme.onSurfaceVariant else scheme.error,
                )
                if (partialBytes > 0) {
                    Text(
                        "${formatBytes(partialBytes)} まで取得済み。続きから再開します。",
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    "Wi-Fi 接続をおすすめします。アプリを閉じてもダウンロードは続きます。",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { haptics.confirm(); onStart() }, enabled = enough, shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(if (partialBytes > 0 || state is DownloadState.Failed) "再開する" else "ダウンロードを開始")
                }
            }
        }
    }
}

fun formatEta(seconds: Long): String = when {
    seconds >= 3600 -> "${seconds / 3600}時間${(seconds % 3600) / 60}分"
    seconds >= 60 -> "${seconds / 60}分"
    else -> "${seconds}秒"
}

@Suppress("unused")
private val arrangementRef = Arrangement.Center
