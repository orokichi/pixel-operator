@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
 * Standard M3 Expressive button group: the pressed button widens and squeezes its neighbours
 * (animateWidth, fast spatial spring) while its corners morph (ButtonDefaults.shapes()).
 */
@Composable
fun ActionGroup(actions: List<GroupAction>, modifier: Modifier = Modifier, height: Dp = ButtonDefaults.MediumContainerHeight) {
    val haptics = rememberHaptics()
    ButtonGroup(
        overflowIndicator = { menu ->
            FilledTonalIconButton(onClick = { if (menu.isShowing) menu.dismiss() else menu.show() }) {
                Icon(Icons.Rounded.MoreVert, "その他")
            }
        },
        modifier = modifier.fillMaxWidth(),
    ) {
        actions.forEach { a ->
            customItem(
                buttonGroupContent = {
                    val interaction = remember { MutableInteractionSource() }
                    val mod = Modifier.weight(a.weight).height(height).animateWidth(interaction)
                    val click = {
                        if (a.style == GroupStyle.DANGER) haptics.reject() else if (a.style == GroupStyle.FILLED) haptics.confirm() else haptics.click()
                        a.onClick()
                    }
                    val padding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = a.icon != null)
                    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                        if (a.icon != null) {
                            Icon(a.icon, null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(height)))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(a.label, style = ButtonDefaults.textStyleFor(height), maxLines = 1)
                    }
                    when (a.style) {
                        GroupStyle.FILLED -> Button(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                            interactionSource = interaction, contentPadding = padding, content = content)
                        GroupStyle.DANGER -> Button(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = androidx.compose.material3.MaterialTheme.colorScheme.error,
                                contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onError,
                            ),
                            interactionSource = interaction, contentPadding = padding, content = content)
                        GroupStyle.TONAL -> FilledTonalButton(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                            interactionSource = interaction, contentPadding = padding, content = content)
                        GroupStyle.OUTLINED -> OutlinedButton(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                            interactionSource = interaction, contentPadding = padding, content = content)
                        GroupStyle.TEXT -> TextButton(click, shapes = ButtonDefaults.shapes(), modifier = mod, enabled = a.enabled,
                            interactionSource = interaction, contentPadding = padding, content = content)
                    }
                },
                menuContent = { menu ->
                    DropdownMenuItem(
                        text = { Text(a.label) },
                        onClick = { menu.dismiss(); a.onClick() },
                        enabled = a.enabled,
                        leadingIcon = a.icon?.let { { Icon(it, null) } },
                    )
                },
            )
        }
    }
}

/** Connected single-choice button group (leading / middle / trailing shapes, selection morphs to round). */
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
    androidx.compose.foundation.layout.Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, label ->
            val checked = index == selectedIndex
            ToggleButton(
                checked = checked,
                onCheckedChange = { if (!checked) { haptics.tick(); onSelect(index) } },
                modifier = Modifier.weight(1f).height(height).semantics { role = Role.RadioButton },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                icons.getOrNull(index)?.let {
                    Icon(it, null, modifier = Modifier.size(ToggleButtonDefaults.IconSize))
                    Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                }
                Text(label, maxLines = 1)
            }
        }
    }
}

@Suppress("unused")
private val keepColor = Color.Unspecified
