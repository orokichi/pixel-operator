@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.orokichi.pixeloperator.BuildConfig
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.data.AppSettings
import com.orokichi.pixeloperator.data.BackendPref
import com.orokichi.pixeloperator.llm.LlmRuntime
import com.orokichi.pixeloperator.model.DownloadState
import com.orokichi.pixeloperator.model.ModelSpec
import com.orokichi.pixeloperator.model.formatBytes
import com.orokichi.pixeloperator.ui.Permissions
import com.orokichi.pixeloperator.ui.components.DownloadPanel
import com.orokichi.pixeloperator.ui.components.PermissionRow
import com.orokichi.pixeloperator.ui.components.PrivacyNote
import com.orokichi.pixeloperator.ui.components.SectionTitle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(onRestartSetup: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PixelOperatorApp
    val settings by app.settings.flow.collectAsState(initial = AppSettings())
    val dl by app.models.state.collectAsState()
    val rev by app.models.revision.collectAsState()
    val scope = rememberCoroutineScope()
    fun update(t: (AppSettings) -> AppSettings) { scope.launch { app.settings.update(t) } }

    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val notif = remember(tick) { Permissions.notificationsGranted(context) }
    val promoted = remember(tick) { Permissions.promotedGranted(context) }
    val a11y = remember(tick) { Permissions.accessibilityGranted(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    val spec = settings.model
    val downloaded = rev >= 0 && app.models.isDownloaded(spec)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text("設定", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(16.dp))

        SectionTitle("モデル")
        ConnectedChoice(
            options = ModelSpec.entries.map { it.title },
            selectedIndex = ModelSpec.entries.indexOf(spec),
            onSelect = { i -> update { it.copy(modelId = ModelSpec.entries[i].id) } },
        )
        Spacer(Modifier.height(8.dp))
        Text(spec.tagline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                DownloadPanel(
                    spec = spec,
                    state = if ((dl as? DownloadState.Running)?.model == spec || (dl as? DownloadState.Failed)?.model == spec) dl else DownloadState.Idle,
                    downloaded = downloaded,
                    partialBytes = app.models.partialBytes(spec),
                    freeBytes = app.models.freeBytes(),
                    requiredBytes = app.models.requiredBytes(spec),
                    onStart = { app.models.startDownload(spec) },
                    onCancel = { app.models.cancelDownload() },
                )
                if (downloaded) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch { LlmRuntime.release(); app.models.delete(spec) }
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text("このモデルを削除（${formatBytes(spec.sizeBytes)} 解放）") }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("推論バックエンド")
        ConnectedChoice(
            options = BackendPref.entries.map { it.label },
            selectedIndex = BackendPref.entries.indexOf(settings.backend),
            onSelect = { i -> update { it.copy(backend = BackendPref.entries[i]) } },
        )
        Text(
            "GPU が使えない場合は自動で CPU に切り替わります。" +
                (LlmRuntime.loaded?.let { " 現在: ${it.backend}" } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )

        Spacer(Modifier.height(20.dp))
        SectionTitle("ステップ上限: ${settings.stepLimit}")
        var slider by remember { mutableFloatStateOf(settings.stepLimit.toFloat()) }
        LaunchedEffect(settings.stepLimit) { slider = settings.stepLimit.toFloat() }
        Slider(
            value = slider,
            onValueChange = { slider = it },
            onValueChangeFinished = { val v = slider.toInt(); update { it.copy(stepLimit = v) } },
            valueRange = 5f..60f,
            steps = 10,
        )
        Text(
            "1 回の実行で行う操作の最大数です。超えると自動で停止します。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(20.dp))
        SectionTitle("安全")
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("危険な操作の前に確認", style = MaterialTheme.typography.titleMedium)
                Text(
                    "送信・購入・削除などの前に、通知の「許可 / 拒否」ボタンまたはアプリ内のダイアログで確認します。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = settings.confirmRisky, onCheckedChange = { v -> update { it.copy(confirmRisky = v) } })
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("操作ごとに達成を確認", style = MaterialTheme.typography.titleMedium)
                Text(
                    "各操作のあとに目標を達成できたかを Gemma に確かめ、達成していれば自動で終了します。オフにすると少し速くなります。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = settings.verifyEachStep, onCheckedChange = { v -> update { it.copy(verifyEachStep = v) } })
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("操作中はスリープしない", style = MaterialTheme.typography.titleMedium)
                Text(
                    "実行中は画面をつけたままにして、画面が消えたりロックされたりしないようにします。終了・停止すると元に戻ります。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = settings.keepAwake, onCheckedChange = { v -> update { it.copy(keepAwake = v) } })
        }
        Spacer(Modifier.height(12.dp))
        PrivacyNote()

        Spacer(Modifier.height(20.dp))
        SectionTitle("権限")
        PermissionRow(Icons.Rounded.Notifications, "通知", "実行状況を通知に表示します。", notif, "通知を許可", {
            runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                .onFailure { Permissions.openNotificationSettings(context) }
        })
        Spacer(Modifier.height(10.dp))
        PermissionRow(
            Icons.Rounded.NotificationsActive, "ライブアップデート",
            if (Permissions.liveUpdatesSupported) "実行中のタスクをステータスバーとロック画面に表示します。" else "この Android では通常の通知で表示します。",
            notif && promoted, "許可する", {
                if (!notif) {
                    runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        .onFailure { Permissions.openNotificationSettings(context) }
                } else Permissions.openPromotionSettings(context)
            },
        )
        Spacer(Modifier.height(10.dp))
        PermissionRow(Icons.Rounded.Accessibility, "ユーザー補助", "画面の読み取りと操作に使います。", a11y, "ユーザー補助を開く", {
            Permissions.openAccessibilitySettings(context)
        }) {
            TextButton(onClick = { Permissions.openAppDetails(context) }) { Text("制限付き設定を許可（アプリ情報）") }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("その他")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRestartSetup, shapes = ButtonDefaults.shapes()) { Text("セットアップをやり直す") }
            OutlinedButton(onClick = { app.history.clear() }, shapes = ButtonDefaults.shapes()) { Text("履歴を消去") }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Pixel Operator ${BuildConfig.VERSION_NAME}\nモデル: Google Gemma 4（Apache 2.0） / 実行環境: LiteRT-LM\nすべての処理は端末内で行われます。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(140.dp))
    }
}

/** Material 3 Expressive connected button group (single choice). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConnectedChoice(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, label ->
            ToggleButton(
                checked = index == selectedIndex,
                onCheckedChange = { onSelect(index) },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(label) }
        }
    }
}
