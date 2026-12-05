@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarDefaults.floatingToolbarVerticalNestedScroll
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.orokichi.pixeloperator.ui.components.rememberHaptics
import kotlin.coroutines.cancellation.CancellationException

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("実行", Icons.Rounded.AutoAwesome),
    HISTORY("履歴", Icons.Rounded.History),
    SETTINGS("設定", Icons.Rounded.Settings),
}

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

@Composable
fun MainShell(onRestartSetup: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var openRun by rememberSaveable { mutableStateOf<String?>(null) }
    var toolbarExpanded by remember { mutableStateOf(true) }
    var composeRequest by remember { mutableIntStateOf(0) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    val haptics = rememberHaptics()

    // Predictive back from the run detail: the page shrinks and rounds while the gesture is held.
    PredictiveBackHandler(enabled = openRun != null) { progress ->
        try {
            progress.collect { backProgress = it.progress }
            openRun = null
        } catch (e: CancellationException) {
            throw e
        } finally {
            backProgress = 0f
        }
    }
    BackHandler(enabled = openRun == null && tab != Tab.HOME) { tab = Tab.HOME }

    val slowSpatial = MaterialTheme.motionScheme.slowSpatialSpec<IntOffset>()
    val fastSpatialSize = MaterialTheme.motionScheme.fastSpatialSpec<IntSize>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    Box(
        Modifier.fillMaxSize().floatingToolbarVerticalNestedScroll(
            expanded = toolbarExpanded,
            onExpand = { toolbarExpanded = true },
            onCollapse = { toolbarExpanded = false },
        ),
    ) {
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedScope provides this) {
                AnimatedContent(
                    targetState = openRun to tab,
                    transitionSpec = {
                        val tabChange = initialState.first == null && targetState.first == null
                        if (tabChange) {
                            val dir = if (targetState.second.ordinal > initialState.second.ordinal) 1 else -1
                            (fadeIn(effects) + slideInVertically(slowSpatial) { dir * it / 16 }) togetherWith fadeOut(effects)
                        } else {
                            fadeIn(effects) togetherWith fadeOut(effects)
                        }
                    },
                    label = "main",
                ) { (run, t) ->
                    CompositionLocalProvider(LocalNavScope provides this@AnimatedContent) {
                        if (run != null) {
                            val p = backProgress
                            Box(
                                Modifier.fillMaxSize()
                                    .graphicsLayer {
                                        val s = 1f - 0.1f * p
                                        scaleX = s; scaleY = s
                                    }
                                    .clip(RoundedCornerShape((36 * p).dp)),
                            ) {
                                RunDetailScreen(runId = run, onBack = { openRun = null })
                            }
                        } else when (t) {
                            Tab.HOME -> HomeScreen(
                                onOpenRun = { openRun = it },
                                onOpenSettings = { tab = Tab.SETTINGS },
                                onOpenHistory = { tab = Tab.HISTORY },
                                composeRequest = composeRequest,
                            )
                            Tab.HISTORY -> HistoryScreen(onOpenRun = { openRun = it })
                            Tab.SETTINGS -> SettingsScreen(onRestartSetup = onRestartSetup)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = openRun == null,
            enter = slideInVertically(slowSpatial) { it } + fadeIn(effects),
            exit = slideOutVertically(slowSpatial) { it } + fadeOut(effects),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .offset(y = -FloatingToolbarDefaults.ScreenOffset),
        ) {
            HorizontalFloatingToolbar(
                expanded = toolbarExpanded,
                floatingActionButton = {
                    FloatingToolbarDefaults.VibrantFloatingActionButton(
                        onClick = {
                            haptics.confirm()
                            tab = Tab.HOME
                            composeRequest++
                        },
                    ) { Icon(Icons.Rounded.Edit, "新しい指示") }
                },
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            ) {
                Tab.entries.forEach { t ->
                    val selected = t == tab
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = {
                            if (!selected) haptics.tick()
                            tab = t
                        },
                        modifier = Modifier.animateContentSize(fastSpatialSize),
                    ) {
                        Icon(t.icon, contentDescription = t.label)
                        AnimatedVisibility(
                            selected,
                            enter = fadeIn(effects) + scaleIn(initialScale = 0.6f),
                            exit = fadeOut(effects) + scaleOut(targetScale = 0.6f),
                        ) {
                            androidx.compose.foundation.layout.Row {
                                Spacer(Modifier.width(8.dp))
                                Text(t.label, style = MaterialTheme.typography.labelLargeEmphasized)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Suppress("unused")
private val keepPadding = Modifier.padding(0.dp)
