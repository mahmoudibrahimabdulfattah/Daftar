package com.mk.daftar.core.designsystem.illustration

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import com.mk.daftar.core.designsystem.theme.DaftarTheme

/** The four onboarding scenes. Each is drawn in a 200 by 160 box and is decorative: it carries no semantics. */
enum class DaftarIllustration { Welcome, Everything, Private, Backup }

/**
 * An onboarding illustration from the icon designer's SVGs, redrawn with the same geometry and the theme's colours
 * (primary lines, soft and surface fills, gold), so it follows light and dark. The size follows the caller's width or
 * height; the 200:160 ratio is kept and strokes scale with it.
 */
@Composable
fun DaftarIllustration(illustration: DaftarIllustration, modifier: Modifier = Modifier) {
    val colors = DaftarTheme.colors
    val scene = remember(illustration) { illustration.scene() }
    val palette = Palette(primary = colors.primary, soft = colors.soft, gold = colors.gold, surface = colors.surface)
    Canvas(modifier = modifier.aspectRatio(VIEWBOX_WIDTH / VIEWBOX_HEIGHT)) {
        val factor = size.width / VIEWBOX_WIDTH
        scale(factor, factor, pivot = Offset.Zero) {
            scene.forEach { shape -> drawShape(shape, palette) }
        }
    }
}

private const val VIEWBOX_WIDTH = 200f
private const val VIEWBOX_HEIGHT = 160f
private const val STROKE = 2f

private class Palette(val primary: Color, val soft: Color, val gold: Color, val surface: Color)

/** The SVG's CSS variables, resolved against the theme at draw time. */
private enum class Paint { Primary, Soft, Gold, Surface }

private fun Palette.resolve(paint: Paint): Color = when (paint) {
    Paint.Primary -> primary
    Paint.Soft -> soft
    Paint.Gold -> gold
    Paint.Surface -> surface
}

private class Shape(
    val path: Path,
    val fill: Paint? = null,
    val stroke: Paint? = Paint.Primary,
    val strokeWidth: Float = STROKE,
    val dotted: Boolean = false,
)

private fun DrawScope.drawShape(shape: Shape, palette: Palette) {
    shape.fill?.let { drawPath(shape.path, palette.resolve(it)) }
    shape.stroke?.let {
        drawPath(
            path = shape.path,
            color = palette.resolve(it),
            style = Stroke(
                width = shape.strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                // stroke-dasharray="1 6": with round caps each dash is a dot.
                pathEffect = if (shape.dotted) PathEffect.dashPathEffect(floatArrayOf(1f, 6f)) else null,
            ),
        )
    }
}

private class SceneBuilder {
    val shapes = mutableListOf<Shape>()

    fun path(
        data: String,
        fill: Paint? = null,
        stroke: Paint? = Paint.Primary,
        width: Float = STROKE,
        dotted: Boolean = false,
    ) {
        shapes += Shape(PathParser().parsePathString(data).toPath(), fill, stroke, width, dotted)
    }

    fun rect(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        radius: Float,
        fill: Paint? = null,
        stroke: Paint? = Paint.Primary,
    ) {
        val path = Path().apply {
            addRoundRect(RoundRect(x, y, x + width, y + height, CornerRadius(radius, radius)))
        }
        shapes += Shape(path, fill, stroke)
    }

    fun dot(cx: Float, cy: Float, radius: Float, fill: Paint) {
        val path = Path().apply { addOval(Rect(Offset(cx, cy), radius)) }
        shapes += Shape(path, fill, stroke = null)
    }
}

private fun scene(block: SceneBuilder.() -> Unit): List<Shape> = SceneBuilder().apply(block).shapes

private fun DaftarIllustration.scene(): List<Shape> = when (this) {
    DaftarIllustration.Welcome -> welcomeScene
    DaftarIllustration.Everything -> everythingScene
    DaftarIllustration.Private -> privateScene
    DaftarIllustration.Backup -> backupScene
}

private val welcomeScene: List<Shape> = scene {
    rect(56f, 22f, 80f, 116f, 8f, fill = Paint.Soft)
    path("M70 23v114M70 126h65")
    path("M105 89h34l12 22v10H95v-10Z", fill = Paint.Gold, stroke = Paint.Gold)
    path("M96 111h54", stroke = Paint.Soft, width = 1.5f)
}

private val everythingScene: List<Shape> = scene {
    path("M61 38h15M124 38h15M61 122h15M124 122h15", stroke = Paint.Soft)

    rect(67f, 33f, 66f, 96f, 7f, fill = Paint.Soft)
    path("M79 34v94M79 118h53")

    rect(15f, 15f, 46f, 46f, 9f, fill = Paint.Soft, stroke = null)
    path("M29 29h18l6 13v7H23v-7Z", fill = Paint.Gold, stroke = Paint.Gold)
    path("M24 42h28", stroke = Paint.Soft, width = 1.5f)

    rect(139f, 15f, 46f, 46f, 9f, fill = Paint.Soft, stroke = null)
    path("m148 33 14-8 14 8ZM152 38v11m10-11v11m10-11v11M148 53h28")

    rect(15f, 99f, 46f, 46f, 9f, fill = Paint.Soft, stroke = null)
    rect(24f, 111f, 28f, 23f, 3f)
    path("M24 117h28m-8 5h8v7h-8Z")

    rect(139f, 99f, 46f, 46f, 9f, fill = Paint.Soft, stroke = null)
    path("M149 109v25h27M154 128l7-9 6 4 8-12")
}

private val privateScene: List<Shape> = scene {
    // The fingerprint, in soft lines 2.5 wide.
    path("M20 108V98a17 17 0 0 1 34 0v9", stroke = Paint.Soft, width = 2.5f)
    path("M27 115V98a10 10 0 0 1 20 0v11c0 8-2 14-5 20", stroke = Paint.Soft, width = 2.5f)
    path("M34 120c1-6 0-12 0-22a3 3 0 0 1 6 0v11c0 6-1 11-3 16", stroke = Paint.Soft, width = 2.5f)
    path("M20 115v5m7 1v7", stroke = Paint.Soft, width = 2.5f)

    rect(59f, 25f, 78f, 110f, 8f, fill = Paint.Soft)
    path("M72 26v108M72 124h64")

    rect(80f, 44f, 46f, 22f, 5f, fill = Paint.Surface)
    dot(88f, 55f, 2f, Paint.Primary)
    dot(98f, 55f, 2f, Paint.Primary)
    dot(108f, 55f, 2f, Paint.Primary)
    dot(118f, 55f, 2f, Paint.Primary)

    path("m139 76 25 10v18c0 15-11 25-25 32-14-7-25-17-25-32V86Z", fill = Paint.Surface)
    rect(129f, 99f, 20f, 17f, 3f, fill = Paint.Soft)
    path("M133 99v-5a6 6 0 0 1 12 0v5m-6 7v4")
}

private val backupScene: List<Shape> = scene {
    path("M171 115c23 0 24-40 3-57", dotted = true)

    rect(29f, 44f, 64f, 94f, 7f, fill = Paint.Soft)
    path("M41 45v92M41 127h51")

    path("M113 69h48a16 16 0 0 0 1-32 24 24 0 0 0-45-4 18 18 0 0 0-4 36Z", fill = Paint.Soft)
    path("M138 58V34m-8 8 8-8 8 8")

    rect(133f, 89f, 38f, 61f, 6f, fill = Paint.Surface)
    rect(139f, 99f, 26f, 37f, 2f, fill = Paint.Soft, stroke = null)
    path("M148 94h8m-8 49h8")
}
