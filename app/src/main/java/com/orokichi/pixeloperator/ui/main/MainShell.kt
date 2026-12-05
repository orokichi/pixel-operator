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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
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

    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val slowSpatial = MaterialTheme.motionScheme.slowSpatialSpec<IntOffset>()

    Scaffold(
        bottomBar = {
            // Standard navigation bar: icon + full label for every destination, always visible.
            if (openRun == null) {
                ShortNavigationBar {
                    Tab.entries.forEach { t ->
                        val selected = t == tab
                        ShortNavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) haptics.tick()
                                if (selected && t == Tab.HOME) composeRequest++
                                tab = t
                            },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding()).consumeWindowInsets(PaddingValues(bottom = inner.calculateBottomPadding()))) {
            SharedTransitionLayout {
                CompositionLocalProvider(LocalSharedScope provides this) {
                    AnimatedContent(
                        targetState = openRun to tab,
                        transitionSpec = {
                            val tabChange = initialState.first == null && targetState.first == null
                            if (tabChange) {
                                val dir = if (targetState.second.ordinal > initialState.second.ordinal) 1 else -1
                                (fadeIn(effects) + slideInVertically(slowSpatial) { dir * it / 24 }) togetherWith fadeOut(effects)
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
        }
    }
}

