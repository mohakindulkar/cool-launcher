package dev.coollauncher.ui.shapes

import android.graphics.Matrix
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

/** Draws a graphics-shapes polygon stretched to the composable's bounds, optionally rotated. */
class PolygonShape(
    private val polygon: RoundedPolygon,
    private val rotationDegrees: Float = 0f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = polygon.toPath()
        path.transform(fit(polygon.calculateBounds(), size, rotationDegrees))
        return Outline.Generic(path.asComposePath())
    }

    override fun equals(other: Any?) =
        other is PolygonShape && other.polygon == polygon && other.rotationDegrees == rotationDegrees

    override fun hashCode() = polygon.hashCode() * 31 + rotationDegrees.hashCode()
}

/** A shape partway between two polygons. [progress] 0 = start, 1 = end. */
class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        path.transform(fit(morph.calculateBounds(), size, 0f))
        return Outline.Generic(path.asComposePath())
    }
}

private fun fit(bounds: FloatArray, size: Size, rotation: Float): Matrix {
    val w = (bounds[2] - bounds[0]).coerceAtLeast(1e-4f)
    val h = (bounds[3] - bounds[1]).coerceAtLeast(1e-4f)
    return Matrix().apply {
        setTranslate(-bounds[0], -bounds[1])
        postScale(size.width / w, size.height / h)
        if (rotation != 0f) postRotate(rotation, size.width / 2f, size.height / 2f)
    }
}

/** The rotation of shapes for home-screen icons, echoing a mixed-shape icon grid. */
object IconShapes {
    val cycle: List<PolygonShape> by lazy {
        listOf(
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Clover4Leaf,
            MaterialShapes.Cookie6Sided,
            MaterialShapes.Square,
            MaterialShapes.SoftBurst,
        ).map { PolygonShape(it) }
    }
    val drawer: PolygonShape by lazy { PolygonShape(MaterialShapes.Cookie12Sided) }
}
