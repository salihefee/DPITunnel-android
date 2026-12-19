package com.nomoresat.dpitunnelcli.ui.components

import androidx.compose.material3.toPath
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/** A shape part way through morphing from [start] to [end], turned by [rotation] degrees. */
class MorphShape(
    start: RoundedPolygon,
    end: RoundedPolygon,
    private val progress: Float,
    private val rotation: Float = 0f,
) : Shape {
    private val morph = morphs.getOrPut(start to end) { Morph(start, end) }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress = progress, path = Path())
        // Material shapes are normalised to a 1x1 square centred on (0.5, 0.5)
        val matrix = Matrix().apply {
            scale(size.width, size.height)
            translate(0.5f, 0.5f)
            rotateZ(rotation)
            translate(-0.5f, -0.5f)
        }
        path.transform(matrix)
        path.translate(size.center - path.getBounds().center)
        return Outline.Generic(path)
    }

    private companion object {
        val morphs = mutableMapOf<Pair<RoundedPolygon, RoundedPolygon>, Morph>()
    }
}
