package com.smiledesign.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmileGeometryTest {
    private val upper = listOf(
        SmilePoint(100f, 200f), SmilePoint(150f, 188f), SmilePoint(200f, 180f),
        SmilePoint(250f, 178f), SmilePoint(300f, 180f), SmilePoint(350f, 188f),
        SmilePoint(400f, 200f)
    )
    private val lower = listOf(
        SmilePoint(100f, 260f), SmilePoint(150f, 270f), SmilePoint(200f, 278f),
        SmilePoint(250f, 280f), SmilePoint(300f, 278f), SmilePoint(350f, 270f),
        SmilePoint(400f, 260f)
    )

    private fun layout(width: Float = .72f, height: Float = .58f, vertical: Float = .72f) =
        SmileGeometry.layout(
            500, 500, upper, lower, upper + lower,
            width, height, vertical, .5f,
            List(8) { 1f }, List(8) { 1f }, List(8) { 0f },
            List(8) { 0f }, List(8) { 0f }
        )

    @Test fun returnsEightAnteriorPlacements() {
        assertEquals(8, layout().size)
    }

    @Test fun centralIncisorsAreWiderThanCanines() {
        val teeth = layout()
        assertTrue(teeth[3].width > teeth[2].width)
        assertTrue(teeth[4].width > teeth[5].width)
    }

    @Test fun archWidthChangesToothSpacing() {
        val normal = layout(.72f)
        val wide = layout(.90f)
        val normalGap = normal[4].x - normal[3].x
        val wideGap = wide[4].x - wide[3].x
        assertTrue(wideGap > normalGap)
    }

    @Test fun toothHeightUsesLocalLipAperture() {
        val teeth = layout()
        assertTrue(teeth.all { it.height > 1f })
        assertTrue(teeth[3].height > teeth[0].height)
    }

    @Test fun invalidImageReturnsNoPlacements() {
        val result = SmileGeometry.layout(
            0, 500, upper, lower, upper + lower, .72f, .58f, .72f, .5f,
            List(8) { 1f }, List(8) { 1f }, List(8) { 0f },
            List(8) { 0f }, List(8) { 0f }
        )
        assertTrue(result.isEmpty())
    }
}
