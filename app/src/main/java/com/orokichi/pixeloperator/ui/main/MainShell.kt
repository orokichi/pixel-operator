@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("実行", Icons.Rounded.AutoAwesome),
    HISTORY("履歴", Icons.Rounded.History),
    SETTINGS("設定", Icons.Rounded.Settings),
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainShell(onRestartSetup: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var openRun by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = openRun != null) { openRun = null }
    BackHandler(enabled = openRun == null && tab != Tab.HOME) { tab = Tab.HOME }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = openRun to tab,
            transitionSpec = {
                (fadeIn() + slideInVertically { it / 12 }) togetherWith fadeOut()
            },
            label = "main",
        ) { (run, t) ->
            if (run != null) {
                RunDetailScreen(runId = run, onBack = { openRun = null })
            } else when (t) {
                Tab.HOME -> HomeScreen(onOpenRun = { openRun = it }, onOpenSettings = { tab = Tab.SETTINGS })
                Tab.HISTORY -> HistoryScreen(onOpenRun = { openRun = it })
                Tab.SETTINGS -> SettingsScreen(onRestartSetup = onRestartSetup)
            }
        }

        AnimatedVisibility(
            visible = openRun == null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            val sizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
            HorizontalFloatingToolbar(
                expanded = true,
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            ) {
                Tab.entries.forEach { t ->
                    val selected = t == tab
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = { tab = t },
                        modifier = Modifier.animateContentSize(sizeSpec),
                    ) {
                        Icon(t.icon, contentDescription = t.label)
                        if (selected) {
                            Spacer(Modifier.width(8.dp))
                            Text(t.label)
                        }
                    }
                }
            }
        }
    }
}
