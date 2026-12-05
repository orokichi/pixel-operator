@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.onboarding

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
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
import com.orokichi.pixeloperator.ui.components.MorphingShape
import com.orokichi.pixeloperator.ui.components.PermissionRow
import com.orokichi.pixeloperator.ui.components.ShapeBadge
import com.orokichi.pixeloperator.ui.components.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Each page has its own silhouette; the hero shape morphs between them as you move through setup. */
private enum class Page(val shape: RoundedPolygon, val icon: ImageVector?) {
    WELCOME(MaterialShapes.Cookie12Sided, null),
    DEVICE(MaterialShapes.Sunny, Icons.Rounded.Smartphone),
    INTRO(MaterialShapes.Clover4Leaf, Icons.Rounded.Lightbulb),
    MODEL(MaterialShapes.Cookie6Sided, Icons.Rounded.Memory),
    DOWNLOAD(MaterialShapes.Pill, Icons.Rounded.Download),
    PERMISSIONS(MaterialShapes.Gem, Icons.Rounded.Shield),
    TEST(MaterialShapes.Pentagon, Icons.Rounded.PlayArrow),
    DONE(MaterialShapes.SoftBurst, Icons.Rounded.Check),
}

@Composable
fun OnboardingFlow(onFinished: () -> Unit) {
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    var forward by remember { mutableStateOf(true) }
    val page = Page.entries[pageIndex]
    val haptics = rememberHaptics()
    val go: (Int) -> Unit = { delta ->
        forward = delta > 0
        haptics.tick()
        pageIndex = (pageIndex + delta).coerceIn(0, Page.entries.lastIndex)
    }
    BackHandler(enabled = pageIndex > 0 && page != Page.DONE) { go(-1) }
    val scheme = MaterialTheme.colorScheme
    val big = page == Page.WELCOME || page == Page.DONE
    val heroSize by animateDpAsState(if (big) 240.dp else 104.dp, MaterialTheme.motionScheme.slowSpatialSpec(), label = "hero")
    val heroBias by animateFloatAsState(if (big) 0f else -1f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "bias")
    val spin by animateFloatAsState(pageIndex * 45f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "spin")

    Surface(Modifier.fillMaxSize(), color = scheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(page != Page.WELCOME && page != Page.DONE, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                    IconButton(onClick = { go(-1) }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "戻る")
                    }
                }
                if (page != Page.WELCOME) {
                    val p by animateFloatAsState(
                        pageIndex.toFloat() / Page.entries.lastIndex, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "pp",
                    )
                    LinearWavyProgressIndicator(
                        progress = { p },
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text(
                        "${pageIndex}/${Page.entries.lastIndex}",
                        style = MaterialTheme.typography.labelLargeEmphasized, color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            }

            // Persistent hero: one shape that morphs page to page (shape morph + spring size + rotation).
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = if (big) 24.dp else 8.dp),
                contentAlignment = androidx.compose.ui.BiasAlignment(heroBias, 0f),
            ) {
                MorphingShape(
                    target = page.shape,
                    size = heroSize,
                    color = when (page) {
                        Page.WELCOME -> scheme.primaryContainer
                        Page.DONE -> scheme.tertiaryContainer
                        Page.PERMISSIONS, Page.TEST -> scheme.secondaryContainer
                        else -> scheme.primaryContainer
                    },
                    rotation = spin,
                ) {
                    AnimatedContent(
                        targetState = page,
                        transitionSpec = {
                            scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = 0.4f) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) togetherWith
                                scaleOut(targetScale = 0.4f) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
                        },
                        label = "heroIcon",
                    ) { p ->
                        if (p == Page.WELCOME) {
                            Icon(
                                painterResource(R.drawable.ic_launcher_foreground), null,
                                tint = Color.Unspecified, modifier = Modifier.size(heroSize * 0.7f),
                            )
                        } else {
                            Icon(
                                p.icon ?: Icons.Rounded.Check, null,
                                tint = if (p == Page.DONE) scheme.onTertiaryContainer else if (p == Page.PERMISSIONS || p == Page.TEST) scheme.onSecondaryContainer else scheme.onPrimaryContainer,
                                modifier = Modifier.size(heroSize * 0.4f),
                            )
                        }
                    }
                }
            }

            val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(slideSpec) { it * dir / 3 } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec())) togetherWith
                        (slideOutHorizontally(slideSpec) { -it * dir / 3 } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()))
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
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.displaySmallEmphasized)
            Spacer(Modifier.height(8.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            PrimaryButton(primaryLabel, primaryEnabled, onPrimary)
            if (secondaryLabel != null) {
                TextButton(onClick = onSecondary, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) { Text(secondaryLabel) }
            }
        }
    }
}

@Composable
private fun PrimaryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val h = ButtonDefaults.MediumContainerHeight
    Button(
        onClick = { haptics.confirm(); onClick() }, enabled = enabled, shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().height(h),
        contentPadding = ButtonDefaults.contentPaddingFor(h, hasEndIcon = true),
    ) {
        Text(label, style = ButtonDefaults.textStyleFor(h))
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
    }
}

@Composable
private fun WelcomePage(next: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Text("Pixel Operator", style = MaterialTheme.typography.displayMediumEmphasized, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "オンデバイスの Gemma 4 が、\nあなたの代わりに Pixel を操作します。",
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1.4f))
        PrimaryButton("はじめる", true, next)
        Spacer(Modifier.height(8.dp))
    }
}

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
        Surface(shape = MaterialTheme.shapes.extraLargeIncreased, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    AnimatedContent(targetState = checking, label = "chk") { c ->
                        if (c) {
                            ContainedLoadingIndicator(Modifier.size(64.dp))
                        } else {
                            MorphingShape(MaterialShapes.VerySunny, 60.dp, scheme.primary) {
                                Icon(Icons.Rounded.Check, null, tint = scheme.onPrimary)
                            }
                        }
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        if (checking) "確認しています…" else "${Device.modelName} を検出しました",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    Text("メーカー: ${Device.manufacturer}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun UnsupportedDevice() {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ShapeBadge(MaterialShapes.Slanted, 120.dp, scheme.errorContainer) {
            Icon(Icons.Rounded.Smartphone, null, tint = scheme.onErrorContainer, modifier = Modifier.size(48.dp))
        }
        Spacer(Modifier.height(28.dp))
        Text("この端末には対応していません", style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "Pixel Operator は Google Pixel 専用です。\n検出した端末: ${Device.manufacturer} ${Device.modelName}",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = scheme.onSurfaceVariant,
        )
    }
}

private data class Feature(val icon: ImageVector, val shape: RoundedPolygon, val title: String, val body: String)

private val features = listOf(
    Feature(Icons.Rounded.CloudOff, MaterialShapes.Cookie4Sided, "完全オフライン",
        "Gemma 4 は端末内で動きます。画面の内容がインターネットに送られることはありません。"),
    Feature(Icons.Rounded.Visibility, MaterialShapes.Pentagon, "画面を読んで操作",
        "ユーザー補助の仕組みで画面の要素を読み取り、タップ・入力・スクロールを行います。"),
    Feature(Icons.Rounded.PanTool, MaterialShapes.Gem, "ライブアップデートで進行状況",
        "実行中のタスクは通知のライブアップデートに表示されます。考えていること・今の操作・進み具合がひと目でわかり、停止ボタンですぐに止められます。"),
    Feature(Icons.Rounded.Lock, MaterialShapes.Clover4Leaf, "すべて端末内で処理",
        "パスワードなどの機密情報も読み取り・入力できます。処理はすべてこの端末の中だけで行われ、外部に送信されることはありません。"),
    Feature(Icons.Rounded.Shield, MaterialShapes.Arch, "危険な操作は確認",
        "送信・購入・削除などの前に、通知のボタンまたはアプリ内のダイアログで許可を求めます。"),
)

@Composable
private fun IntroPage(next: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    PageScaffold(
        title = "しくみ",
        subtitle = "あなたが目標を伝えると、AI が画面を読み、1 ステップずつ操作します。",
        primaryLabel = "次へ",
        onPrimary = next,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            features.forEachIndexed { i, f ->
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(i, features.size),
                    leadingContent = {
                        ShapeBadge(f.shape, 48.dp, scheme.tertiaryContainer) {
                            Icon(f.icon, null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(22.dp))
                        }
                    },
                    supportingContent = { Text(f.body) },
                ) { Text(f.title, style = MaterialTheme.typography.titleMediumEmphasized) }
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
            Spacer(Modifier.height(12.dp))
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
        Surface(shape = MaterialTheme.shapes.extraLargeIncreased, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.padding(20.dp)) {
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
    val haptics = rememberHaptics()
    LaunchedEffect(all) { if (all) haptics.confirm() }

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
        Spacer(Modifier.height(10.dp))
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
        Spacer(Modifier.height(10.dp))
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
            TextButton(onClick = { Permissions.openAppDetails(context) }, shapes = ButtonDefaults.shapes()) { Text("アプリ情報を開く") }
        }
    }
}

@Composable
private fun TestPage(next: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PixelOperatorApp
    val settings by app.settings.flow.collectAsState(initial = null)
    val rev by app.models.revision.collectAsState()
    val spec = settings?.model ?: ModelSpec.E2B
    val ready = rev >= 0 && app.models.isDownloaded(spec)
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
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
        if (!ready) {
            Text(
                "${spec.title} のダウンロードが終わるとテストできます。",
                style = MaterialTheme.typography.bodyLarge, color = scheme.error,
            )
            Spacer(Modifier.height(12.dp))
        }
        val h = ButtonDefaults.MediumContainerHeight
        Button(
            onClick = {
                haptics.confirm()
                running = true; result = null; stream = ""
                scope.launch {
                    result = SelfTest.run(context) { s -> stream = s }
                    running = false
                    if (result?.modelOk == true) haptics.confirm() else haptics.reject()
                }
            },
            enabled = ready && !running, shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(h),
            contentPadding = ButtonDefaults.contentPaddingFor(h, hasStartIcon = true),
        ) {
            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(h)))
            Spacer(Modifier.width(8.dp))
            Text(if (result == null) "テストを開始" else "もう一度テスト", style = ButtonDefaults.textStyleFor(h))
        }
        Spacer(Modifier.height(16.dp))
        if (running || stream.isNotBlank() || result != null) {
            Surface(shape = MaterialTheme.shapes.extraLargeIncreased, color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            when {
                                running -> LoadingIndicator(Modifier.size(48.dp))
                                result?.modelOk == true -> MorphingShape(MaterialShapes.Sunny, 44.dp, scheme.primary) {
                                    Icon(Icons.Rounded.Check, null, tint = scheme.onPrimary)
                                }
                                else -> MorphingShape(MaterialShapes.Slanted, 44.dp, scheme.errorContainer) {
                                    Icon(Icons.Rounded.Shield, null, tint = scheme.onErrorContainer)
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("Gemma の応答", style = MaterialTheme.typography.titleMediumEmphasized, color = scheme.primary)
                    }
                    Spacer(Modifier.height(10.dp))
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

@Composable
private fun DonePage(onFinished: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Text("準備ができました", style = MaterialTheme.typography.displaySmallEmphasized, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "やりたいことを入力して実行するだけ。\n進行状況は通知のライブアップデートに表示され、いつでも停止できます。",
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1.4f))
        PrimaryButton("はじめる", true, onFinished)
        Spacer(Modifier.height(8.dp))
    }
}
