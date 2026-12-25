package com.mangalens.app

import com.mangalens.app.data.model.NormalizedBox
import com.mangalens.app.ui.reader.VerticalTextRenderer
import com.mangalens.app.ui.reader.computeExpandedBubbleRect
import com.mangalens.app.util.CoordinateMapper
import com.mangalens.app.util.DisplayRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalTextAndCoordinateTest {

    @Test
    fun mapsHorizontalPunctuationToVerticalPresentationForms() {
        val input = "「喂…你（真的）要來嗎—？」『當然』"
        val expected = "﹁喂︙你︵真的︶要來嗎︱？﹂﹃當然﹄"
        assertEquals(expected, VerticalTextRenderer.mapToVerticalCjk(input))
    }

    @Test
    fun computesFitRectForPortraitImageInWiderContainer() {
        val fit = CoordinateMapper.computeFitRect(
            containerWidth = 1000f,
            containerHeight = 1000f,
            imageWidth = 500,
            imageHeight = 1000,
        )
        assertEquals(250f, fit.left, 0.01f)
        assertEquals(0f, fit.top, 0.01f)
        assertEquals(500f, fit.width, 0.01f)
        assertEquals(1000f, fit.height, 0.01f)

        val mapped = CoordinateMapper.mapNormalizedBox(
            box = NormalizedBox(ymin = 100, xmin = 200, ymax = 300, xmax = 800),
            imageRect = fit,
        )
        assertEquals(350f, mapped.left, 0.01f)
        assertEquals(100f, mapped.top, 0.01f)
        assertEquals(300f, mapped.width, 0.01f)
        assertEquals(200f, mapped.height, 0.01f)
    }

    @Test
    fun computesFitRectForLandscapeSpreadInPortraitContainer() {
        val fit = CoordinateMapper.computeFitRect(
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 1600,
            imageHeight = 1000,
        )
        assertEquals(0f, fit.left, 0.01f)
        assertEquals(1000f, fit.width, 0.01f)
        assertEquals(625f, fit.height, 0.01f)
        assertEquals(687.5f, fit.top, 0.01f)
    }

    @Test
    fun verticalLayoutFitsTightHighDpiBubbleWithoutOverflow() {
        val spec = VerticalTextRenderer.computeVerticalLayout(
            text = "那我就告訴妳其中一個吧，是最有名的那個喔",
            availW = 60f,
            availH = 75f,
            density = 3f,
        )
        assertTrue("Expected fontSize > 0, got ${spec.fontSize}", spec.fontSize > 0f)
        assertTrue("Expected totalWidth <= 60, got ${spec.totalWidth}", spec.totalWidth <= 60.01f)
        assertTrue("Expected blockHeight <= 75, got ${spec.blockHeight}", spec.blockHeight <= 75.01f)
    }

    @Test
    fun verticalTokenizerNormalizesHalfWidthCommaAndPeriod() {
        val cells = VerticalTextRenderer.tokenizeVerticalCells("好,知道了.")
        assertEquals(listOf(listOf("好", "，", "知", "道", "了", "。")), cells)
    }

    @Test
    fun expandedBubbleRectCoversTightEdgesAndStaysInsideImageBounds() {
        val imageRect = DisplayRect(left = 0f, top = 0f, width = 1000f, height = 1400f)
        val tight = DisplayRect(left = 200f, top = 300f, width = 90f, height = 110f)
        val expanded = computeExpandedBubbleRect(
            mapped = tight,
            imageRect = imageRect,
            textLength = 20,
            isVertical = true,
            density = 3f,
        )
        assertTrue(expanded.width > tight.width)
        assertTrue(expanded.height > tight.height)
        assertTrue(expanded.left >= imageRect.left)
        assertTrue(expanded.top >= imageRect.top)
        assertTrue(expanded.right <= imageRect.right)
        assertTrue(expanded.bottom <= imageRect.bottom)

        val edgeBubble = DisplayRect(left = 2f, top = 2f, width = 80f, height = 80f)
        val clamped = computeExpandedBubbleRect(
            mapped = edgeBubble,
            imageRect = imageRect,
            textLength = 20,
            isVertical = true,
            density = 3f,
        )
        assertEquals(0f, clamped.left, 0.01f)
        assertEquals(0f, clamped.top, 0.01f)
    }
}
