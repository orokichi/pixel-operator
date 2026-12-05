@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class GroupStyle { FILLED, TONAL, OUTLINED, TEXT, DANGER }

data class GroupAction(
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val style: GroupStyle = GroupStyle.TONAL,
    val weight: Float = 1f,
    val enabled: Boolean = true,
)

/**
 * Row of standard-size M3 buttons (40dp min height, grows if a label wraps). Labels are never
 * clipped: they may wrap to two lines and the row never squeezes a neighbour. Corners morph
 * slightly on press (ButtonDefaults.shapes()).
 */
@Composable
fun ActionGroup(actions: List<GroupAction>, modifier: Modifier = Modifier, height: Dp = ButtonDefaults.MinHeight) {
    val haptics = rememberHaptics()
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { a ->
            val mod = Modifier.weight(a.weight).heightIn(min = height)
            val click = {
                if (a.style == GroupStyle.DANGER) haptics.reject() else if (a.style == GroupStyle.FILLED) haptics.confirm() else haptics.click()
                a.onClick()
            }
            val padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            val content: @Composable RowScope.() -> Unit = {
                if (a.icon != null) {
                    Icon(a.icon, null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                }
                Text(a.label, textAlign = TextAlign.Center, softWrap = true)
            }
            when (a.style) {
                GroupStyle.FILLED -> Button(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                    contentPadding = padding, content = content)
                GroupStyle.DANGER -> Button(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    contentPadding = padding, content = content)
                GroupStyle.TONAL -> FilledTonalButton(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                    contentPadding = padding, content = content)
                GroupStyle.OUTLINED -> OutlinedButton(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                    contentPadding = padding, content = content)
                GroupStyle.TEXT -> TextButton(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                    contentPadding = padding, content = content)
            }
        }
    }
}

/**
 * Connected single-choice button group (standard 40dp height, grows if a label wraps).
 * Labels are never clipped: they wrap instead of truncating.
 */
@Composable
fun ConnectedChoice(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?> = emptyList(),
    height: Dp = ButtonDefaults.MinHeight,
) {
    val haptics = rememberHaptics()
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, label ->
            val checked = index == selectedIndex
            ToggleButton(
                checked = checked,
                onCheckedChange = { if (!checked) { haptics.tick(); onSelect(index) } },
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = height).semantics { role = Role.RadioButton },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                icons.getOrNull(index)?.let {
                    Icon(it, null, modifier = Modifier.size(ToggleButtonDefaults.IconSize))
                    Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                }
                Text(label, textAlign = TextAlign.Center, softWrap = true)
            }
        }
    }
}

@Suppress("unused")
private val keepColor = Color.Unspecified
