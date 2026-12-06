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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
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
import com.orokichi.pixeloperator.ui.components.ConnectedChoice
import com.orokichi.pixeloperator.ui.components.DownloadPanel
import com.orokichi.pixeloperator.ui.components.MorphingShape
import com.orokichi.pixeloperator.ui.components.PrivacyNote
import com.orokichi.pixeloperator.ui.components.SectionHeader
import com.orokichi.pixeloperator.ui.components.rememberHaptics
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onRestartSetup: () -> Unit, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val app = context.applicationContext as PixelOperatorApp
    val settings by app.settings.flow.collectAsState(initial = AppSettings())
    val dl by app.models.state.collectAsState()
    val rev by app.models.revision.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    fun update(t: (AppSettings) -> AppSettings) { scope.launch { app.settings.update(t) } }

    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val notif = remember(tick) { Permissions.notificationsGranted(context) }
    val promoted = remember(tick) { Permissions.promotedGranted(context) }
    val a11y = remember(tick) { Permissions.accessibilityGranted(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    var confirmClear by remember { mutableStateOf(false) }

    val spec = settings.model
    val downloaded = rev >= 0 && app.models.isDownloaded(spec)
    val scheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("設定") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る")
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(top = padding.calculateTopPadding())
                .padding(horizontal = 16.dp),
        ) {
            SectionHeader("モデル")
            ConnectedChoice(
                options = ModelSpec.entries.map { it.title.removePrefix("Gemma 4 ") },
                selectedIndex = ModelSpec.entries.indexOf(spec),
                onSelect = { i -> update { it.copy(modelId = ModelSpec.entries[i].id) } },
                icons = ModelSpec.entries.map { Icons.Rounded.Memory },
            )
            Text(
                spec.tagline, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 12.dp),
            )
            Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
                            onClick = { haptics.reject(); scope.launch { LlmRuntime.release(); app.models.delete(spec) } },
                            shapes = ButtonDefaults.shapes(),
                        ) { Text("このモデルを削除（${formatBytes(spec.sizeBytes)} 解放）", textAlign = TextAlign.Center) }
                    }
                }
            }

            SectionHeader("推論バックエンド")
            ConnectedChoice(
                options = BackendPref.entries.map { it.label },
                selectedIndex = BackendPref.entries.indexOf(settings.backend),
                onSelect = { i -> update { it.copy(backend = BackendPref.entries[i]) } },
                icons = listOf(Icons.Rounded.DeveloperBoard, Icons.Rounded.Memory),
            )
            Text(
                "GPU が使えない場合は自動で CPU に切り替わります。" +
                    (LlmRuntime.loaded?.let { " 現在: ${it.backend}" } ?: ""),
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp),
            )

            SectionHeader("ステップ上限")
            var slider by remember { mutableFloatStateOf(settings.stepLimit.toFloat()) }
            LaunchedEffect(settings.stepLimit) { slider = settings.stepLimit.toFloat() }
            Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${slider.toInt()}", style = MaterialTheme.typography.titleLarge, color = scheme.primary)
                        Text(" 操作まで", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
                    }
                    Slider(
                        value = slider,
                        onValueChange = { if (it.toInt() != slider.toInt()) haptics.tick(); slider = it },
                        onValueChangeFinished = { val v = slider.toInt(); update { it.copy(stepLimit = v) } },
                        valueRange = 5f..60f,
                        steps = 10,
                    )
                    Text(
                        "1 回の実行で行う操作の最大数です。超えると自動で停止します。",
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                    )
                }
            }

            SectionHeader("動作")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SwitchItem(
                    0, 6, Icons.Rounded.Shield, MaterialShapes.Gem, "危険な操作の前に確認",
                    "送信・購入・削除などの前に、通知の「許可 / 拒否」ボタンまたはアプリ内のダイアログで確認します。",
                    settings.confirmRisky,
                ) { v -> update { it.copy(confirmRisky = v) } }
                SwitchItem(
                    1, 6, Icons.Rounded.TaskAlt, MaterialShapes.Sunny, "操作ごとに達成を確認",
                    "各操作のあとに目標を達成できたかを Gemma に確かめ、達成していれば自動で終了します。オフにすると少し速くなります。",
                    settings.verifyEachStep,
                ) { v -> update { it.copy(verifyEachStep = v) } }
                SwitchItem(
                    2, 6, Icons.Rounded.LightMode, MaterialShapes.Cookie9Sided, "操作中はスリープしない",
                    "実行中は画面をつけたままにして、画面が消えたりロックされたりしないようにします。終了・停止すると元に戻ります。",
                    settings.keepAwake,
                ) { v -> update { it.copy(keepAwake = v) } }
                SwitchItem(
                    3, 6, Icons.Rounded.Mouse, MaterialShapes.Pill, "操作中にカーソルを表示",
                    "タップやスクロールの位置を仮想マウスカーソルで画面に表示します。表示のみで操作には影響しません。",
                    settings.showCursor,
                ) { v -> update { it.copy(showCursor = v) } }
                SwitchItem(
                    4, 6, Icons.AutoMirrored.Rounded.KeyboardReturn, MaterialShapes.Cookie6Sided, "終わったらアプリに戻る",
                    "実行が終わる（完了・エラー・停止）と Pixel Operator に自動で戻り、結果と回答を表示します。チャット入力欄のチップでも切り替えられます。",
                    settings.returnToApp,
                ) { v -> update { it.copy(returnToApp = v) } }
                SwitchItem(
                    5, 6, Icons.Rounded.Bolt, MaterialShapes.Burst, "高速化モード",
                    "内蔵の操作スキル（Android 16/17 と Google アプリの近道）を使い、画面の読み取りと考える量を減らして速く操作します。各操作のあとの達成確認は省きます。チャット入力欄のチップでも切り替えられます。",
                    settings.speedMode,
                ) { v -> update { it.copy(speedMode = v) } }
            }
            Spacer(Modifier.height(12.dp))
            PrivacyNote()

            SectionHeader("権限")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                PermissionItem(0, 3, Icons.Rounded.Notifications, "通知", "実行状況を通知に表示します。", notif) {
                    runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        .onFailure { Permissions.openNotificationSettings(context) }
                }
                PermissionItem(
                    1, 3, Icons.Rounded.NotificationsActive, "ライブアップデート",
                    if (Permissions.liveUpdatesSupported) "実行中のタスクをステータスバーとロック画面に表示します。" else "この Android では通常の通知で表示します。",
                    notif && promoted,
                ) {
                    if (!notif) {
                        runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                            .onFailure { Permissions.openNotificationSettings(context) }
                    } else Permissions.openPromotionSettings(context)
                }
                PermissionItem(2, 3, Icons.Rounded.Accessibility, "ユーザー補助", "画面の読み取りと操作に使います。", a11y) {
                    Permissions.openAccessibilitySettings(context)
                }
            }
            if (!a11y) {
                TextButton(onClick = { Permissions.openAppDetails(context) }, shapes = ButtonDefaults.shapes()) {
                    Text("制限付き設定を許可（アプリ情報）")
                }
            }

            SectionHeader("その他")
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                ActionItem(0, 2, Icons.Rounded.RestartAlt, "セットアップをやり直す", "最初の案内と権限の設定をもう一度表示します。") {
                    haptics.click(); onRestartSetup()
                }
                ActionItem(1, 2, Icons.Rounded.DeleteSweep, "履歴を消去", "すべての実行履歴を削除します。") {
                    haptics.click(); confirmClear = true
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "Pixel Operator ${BuildConfig.VERSION_NAME}\nモデル: Google Gemma 4（Apache 2.0） / 実行環境: LiteRT-LM\nすべての処理は端末内で行われます。",
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(padding.calculateBottomPadding() + 24.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            icon = { Icon(Icons.Rounded.DeleteSweep, null) },
            title = { Text("履歴を消去しますか？") },
            text = { Text("すべての実行履歴を削除します。元に戻せません。") },
            confirmButton = {
                Button(
                    onClick = { haptics.reject(); confirmClear = false; app.history.clear() },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                ) { Text("消去") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }, shapes = ButtonDefaults.shapes()) { Text("キャンセル") }
            },
        )
    }
}

@Composable
private fun SwitchItem(
    index: Int,
    count: Int,
    icon: ImageVector,
    shape: RoundedPolygon,
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    SegmentedListItem(
        checked = checked,
        onCheckedChange = { haptics.toggle(it); onChange(it) },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = {
            MorphingShape(
                if (checked) shape else MaterialShapes.Square, 40.dp,
                if (checked) scheme.primaryContainer else scheme.surfaceContainerHighest,
            ) {
                Icon(icon, null, tint = if (checked) scheme.onPrimaryContainer else scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        },
        supportingContent = { Text(description) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent = if (checked) {
                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                } else null,
            )
        },
    ) { Text(title, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun PermissionItem(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    onAction: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    SegmentedListItem(
        onClick = { if (!granted) { haptics.click(); onAction() } },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = {
            MorphingShape(
                if (granted) MaterialShapes.Cookie9Sided else MaterialShapes.Square, 40.dp,
                if (granted) scheme.primary else scheme.secondaryContainer,
            ) {
                Icon(
                    if (granted) Icons.Rounded.Check else icon, null,
                    tint = if (granted) scheme.onPrimary else scheme.onSecondaryContainer, modifier = Modifier.size(20.dp),
                )
            }
        },
        supportingContent = { Text(if (granted) "許可済み" else description) },
        trailingContent = if (granted) null else {
            { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }
        },
    ) { Text(title, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun ActionItem(index: Int, count: Int, icon: ImageVector, title: String, description: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = {
            MorphingShape(MaterialShapes.Cookie4Sided, 40.dp, scheme.secondaryContainer) {
                Icon(icon, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
            }
        },
        supportingContent = { Text(description) },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
    ) { Text(title, style = MaterialTheme.typography.titleMedium) }
}
