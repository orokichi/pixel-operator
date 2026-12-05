@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/**
 * A Shape that renders a [Morph] between two normalized Material shapes at [progress],
 * scaled to the layout size and centered (same mapping as RoundedPolygon.toShape()).
 */
class MorphShape(
    private val morph: Morph,
    private val progress: Float,
    private val startAngle: Int = 0,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress.coerceIn(0f, 1f), Path(), startAngle)
        path.transform(Matrix().apply { scale(x = size.width, y = size.height) })
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }
}

/** Haptic helper so every screen speaks the same tactile language. */
class Haptics(private val h: HapticFeedback) {
    fun confirm() = h.performHapticFeedback(HapticFeedbackType.Confirm)
    fun reject() = h.performHapticFeedback(HapticFeedbackType.Reject)
    fun toggle(on: Boolean) = h.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
    fun tick() = h.performHapticFeedback(HapticFeedbackType.SegmentTick)
    fun click() = h.performHapticFeedback(HapticFeedbackType.ContextClick)
}

@Composable
fun rememberHaptics(): Haptics {
    val h = LocalHapticFeedback.current
    return remember(h) { Haptics(h) }
}

/**
 * The single shape-morph primitive of the design system: whenever [target] changes, the container
 * springs from the previous Material shape into the new one (expressive default spatial spring),
 * with a small overshoot "pop" in scale. Color follows the effects spring.
 */
@Composable
fun MorphingShape(
    target: RoundedPolygon,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    rotation: Float = 0f,
    content: @Composable () -> Unit = {},
) {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(target) {
        if (target !== to) {
            from = to
            to = target
            progress.snapTo(0f)
            progress.animateTo(1f, spatial)
        }
    }
    val morph = remember(from, to) { Morph(from, to) }
    val animatedColor by animateColorAsState(color, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "shapeColor")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    val p = progress.value
                    // Overshoot of the spatial spring shows as a gentle pop.
                    val pop = 1f + (p - 1f).coerceIn(-0.12f, 0.12f) * 0.6f
                    scaleX = pop; scaleY = pop
                    rotationZ = rotation
                }
                .clip(MorphShape(morph, progress.value))
                .background(animatedColor),
        )
        content()
    }
}

/** Continuously breathing shape for idle/hero decoration (slow, linear rotation + reverse morph). */
@Composable
fun BreathingShape(
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    from: RoundedPolygon = MaterialShapes.Cookie9Sided,
    to: RoundedPolygon = MaterialShapes.SoftBurst,
    periodMs: Int = 2800,
    content: @Composable () -> Unit = {},
) {
    val morph = remember(from, to) { Morph(from, to) }
    val t = rememberInfiniteTransition(label = "breath")
    val progress by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(periodMs), RepeatMode.Reverse), label = "p",
    )
    val rotation by t.animateFloat(
        0f, 360f, infiniteRepeatable(tween(periodMs * 10, easing = LinearEasing)), label = "r",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size)
                .graphicsLayer { rotationZ = rotation }
                .clip(MorphShape(morph, progress))
                .background(color),
        )
        content()
    }
}

/** Static Material shape container (no animation), e.g. numbered plan steps. */
@Composable
fun ShapeBadge(
    polygon: RoundedPolygon,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val morph = remember(polygon) { Morph(polygon, polygon) }
    Box(
        modifier.size(size).clip(MorphShape(morph, 1f)).background(color),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * Pressable shape button: rests as [rest], springs into [pressed] while held (fast spatial spring),
 * and morphs to [disabledShape] when disabled. Used for the hero run button.
 */
@Composable
fun MorphButton(
    onClick: () -> Unit,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    rest: RoundedPolygon = MaterialShapes.Cookie9Sided,
    pressed: RoundedPolygon = MaterialShapes.Circle,
    disabledShape: RoundedPolygon = MaterialShapes.Square,
    disabledColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentDescription: String? = null,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val target = when {
        !enabled -> disabledShape
        isPressed -> pressed
        else -> rest
    }
    val press by animateFloatAsState(
        if (isPressed) 0.9f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press",
    )
    val spin by animateFloatAsState(
        if (isPressed) 30f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "spin",
    )
    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = press; scaleY = press }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        MorphingShape(target, size, if (enabled) color else disabledColor, rotation = spin)
        content()
    }
}
