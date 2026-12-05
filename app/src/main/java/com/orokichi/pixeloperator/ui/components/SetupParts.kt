@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.orokichi.pixeloperator.model.DownloadState
import com.orokichi.pixeloperator.model.ModelSpec
import com.orokichi.pixeloperator.model.formatBytes

/** A permission row whose icon morphs into a check with a bouncy spring once granted. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (granted) scheme.primaryContainer else scheme.surfaceContainerHigh,
        ),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val pop by animateFloatAsState(
                    targetValue = if (granted) 1f else 0.92f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessLow),
                    label = "pop",
                )
                AnimatedContent(
                    targetState = granted,
                    transitionSpec = { (scaleIn(initialScale = 0.4f) + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                    label = "granted",
                ) { ok ->
                    ShapeBadge(
                        polygon = if (ok) MaterialShapes.Cookie9Sided else MaterialShapes.Square,
                        size = 52.dp,
                        color = if (ok) scheme.primary else scheme.secondaryContainer,
                        modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop },
                    ) {
                        Icon(
                            if (ok) Icons.Rounded.Check else icon, null,
                            tint = if (ok) scheme.onPrimary else scheme.onSecondaryContainer,
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (granted) "許可済み" else description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (granted) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    )
                }
            }
            if (!granted) {
                Spacer(Modifier.height(14.dp))
                FilledTonalButton(
                    onClick = onAction, shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(actionLabel) }
                extra()
            }
        }
    }
}

/** Selectable model card. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val scale by animateFloatAsState(
        if (selected) 1f else 0.97f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "s",
    )
    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale },
        shape = if (selected) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.large,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainer,
        border = if (selected) BorderStroke(2.dp, scheme.primary) else null,
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(
                if (spec == ModelSpec.E2B) MaterialShapes.Clover4Leaf else MaterialShapes.Clover8Leaf,
                56.dp,
                if (selected) scheme.primary else scheme.tertiaryContainer,
            ) {
                Icon(Icons.Rounded.Memory, null, tint = if (selected) scheme.onPrimary else scheme.onTertiaryContainer)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.title, style = MaterialTheme.typography.titleLarge)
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

/** Download progress panel with a large wavy indicator. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    val running = state as? DownloadState.Running
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            when {
                downloaded -> MorphingBlob(200.dp, scheme.primaryContainer, from = MaterialShapes.Cookie12Sided, to = MaterialShapes.Sunny) {
                    Icon(Icons.Rounded.Check, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(72.dp))
                }
                running != null -> {
                    CircularWavyProgressIndicator(progress = { running.fraction }, modifier = Modifier.size(200.dp))
                    Text(
                        "${(running.fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.displayMedium,
                    )
                }
                else -> MorphingBlob(190.dp, scheme.secondaryContainer, from = MaterialShapes.Pill, to = MaterialShapes.Cookie6Sided) {
                    Icon(Icons.Rounded.Download, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(64.dp))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        when {
            downloaded -> Text("${spec.title} の準備ができました", style = MaterialTheme.typography.titleLarge)
            running != null -> {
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
                LinearWavyProgressIndicator(progress = { running.fraction }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) { Text("一時停止") }
            }
            else -> {
                if (state is DownloadState.Failed) {
                    Text(state.message, style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                    Spacer(Modifier.height(8.dp))
                }
                val enough = freeBytes >= requiredBytes
                Text(
                    "必要な空き容量 ${formatBytes(requiredBytes)} · 空き ${formatBytes(freeBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (enough) scheme.onSurfaceVariant else scheme.error,
                    fontWeight = if (enough) FontWeight.Normal else FontWeight.SemiBold,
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
                    onClick = onStart, enabled = enough, shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Icon(Icons.Rounded.Download, null)
                    Spacer(Modifier.width(8.dp))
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

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier.padding(top = 8.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun Gap(h: Int) = Spacer(Modifier.height(h.dp))

@Composable
fun RowGap(w: Int) = Spacer(Modifier.width(w.dp))

@Suppress("unused")
private val arrangementRef = Arrangement.Center
