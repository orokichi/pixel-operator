@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orokichi.pixeloperator.agent.AgentPhase
import com.orokichi.pixeloperator.agent.AgentUiState
import com.orokichi.pixeloperator.ui.components.ShapeBadge
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OverlayPill(
    stateFlow: StateFlow<AgentUiState>,
    onStop: () -> Unit,
    onConfirm: (Boolean) -> Unit,
    onDrag: (Float) -> Unit,
) {
    val s by stateFlow.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val confirming = s.phase == AgentPhase.CONFIRM

    Surface(
        modifier = Modifier
            .padding(8.dp)
            .widthIn(min = 220.dp, max = 360.dp)
            .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> onDrag(dy) } }
            .animateContentSize(spatial),
        shape = if (expanded || confirming) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.extraLarge,
        color = if (confirming) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        onClick = { expanded = !expanded },
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusGlyph(s.phase)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = s.phase.label,
                        transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut() },
                        label = "phase",
                    ) { label ->
                        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    }
                    val sub = when {
                        s.phase == AgentPhase.ACTING && s.currentTool != null -> s.currentTool
                        s.active && s.maxSteps > 0 -> "ステップ ${s.step}/${s.maxSteps}"
                        s.message.isNotBlank() -> s.message
                        else -> s.goal
                    } ?: ""
                    Text(
                        sub, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (s.active) {
                    FilledIconButton(
                        onClick = onStop,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) { Icon(Icons.Rounded.Stop, contentDescription = "停止") }
                }
            }

            if (s.active && s.maxSteps > 0) {
                Spacer(Modifier.size(8.dp))
                LinearWavyProgressIndicator(
                    progress = { (s.step.toFloat() / s.maxSteps).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AnimatedVisibility(
                visible = confirming,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(Modifier.padding(top = 10.dp)) {
                    Text(s.confirmText ?: "", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onConfirm(false) }, shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Close, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("やめる")
                        }
                        Button(
                            onClick = { onConfirm(true) }, shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("許可")
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded && !confirming && s.streamText.isNotBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Text(
                    s.streamText,
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 6, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatusGlyph(phase: AgentPhase) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        when (phase) {
            AgentPhase.LOADING, AgentPhase.READING, AgentPhase.THINKING ->
                LoadingIndicator(Modifier.size(40.dp))
            AgentPhase.ACTING, AgentPhase.CONFIRM ->
                ShapeBadge(MaterialShapes.Cookie7Sided, 36.dp, MaterialTheme.colorScheme.primary) {
                    Icon(Icons.Rounded.TouchApp, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                }
            AgentPhase.FINISHED ->
                ShapeBadge(MaterialShapes.Sunny, 36.dp, MaterialTheme.colorScheme.primary) {
                    Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                }
            AgentPhase.FAILED, AgentPhase.STOPPED ->
                ShapeBadge(MaterialShapes.Square, 36.dp, MaterialTheme.colorScheme.errorContainer) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
                }
            AgentPhase.IDLE ->
                ShapeBadge(MaterialShapes.Circle, 36.dp, MaterialTheme.colorScheme.secondaryContainer)
        }
    }
}
