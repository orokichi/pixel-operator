@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.onboarding

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.R
import com.orokichi.pixeloperator.llm.SelfTest
import com.orokichi.pixeloperator.llm.SelfTestResult
import com.orokichi.pixeloperator.model.DownloadState
import com.orokichi.pixeloperator.model.ModelSpec
import com.orokichi.pixeloperator.ui.Device
import com.orokichi.pixeloperator.ui.Permissions
import com.orokichi.pixeloperator.ui.components.DownloadPanel
import com.orokichi.pixeloperator.ui.components.ModelChoiceCard
import com.orokichi.pixeloperator.ui.components.MorphingBlob
import com.orokichi.pixeloperator.ui.components.PermissionRow
import com.orokichi.pixeloperator.ui.components.ShapeBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Page { WELCOME, DEVICE, INTRO, MODEL, DOWNLOAD, PERMISSIONS, TEST, DONE }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingFlow(onFinished: () -> Unit) {
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    var forward by remember { mutableStateOf(true) }
    val page = Page.entries[pageIndex]
    val go: (Int) -> Unit = { delta ->
        forward = delta > 0
        pageIndex = (pageIndex + delta).coerceIn(0, Page.entries.lastIndex)
    }
    BackHandler(enabled = pageIndex > 0 && page != Page.DONE) { go(-1) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (page != Page.WELCOME) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { go(-1) }, enabled = page != Page.DONE) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る")
                    }
                    LinearWavyProgressIndicator(
                        progress = { pageIndex.toFloat() / Page.entries.lastIndex },
                        modifier = Modifier.weight(1f).padding(end = 20.dp),
                    )
                }
            }
            val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(slideSpec) { it * dir / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally(slideSpec) { -it * dir / 3 } + fadeOut())
                },
                modifier = Modifier.weight(1f),
                label = "page",
            ) { p ->
                when (p) {
                    Page.WELCOME -> WelcomePage { go(1) }
                    Page.DEVICE -> DevicePage { go(1) }
                    Page.INTRO -> IntroPage { go(1) }
                    Page.MODEL -> ModelPage { go(1) }
                    Page.DOWNLOAD -> DownloadPage { go(1) }
                    Page.PERMISSIONS -> PermissionsPage { go(1) }
                    Page.TEST -> TestPage { go(1) }
                    Page.DONE -> DonePage(onFinished)
                }
            }
        }
    }
}

@Composable
private fun PageScaffold(
    title: String,
    subtitle: String,
    primaryLabel: String,
    primaryEnabled: Boolean = true,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(8.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            PrimaryButton(primaryLabel, primaryEnabled, onPrimary)
            if (secondaryLabel != null) {
                TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth()) { Text(secondaryLabel) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PrimaryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().height(64.dp),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WelcomePage(next: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        MorphingBlob(
            size = 260.dp, color = scheme.primaryContainer,
            from = MaterialShapes.Cookie12Sided, to = MaterialShapes.Flower, periodMs = 3200,
        ) {
            Box(Modifier.size(170.dp)) {
                Icon(
                    painterResource(R.drawable.ic_launcher_foreground), null,
                    tint = androidx.compose.ui.graphics.Color.Unspecified, modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(40.dp))
        Text("Pixel Operator", style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "オンデバイスの Gemma 4 が、\nあなたの代わりに Pixel を操作します。",
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        PrimaryButton("はじめる", true, next)
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DevicePage(next: () -> Unit) {
    var checking by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1400); checking = false }
    val scheme = MaterialTheme.colorScheme
    val ok = Device.isPixel

    if (!checking && !ok) {
        UnsupportedDevice()
        return
    }
    PageScaffold(
        title = "端末を確認",
        subtitle = "Pixel Operator は Google Pixel 専用に最適化されています。",
        primaryLabel = "次へ",
        primaryEnabled = !checking && ok,
        onPrimary = next,
    ) {
        Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
            AnimatedContent(targetState = checking, label = "chk") { c ->
                if (c) {
                    LoadingIndicator(Modifier.size(140.dp))
                } else {
                    MorphingBlob(200.dp, scheme.primary, from = MaterialShapes.Sunny, to = MaterialShapes.VerySunny) {
                        Icon(Icons.Rounded.Smartphone, null, tint = scheme.onPrimary, modifier = Modifier.size(72.dp))
                    }
                }
            }
        }
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(if (checking) "確認しています…" else "${Device.modelName} を検出しました", style = MaterialTheme.typography.titleLarge)
                Text(
                    "メーカー: ${Device.manufacturer}",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UnsupportedDevice() {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ShapeBadge(MaterialShapes.Slanted, 180.dp, scheme.errorContainer) {
            Icon(Icons.Rounded.Smartphone, null, tint = scheme.onErrorContainer, modifier = Modifier.size(64.dp))
        }
        Spacer(Modifier.height(32.dp))
        Text("この端末には対応していません", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "Pixel Operator は Google Pixel 専用です。\n検出した端末: ${Device.manufacturer} ${Device.modelName}",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun IntroPage(next: () -> Unit) {
    PageScaffold(
        title = "しくみ",
        subtitle = "あなたが目標を伝えると、AI が画面を読み、1 ステップずつ操作します。",
        primaryLabel = "次へ",
        onPrimary = next,
    ) {
        FeatureCard(Icons.Rounded.CloudOff, MaterialShapes.Cookie4Sided, "完全オフライン",
            "Gemma 4 は端末内で動きます。画面の内容がインターネットに送られることはありません。")
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.Visibility, MaterialShapes.Pentagon, "画面を読んで操作",
            "ユーザー補助の仕組みで画面の要素を読み取り、タップ・入力・スクロールを行います。")
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.PanTool, MaterialShapes.Gem, "ライブアップデートで進行状況",
            "実行中のタスクは通知のライブアップデートに表示されます。考えていること・今の操作・進み具合がひと目でわかり、停止ボタンですぐに止められます。")
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.Lock, MaterialShapes.Clover4Leaf, "すべて端末内で処理",
            "パスワードなどの機密情報も読み取り・入力できます。処理はすべてこの端末の中だけで行われ、外部に送信されることはありません。")
        Spacer(Modifier.height(12.dp))
        FeatureCard(Icons.Rounded.Shield, MaterialShapes.Arch, "危険な操作は確認",
            "送信・購入・削除などの前に、通知のボタンまたはアプリ内のダイアログで許可を求めます。")
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FeatureCard(icon: ImageVector, shape: androidx.graphics.shapes.RoundedPolygon, title: String, body: String) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeBadge(shape, 56.dp, scheme.tertiaryContainer) {
                Icon(icon, null, tint = scheme.onTertiaryContainer)
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ModelPage(next: () -> Unit) {
    val app = LocalContext.current.applicationContext as PixelOperatorApp
    val settings by app.settings.flow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val ram = remember { app.models.totalRamGb() }
    val rev by app.models.revision.collectAsState()
    val selected = settings?.model ?: ModelSpec.E2B

    PageScaffold(
        title = "モデルを選ぶ",
        subtitle = "あとから設定で変更できます。迷ったら E2B がおすすめです。",
        primaryLabel = "このモデルにする",
        onPrimary = next,
    ) {
        ModelSpec.entries.forEach { spec ->
            ModelChoiceCard(
                spec = spec,
                selected = spec == selected,
                recommended = spec == ModelSpec.E2B,
                downloaded = rev >= 0 && app.models.isDownloaded(spec),
                deviceRamGb = ram,
                onSelect = { scope.launch { app.settings.update { it.copy(modelId = spec.id) } } },
            )
            Spacer(Modifier.height(14.dp))
        }
        Text(
            "どちらも Google の Gemma 4（Apache 2.0）を LiteRT-LM 形式にしたものです。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DownloadPage(next: () -> Unit) {
    val app = LocalContext.current.applicationContext as PixelOperatorApp
    val settings by app.settings.flow.collectAsState(initial = null)
    val state by app.models.state.collectAsState()
    val rev by app.models.revision.collectAsState()
    val spec = settings?.model ?: ModelSpec.E2B
    val downloaded = rev >= 0 && (app.models.isDownloaded(spec) || (state as? DownloadState.Done)?.model == spec)
    val running = state is DownloadState.Running

    PageScaffold(
        title = "ダウンロード",
        subtitle = "${spec.title} を端末に保存します。一度だけ必要です。",
        primaryLabel = if (downloaded) "次へ" else if (running) "バックグラウンドで続けて次へ" else "あとで",
        onPrimary = next,
    ) {
        DownloadPanel(
            spec = spec,
            state = state,
            downloaded = downloaded,
            partialBytes = app.models.partialBytes(spec),
            freeBytes = app.models.freeBytes(),
            requiredBytes = app.models.requiredBytes(spec),
            onStart = { app.models.startDownload(spec) },
            onCancel = { app.models.cancelDownload() },
        )
    }
}

@Composable
private fun PermissionsPage(next: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    // Poll briefly as well, because some settings screens return without a resume.
    LaunchedEffect(Unit) { while (true) { delay(1500); tick++ } }
    val notif = remember(tick) { Permissions.notificationsGranted(context) }
    val promoted = remember(tick) { Permissions.promotedGranted(context) }
    val a11y = remember(tick) { Permissions.accessibilityGranted(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val all = notif && a11y

    PageScaffold(
        title = "権限の設定",
        subtitle = "通知とユーザー補助の許可が必要です。ライブアップデートの許可もおすすめです。設定画面から戻ると自動で反映されます。",
        primaryLabel = if (all) "次へ" else "すべて許可すると次へ進めます",
        primaryEnabled = all,
        onPrimary = next,
        secondaryLabel = if (!all) "あとで設定する" else null,
        onSecondary = next,
    ) {
        PermissionRow(
            icon = Icons.Rounded.Notifications, title = "通知",
            description = "ダウンロードの進み具合と、実行中のタスク・操作の確認を通知で表示します。",
            granted = notif, actionLabel = "通知を許可",
            onAction = {
                runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    .onFailure { Permissions.openNotificationSettings(context) }
            },
        )
        Spacer(Modifier.height(12.dp))
        PermissionRow(
            icon = Icons.Rounded.NotificationsActive, title = "ライブアップデート",
            description = if (Permissions.liveUpdatesSupported) {
                "実行中のタスクをステータスバーのチップとロック画面に常に表示します（Android 16 以降）。"
            } else {
                "この Android バージョンでは通常の通知で進行状況を表示します。設定は不要です。"
            },
            granted = notif && promoted, actionLabel = "許可する",
            onAction = {
                if (!notif) {
                    runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        .onFailure { Permissions.openNotificationSettings(context) }
                } else {
                    Permissions.openPromotionSettings(context)
                }
            },
        ) {
            if (Permissions.liveUpdatesSupported && notif && !promoted) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "開いた画面で「ライブアップデート」（または「プロモート通知を許可」）をオンにしてください。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        PermissionRow(
            icon = Icons.Rounded.Accessibility, title = "ユーザー補助",
            description = "画面を読み取り、タップや入力を行うために使います。",
            granted = a11y, actionLabel = "ユーザー補助を開く",
            onAction = { Permissions.openAccessibilitySettings(context) },
        ) {
            Spacer(Modifier.height(10.dp))
            Text(
                "「制限付き設定」と表示されて有効にできない場合: アプリ情報 → 右上のメニュー → 「制限付き設定を許可」をタップしてから、もう一度お試しください。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { Permissions.openAppDetails(context) }) { Text("アプリ情報を開く") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TestPage(next: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PixelOperatorApp
    val settings by app.settings.flow.collectAsState(initial = null)
    val rev by app.models.revision.collectAsState()
    val spec = settings?.model ?: ModelSpec.E2B
    val ready = rev >= 0 && app.models.isDownloaded(spec)
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var stream by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<SelfTestResult?>(null) }
    val scheme = MaterialTheme.colorScheme

    PageScaffold(
        title = "テスト実行",
        subtitle = "モデルの読み込みと画面の読み取りを確認します。初回は読み込みに少し時間がかかります。",
        primaryLabel = if (result?.modelOk == true) "次へ" else "スキップして次へ",
        primaryEnabled = !running,
        onPrimary = next,
    ) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            when {
                running -> LoadingIndicator(Modifier.size(150.dp))
                result?.modelOk == true -> MorphingBlob(180.dp, scheme.primary, from = MaterialShapes.Cookie9Sided, to = MaterialShapes.Burst) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = scheme.onPrimary, modifier = Modifier.size(64.dp))
                }
                else -> ShapeBadge(MaterialShapes.Cookie6Sided, 170.dp, scheme.secondaryContainer) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(64.dp))
                }
            }
        }
        if (!ready) {
            Text(
                "${spec.title} のダウンロードが終わるとテストできます。",
                style = MaterialTheme.typography.bodyLarge, color = scheme.error,
            )
        }
        Button(
            onClick = {
                running = true; result = null; stream = ""
                scope.launch {
                    result = SelfTest.run(context) { s -> stream = s }
                    running = false
                }
            },
            enabled = ready && !running, shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text(if (result == null) "テストを開始" else "もう一度テスト") }
        Spacer(Modifier.height(16.dp))
        if (stream.isNotBlank() || result != null) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text("Gemma の応答", style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                    Text(stream.ifBlank { "…" }, style = MaterialTheme.typography.bodyLarge)
                    result?.let { r ->
                        Spacer(Modifier.height(12.dp))
                        if (r.modelOk) {
                            Text(
                                "バックエンド: ${r.backend} · 読み込み %.1f 秒 · 約 %.1f トークン/秒".format(r.loadSeconds, r.tokensPerSecond),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        } else {
                            Text("モデルエラー: ${r.error}", style = MaterialTheme.typography.labelLarge, color = scheme.error)
                        }
                        Text(
                            if (r.screenOk) "画面の読み取り: OK（${r.screenNodes} 要素）" else "画面の読み取り: ユーザー補助が無効です",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (r.screenOk) scheme.onSurface else scheme.error,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DonePage(onFinished: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        MorphingBlob(240.dp, scheme.tertiaryContainer, from = MaterialShapes.SoftBurst, to = MaterialShapes.Cookie12Sided, periodMs = 1800) {
            Text("OK", style = MaterialTheme.typography.displayLarge, color = scheme.onTertiaryContainer)
        }
        Spacer(Modifier.height(36.dp))
        Text("準備ができました", style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "やりたいことを入力して実行するだけ。\n進行状況は通知のライブアップデートに表示され、いつでも停止できます。",
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        PrimaryButton("はじめる", true, onFinished)
        Spacer(Modifier.height(8.dp))
    }
}
