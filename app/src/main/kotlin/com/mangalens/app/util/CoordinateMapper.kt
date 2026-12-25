package com.mangalens.app.util

import com.mangalens.app.data.model.NormalizedBox

data class DisplayRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f

    fun contains(x: Float, y: Float, slopPx: Float = 0f): Boolean {
        return x >= (left - slopPx) &&
            x <= (right + slopPx) &&
            y >= (top - slopPx) &&
            y <= (bottom + slopPx)
    }
}

object CoordinateMapper {

    fun computeFitRect(
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
    ): DisplayRect {
        if (containerWidth <= 0f || containerHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) {
            return DisplayRect(0f, 0f, containerWidth.coerceAtLeast(0f), containerHeight.coerceAtLeast(0f))
        }
        val imageAspect = imageWidth.toFloat() / imageHeight.toFloat()
        val containerAspect = containerWidth / containerHeight

        return if (imageAspect > containerAspect) {
            val fitWidth = containerWidth
            val fitHeight = fitWidth / imageAspect
            val top = (containerHeight - fitHeight) / 2f
            DisplayRect(left = 0f, top = top, width = fitWidth, height = fitHeight)
        } else {
            val fitHeight = containerHeight
            val fitWidth = fitHeight * imageAspect
            val left = (containerWidth - fitWidth) / 2f
            DisplayRect(left = left, top = 0f, width = fitWidth, height = fitHeight)
        }
    }

    fun mapNormalizedBox(
        box: NormalizedBox,
        imageRect: DisplayRect,
    ): DisplayRect {
        val c = box.clamped()
        val left = imageRect.left + (c.xmin / 1000f) * imageRect.width
        val top = imageRect.top + (c.ymin / 1000f) * imageRect.height
        val right = imageRect.left + (c.xmax / 1000f) * imageRect.width
        val bottom = imageRect.top + (c.ymax / 1000f) * imageRect.height
        return DisplayRect(
            left = left,
            top = top,
            width = (right - left).coerceAtLeast(1f),
            height = (bottom - top).coerceAtLeast(1f),
        )
    }
}
