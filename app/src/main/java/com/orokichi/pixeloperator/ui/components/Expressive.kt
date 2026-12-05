@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.orokichi.pixeloperator.ui.components

import android.graphics.Matrix
import android.graphics.RectF
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

/** A Shape that renders a [Morph] between two Material shapes at [progress], scaled to fit. */
class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        val src = RectF()
        path.computeBounds(src, true)
        val m = Matrix()
        m.setRectToRect(src, RectF(0f, 0f, size.width, size.height), Matrix.ScaleToFit.FILL)
        path.transform(m)
        return Outline.Generic(path.asComposePath())
    }
}

/** A Shape from a single RoundedPolygon, scaled to fit. */
class PolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = polygon.toPath()
        val src = RectF()
        path.computeBounds(src, true)
        val m = Matrix()
        m.setRectToRect(src, RectF(0f, 0f, size.width, size.height), Matrix.ScaleToFit.FILL)
        path.transform(m)
        return Outline.Generic(path.asComposePath())
    }
}

/** Continuously morphing, slowly rotating expressive blob. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MorphingBlob(
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    from: RoundedPolygon = MaterialShapes.Cookie9Sided,
    to: RoundedPolygon = MaterialShapes.SoftBurst,
    periodMs: Int = 2600,
    content: @Composable () -> Unit = {},
) {
    val morph = remember(from, to) { Morph(from, to) }
    val t = rememberInfiniteTransition(label = "blob")
    val progress by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMs), RepeatMode.Reverse), label = "p",
    )
    val rotation by t.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(periodMs * 8, easing = LinearEasing)), label = "r",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer { rotationZ = rotation }
                .clip(MorphShape(morph, progress))
                .background(color)
        )
        content()
    }
}

/** Static Material shape container, e.g. for icons. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShapeBadge(
    polygon: RoundedPolygon,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val shape = polygon.toShape()
    Box(
        modifier.size(size).clip(shape).background(color),
        contentAlignment = Alignment.Center,
    ) { content() }
}
