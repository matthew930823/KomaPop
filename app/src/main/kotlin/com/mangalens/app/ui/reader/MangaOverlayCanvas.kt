package com.mangalens.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import com.mangalens.app.data.model.BubbleType
import com.mangalens.app.data.model.MangaBubble
import com.mangalens.app.data.model.OverlayDirectionPref
import com.mangalens.app.data.model.TextOrientation
import com.mangalens.app.util.BubbleColors
import com.mangalens.app.util.CoordinateMapper
import com.mangalens.app.util.DisplayRect
import com.mangalens.app.util.ImageProcessor

@Composable
fun MangaOverlayCanvas(
    bitmap: Bitmap,
    bubbles: List<MangaBubble>,
    directionPref: OverlayDirectionPref,
    showSfxBadges: Boolean,
    showNumberedPinsOnly: Boolean,
    selectedBubbleId: Int?,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density

    val colorCache: Map<Int, BubbleColors> = remember(bitmap, bubbles) {
        bubbles.associate { bubble ->
            bubble.id to ImageProcessor.sampleBubbleColors(bitmap, bubble.box)
        }
    }

    val fillPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    val strokePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE } }
    val badgeBgPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    val badgeTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    // Matcha Paper RGB constants matching DESIGN.md
    val matchaRgb = android.graphics.Color.rgb(134, 216, 162)      // #86D8A2
    val onMatchaRgb = android.graphics.Color.rgb(0, 57, 30)        // #00391E
    val nightInkRgb = android.graphics.Color.rgb(24, 29, 25)       // #181D19
    val paperCreamRgb = android.graphics.Color.rgb(237, 230, 214)  // #EDE6D6
    val outlineVarRgb = android.graphics.Color.rgb(63, 73, 65)     // #3F4941
    val coralRgb = android.graphics.Color.rgb(255, 178, 187)       // #FFB2BB

    Canvas(modifier = modifier) {
        val imageRect: DisplayRect = CoordinateMapper.computeFitRect(
            containerWidth = size.width,
            containerHeight = size.height,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
        )

        val nativeCanvas = drawContext.canvas.nativeCanvas

        for (bubble in bubbles) {
            val isSfx = bubble.type == BubbleType.SFX
            if (isSfx && !showSfxBadges) continue

            val mapped = CoordinateMapper.mapNormalizedBox(bubble.box, imageRect)
            val isSelected = bubble.id == selectedBubbleId

            if (showNumberedPinsOnly) {
                val outlineRect = RectF(mapped.left, mapped.top, mapped.right, mapped.bottom)
                if (isSelected) {
                    fillPaint.color = android.graphics.Color.argb(46, 134, 216, 162)
                    nativeCanvas.drawRoundRect(outlineRect, 6f * density, 6f * density, fillPaint)
                    strokePaint.color = matchaRgb
                    strokePaint.strokeWidth = 2.5f * density
                    nativeCanvas.drawRoundRect(outlineRect, 6f * density, 6f * density, strokePaint)
                } else {
                    strokePaint.color = android.graphics.Color.argb(120, 237, 230, 214)
                    strokePaint.strokeWidth = 1.2f * density
                    nativeCanvas.drawRoundRect(outlineRect, 6f * density, 6f * density, strokePaint)
                }

                val radius = if (isSelected) 13.5f * density else 11.5f * density
                val pinX = (mapped.right - radius * 0.2f).coerceIn(imageRect.left + radius, imageRect.right - radius)
                val pinY = (mapped.top + radius * 0.2f).coerceIn(imageRect.top + radius, imageRect.bottom - radius)

                badgeBgPaint.color = when {
                    isSelected -> matchaRgb
                    isSfx -> android.graphics.Color.rgb(121, 45, 59) // #792D3B Coral container
                    else -> nightInkRgb
                }
                nativeCanvas.drawCircle(pinX, pinY, radius, badgeBgPaint)

                strokePaint.color = if (isSelected) matchaRgb else paperCreamRgb
                strokePaint.strokeWidth = 1.4f * density
                nativeCanvas.drawCircle(pinX, pinY, radius, strokePaint)

                badgeTextPaint.color = when {
                    isSelected -> onMatchaRgb
                    isSfx -> android.graphics.Color.rgb(255, 217, 221)
                    else -> paperCreamRgb
                }
                badgeTextPaint.textSize = if (isSelected) 12.5f * density else 11f * density
                val fm = badgeTextPaint.fontMetrics
                val baseline = pinY - (fm.ascent + fm.descent) / 2f
                nativeCanvas.drawText(bubble.id.toString(), pinX, baseline, badgeTextPaint)
            } else {
                if (isSfx) {
                    drawSfxBadge(
                        canvas = nativeCanvas,
                        text = bubble.translatedText,
                        mapped = mapped,
                        isSelected = isSelected,
                        density = density,
                        bgPaint = badgeBgPaint,
                        strokePaint = strokePaint,
                        textPaint = badgeTextPaint,
                        matchaRgb = matchaRgb,
                        coralRgb = coralRgb,
                        outlineVarRgb = outlineVarRgb,
                    )
                } else {
                    val colors = colorCache[bubble.id] ?: BubbleColors(
                        backgroundArgb = android.graphics.Color.argb(248, 237, 230, 214),
                        textArgb = nightInkRgb,
                        isDarkBubble = false,
                    )

                    val useVertical = when (directionPref) {
                        OverlayDirectionPref.FOLLOW_ORIGINAL -> bubble.orientation == TextOrientation.VERTICAL
                        OverlayDirectionPref.FORCE_VERTICAL -> true
                        OverlayDirectionPref.FORCE_HORIZONTAL -> false
                    }

                    val expanded = computeExpandedBubbleRect(
                        mapped = mapped,
                        imageRect = imageRect,
                        textLength = bubble.translatedText.trim().length,
                        isVertical = useVertical,
                        density = density,
                    )
                    val bubbleRect = RectF(expanded.left, expanded.top, expanded.right, expanded.bottom)
                    val corner = minOf(bubbleRect.width(), bubbleRect.height()) * 0.16f

                    fillPaint.color = colors.backgroundArgb
                    nativeCanvas.drawRoundRect(bubbleRect, corner, corner, fillPaint)

                    strokePaint.color = if (isSelected) matchaRgb else android.graphics.Color.argb(90, 63, 73, 65)
                    strokePaint.strokeWidth = if (isSelected) 2.2f * density else 1f * density
                    nativeCanvas.drawRoundRect(bubbleRect, corner, corner, strokePaint)

                    if (useVertical) {
                        VerticalTextRenderer.drawVerticalMangaText(
                            canvas = nativeCanvas,
                            text = bubble.translatedText,
                            rect = bubbleRect,
                            textColor = colors.textArgb,
                            density = density,
                        )
                    } else {
                        VerticalTextRenderer.drawHorizontalMangaText(
                            canvas = nativeCanvas,
                            text = bubble.translatedText,
                            rect = bubbleRect,
                            textColor = colors.textArgb,
                            density = density,
                        )
                    }
                }
            }
        }
    }
}

private fun drawSfxBadge(
    canvas: android.graphics.Canvas,
    text: String,
    mapped: DisplayRect,
    isSelected: Boolean,
    density: Float,
    bgPaint: Paint,
    strokePaint: Paint,
    textPaint: Paint,
    matchaRgb: Int,
    coralRgb: Int,
    outlineVarRgb: Int,
) {
    val label = text.trim()
    if (label.isEmpty()) return
    textPaint.textSize = 11f * density
    textPaint.color = coralRgb
    val textW = textPaint.measureText(label)
    val padH = 7f * density
    val padV = 4f * density
    val badgeW = textW + padH * 2f
    val badgeH = 18f * density + padV
    val left = mapped.centerX - badgeW / 2f
    val top = mapped.centerY - badgeH / 2f
    val rect = RectF(left, top, left + badgeW, top + badgeH)

    bgPaint.color = android.graphics.Color.argb(232, 28, 33, 29) // #1C211D
    canvas.drawRoundRect(rect, 5f * density, 5f * density, bgPaint)
    strokePaint.color = if (isSelected) matchaRgb else outlineVarRgb
    strokePaint.strokeWidth = if (isSelected) 1.6f * density else 1f * density
    canvas.drawRoundRect(rect, 5f * density, 5f * density, strokePaint)

    val fm = textPaint.fontMetrics
    val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
    canvas.drawText(label, rect.centerX(), baseline, textPaint)
}

internal fun computeExpandedBubbleRect(
    mapped: DisplayRect,
    imageRect: DisplayRect,
    textLength: Int,
    isVertical: Boolean,
    density: Float,
): DisplayRect {
    // Baseline expansion cleanly hides original furigana & outer strokes around tight box_2d bounds
    var expandX = (mapped.width * 0.08f).coerceIn(4f * density, 12f * density)
    var expandY = (mapped.height * 0.08f).coerceIn(4f * density, 12f * density)

    // Adaptive breathing boost when dense translated text barely fits the bubble area
    if (textLength > 0) {
        val currentW = mapped.width + expandX * 2f
        val currentH = mapped.height + expandY * 2f
        val targetMinCell = 11.5f * density
        val neededArea = textLength * targetMinCell * targetMinCell * 1.45f
        if (currentW * currentH < neededArea) {
            val extraCap = 16f * density
            val boostX = (mapped.width * (if (isVertical) 0.18f else 0.14f)).coerceAtMost(extraCap)
            val boostY = (mapped.height * (if (isVertical) 0.14f else 0.18f)).coerceAtMost(extraCap)
            expandX += boostX
            expandY += boostY
        }
    }

    val left = (mapped.left - expandX).coerceAtLeast(imageRect.left)
    val top = (mapped.top - expandY).coerceAtLeast(imageRect.top)
    val right = (mapped.right + expandX).coerceAtMost(imageRect.right)
    val bottom = (mapped.bottom + expandY).coerceAtMost(imageRect.bottom)
    return DisplayRect(
        left = left,
        top = top,
        width = (right - left).coerceAtLeast(1f),
        height = (bottom - top).coerceAtLeast(1f),
    )
}
