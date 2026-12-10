package com.smiledesign.studio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Shared, deterministic 2-D smile layout.
 *
 * Coordinates are in the source photograph's pixel space. Lip contours are
 * kept separate: upperInner is the inferior border of the upper lip and
 * lowerInner is the superior border of the lower lip.
 */
data class SmilePoint(val x: Float, val y: Float)

data class ToothPlacement(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rotation: Float
)

object SmileGeometry {
    private val anatomyWidth = floatArrayOf(.78f, .82f, .88f, 1.14f, 1.14f, .88f, .82f, .78f)
    private val anatomyHeight = floatArrayOf(.82f, .90f, .94f, 1f, 1f, .94f, .90f, .82f)

    fun layout(
        imageWidth: Int,
        imageHeight: Int,
        upperInner: List<SmilePoint>,
        lowerInner: List<SmilePoint>,
        fallbackMouth: List<SmilePoint>,
        archWidth: Float,
        toothHeight: Float,
        vertical: Float,
        midline: Float,
        widthFactors: List<Float>,
        heightFactors: List<Float>,
        rotations: List<Float>,
        xOffsets: List<Float>,
        yOffsets: List<Float>
    ): List<ToothPlacement> {
        if (imageWidth <= 0 || imageHeight <= 0) return emptyList()
        val hasPairedLipCurves = upperInner.size >= 4 && lowerInner.size >= 4
        val all = if (hasPairedLipCurves) upperInner + lowerInner else fallbackMouth
        val left = all.minOfOrNull { it.x }?.coerceIn(0f, imageWidth.toFloat())
            ?: imageWidth * .35f
        val right = all.maxOfOrNull { it.x }?.coerceIn(0f, imageWidth.toFloat())
            ?: imageWidth * .65f
        val span = (right - left).coerceAtLeast(imageWidth * .08f)
        val step = span / 8f
        val scaledSpan = span * (archWidth / .72f).coerceIn(.55f, 1.4f)
        val scaledStep = scaledSpan / 8f
        val fallbackTop = all.minOfOrNull { it.y } ?: imageHeight * vertical
        val fallbackBottom = all.maxOfOrNull { it.y } ?: fallbackTop + imageHeight * .08f

        return (0 until 8).map { index ->
            val xOffset = xOffsets.getOrElse(index) { 0f }
            val yOffset = yOffsets.getOrElse(index) { 0f }
            val x = (left + right) / 2f + (index - 3.5f) * scaledStep +
                (midline - .5f) * imageWidth * .5f + xOffset * scaledStep
            val upperY = if (hasPairedLipCurves) sampleY(upperInner, x) else null
            val lowerY = if (hasPairedLipCurves) sampleY(lowerInner, x) else null
            var top = upperY ?: fallbackTop
            var bottom = lowerY ?: fallbackBottom
            if (bottom < top) {
                val swap = top
                top = bottom
                bottom = swap
            }
            var localAperture = (bottom - top).coerceAtLeast(imageHeight * .018f)
            if (!hasPairedLipCurves) localAperture = (fallbackBottom - fallbackTop).coerceAtLeast(imageHeight * .025f)
            val verticalOffset = (vertical - .72f) * localAperture * 1.5f
            val globalHeight = (toothHeight / .58f).coerceIn(.45f, 1.6f)
            val h = localAperture * globalHeight * anatomyHeight[index] *
                heightFactors.getOrElse(index) { 1f }
            val w = scaledStep * anatomyWidth[index] *
                widthFactors.getOrElse(index) { 1f }
            ToothPlacement(
                x = x - w / 2f,
                y = top + verticalOffset + yOffset * localAperture,
                width = w.coerceAtLeast(1f),
                height = h.coerceAtLeast(1f),
                // Follow the local smile-arc tangent: central incisors stay nearly upright,
                // while lateral teeth turn progressively with the curvature of the lip line.
                rotation = (rotations.getOrElse(index) { 0f } +
                    archTangentDegrees(upperInner, x, scaledStep) * .38f)
                    .coerceIn(-22f, 22f)
            )
        }
    }

    private fun archTangentDegrees(points: List<SmilePoint>, x: Float, step: Float): Float {
        if (points.size < 4) return 0f
        val delta = (step * .30f).coerceAtLeast(2f)
        val before = sampleY(points, x - delta) ?: return 0f
        val after = sampleY(points, x + delta) ?: return 0f
        val slope = (after - before) / (2f * delta)
        return Math.toDegrees(kotlin.math.atan(slope.toDouble())).toFloat()
    }

    private fun sampleY(points: List<SmilePoint>, x: Float): Float? {
        if (points.size < 2) return null
        val sorted = points.sortedBy { it.x }
        if (x <= sorted.first().x) return sorted.first().y
        if (x >= sorted.last().x) return sorted.last().y
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (x in a.x..b.x || x in b.x..a.x) {
                val dx = b.x - a.x
                if (abs(dx) < .001f) return (a.y + b.y) / 2f
                val t = ((x - a.x) / dx).coerceIn(0f, 1f)
                return a.y + (b.y - a.y) * t
            }
        }
        val nearest = sorted.minByOrNull { abs(it.x - x) }
        return nearest?.y
    }
}
