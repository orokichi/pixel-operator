@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.orokichi.pixeloperator.MainActivity
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.agent.AgentController
import com.orokichi.pixeloperator.data.RunRecord
import com.orokichi.pixeloperator.data.RunStatus
import com.orokichi.pixeloperator.ui.components.rememberHaptics
import com.orokichi.pixeloperator.ui.theme.JapaneseFamily
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** Scopes for container transforms (run row -> run detail). Null when not inside the shell. */
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNavScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Container transform between any two elements that share [key] across main-shell destinations. */
@Composable
fun Modifier.sharedContainer(key: String, scope: AnimatedVisibilityScope? = null): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val nav = scope ?: LocalNavScope.current ?: return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    return with(shared) {
        this@sharedContainer.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = nav,
            boundsTransform = BoundsTransform { _, _ -> spec },
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}

private const val DEST_CHAT = "chat"
private const val DEST_SETTINGS = "settings"
private const val DEST_RUN = "run:"

/** A chat in the drawer: its runs share a thread id; the first request names it. */
private data class ChatItem(val thread: String, val title: String, val lastAt: Long, val status: RunStatus)

private fun chatsOf(runs: List<RunRecord>): List<ChatItem> =
    runs.groupBy { it.thread }.map { (thread, list) ->
        val first = list.minBy { it.startedAt }
        val last = list.maxBy { it.startedAt }
        ChatItem(thread, first.title.ifBlank { first.goal }, last.startedAt, last.status)
    }.sortedByDescending { it.lastAt }

/**
 * Main shell, laid out like a mobile chat app: the conversation is the main screen; a navigation
 * drawer holds 新しいチャット, the past chats and 設定. Settings and the run log open over the chat.
 */
@Composable
fun MainShell(onRestartSetup: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as PixelOperatorApp
    val runs by app.history.runs.collectAsState()
    val agent by AgentController.state.collectAsState()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val drawer = rememberDrawerState(DrawerValue.Closed)

    var dest by rememberSaveable { mutableStateOf(DEST_CHAT) }
    var thread by rememberSaveable {
        mutableStateOf(AgentController.state.value.threadId.takeIf { AgentController.state.value.active && it.isNotBlank() } ?: UUID.randomUUID().toString())
    }
    var composeRequest by remember { mutableIntStateOf(0) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    var deleteThread by remember { mutableStateOf<String?>(null) }

    fun newChat() {
        if (AgentController.plan.value.threadId == thread) AgentController.cancelPlan()
        thread = UUID.randomUUID().toString()
        dest = DEST_CHAT
        composeRequest++
        scope.launch { drawer.close() }
    }

    // Auto return and notifications: open the chat of the run that just ended.
    val open by MainActivity.openRequest.collectAsState()
    LaunchedEffect(open) {
        val req = open ?: return@LaunchedEffect
        thread = req.thread
        dest = DEST_CHAT
        drawer.close()
        MainActivity.openRequest.value = null
    }

    val runDetail = dest.removePrefix(DEST_RUN).takeIf { dest.startsWith(DEST_RUN) }
    PredictiveBackHandler(enabled = runDetail != null) { progress ->
        try {
            progress.collect { backProgress = it.progress }
            dest = DEST_CHAT
        } catch (e: CancellationException) {
            throw e
        } finally {
            backProgress = 0f
        }
    }
    BackHandler(enabled = dest == DEST_SETTINGS) { dest = DEST_CHAT }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    val chats = chatsOf(runs)
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = dest == DEST_CHAT,
        drawerContent = {
            ModalDrawerSheet(Modifier.widthIn(max = 320.dp)) {
                Column(Modifier.fillMaxHeight()) {
                    Text(
                        "Pixel Operator", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 28.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
                    )
                    NavigationDrawerItem(
                        label = { Text("新しいチャット") },
                        icon = { Icon(Icons.Rounded.AddComment, null) },
                        selected = false,
                        onClick = { haptics.click(); newChat() },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    Text(
                        "履歴", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 4.dp),
                    )
                    if (chats.isEmpty()) {
                        Text(
                            "まだチャットはありません", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 28.dp, top = 8.dp),
                        )
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        val groups = chats.groupBy { dayLabel(it.lastAt) }
                        groups.forEach { (label, list) ->
                            item(key = "h-$label") {
                                Text(
                                    label, style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 28.dp, top = 10.dp, bottom = 4.dp),
                                )
                            }
                            items(list, key = { it.thread }) { c ->
                                ChatRow(
                                    c,
                                    selected = c.thread == thread && dest == DEST_CHAT,
                                    running = agent.active && agent.threadId == c.thread,
                                    onClick = {
                                        haptics.tick()
                                        thread = c.thread
                                        dest = DEST_CHAT
                                        scope.launch { drawer.close() }
                                    },
                                    onDelete = { deleteThread = c.thread },
                                )
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 4.dp))
                    NavigationDrawerItem(
                        label = { Text("設定") },
                        icon = { Icon(Icons.Rounded.Settings, null) },
                        selected = dest == DEST_SETTINGS,
                        onClick = { haptics.click(); dest = DEST_SETTINGS; scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
                    )
                }
            }
        },
    ) {
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedScope provides this) {
                AnimatedContent(
                    targetState = dest,
                    transitionSpec = {
                        val effects = com.orokichi.pixeloperator.ui.theme.AppMotion.defaultEffectsSpec<Float>()
                        val spatial = com.orokichi.pixeloperator.ui.theme.AppMotion.defaultSpatialSpec<IntOffset>()
                        if (targetState != DEST_CHAT) {
                            (fadeIn(effects) + slideInHorizontally(spatial) { it / 10 }) togetherWith fadeOut(effects)
                        } else {
                            fadeIn(effects) togetherWith fadeOut(effects)
                        }
                    },
                    label = "main",
                ) { d ->
                    CompositionLocalProvider(LocalNavScope provides this@AnimatedContent) {
                        when {
                            d == DEST_SETTINGS -> SettingsScreen(onRestartSetup = onRestartSetup, onBack = { dest = DEST_CHAT })
                            d.startsWith(DEST_RUN) -> {
                                val p = backProgress
                                Box(
                                    Modifier.fillMaxSize()
                                        .graphicsLayer {
                                            val s = 1f - 0.1f * p
                                            scaleX = s; scaleY = s
                                        }
                                        .clip(RoundedCornerShape((36 * p).dp)),
                                ) {
                                    RunDetailScreen(runId = d.removePrefix(DEST_RUN), onBack = { dest = DEST_CHAT })
                                }
                            }
                            else -> ChatScreen(
                                thread = thread,
                                onOpenDrawer = { scope.launch { drawer.open() } },
                                onNewChat = { haptics.click(); newChat() },
                                onOpenSettings = { dest = DEST_SETTINGS },
                                onOpenDetail = { id -> dest = DEST_RUN + id },
                                composeRequest = composeRequest,
                            )
                        }
                    }
                }
            }
        }
    }

    ConfirmDialog()

    deleteThread?.let { t ->
        AlertDialog(
            onDismissRequest = { deleteThread = null },
            icon = { Icon(Icons.Rounded.Delete, null) },
            title = { Text("このチャットを削除しますか？") },
            text = { Text("チャットの実行履歴を削除します。元に戻せません。") },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.reject()
                        deleteThread = null
                        if (!(agent.active && agent.threadId == t)) {
                            app.history.deleteThread(t)
                            if (thread == t) thread = UUID.randomUUID().toString()
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("削除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteThread = null }, shapes = ButtonDefaults.shapes()) { Text("キャンセル") }
            },
        )
    }
}

@Composable
private fun ChatRow(c: ChatItem, selected: Boolean, running: Boolean, onClick: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    NavigationDrawerItem(
        label = {
            Text(c.title, fontFamily = JapaneseFamily, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        icon = {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                when {
                    running -> LoadingIndicator(Modifier.size(24.dp))
                    c.status == RunStatus.SUCCESS -> Icon(Icons.Rounded.Check, null, modifier = Modifier.size(20.dp))
                    c.status == RunStatus.STOPPED -> Icon(Icons.Rounded.StopCircle, null, modifier = Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                    else -> Icon(Icons.Rounded.ErrorOutline, null, modifier = Modifier.size(20.dp), tint = scheme.error)
                }
            }
        },
        badge = {
            Box {
                IconButton(onClick = { menu = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.MoreVert, "その他", modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("削除") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        enabled = !running,
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp),
    )
}

/** Risky-action approval while the app is open (the notification has 許可 / 拒否 too). */
@Composable
private fun ConfirmDialog() {
    val agent by AgentController.state.collectAsState()
    val haptics = rememberHaptics()
    val text = agent.confirmText ?: return
    LaunchedEffect(text) { haptics.click() }
    AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Rounded.VerifiedUser, null) },
        title = { Text("操作の確認") },
        text = { Text(text, fontFamily = JapaneseFamily, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            Button(
                onClick = { haptics.confirm(); AgentController.answerConfirm(true) },
                shapes = ButtonDefaults.shapes(),
            ) { Text("許可") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = { haptics.reject(); AgentController.answerConfirm(false) },
                shapes = ButtonDefaults.shapes(),
            ) { Text("拒否") }
        },
    )
}
