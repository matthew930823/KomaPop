package com.mangalens.app.ui.reader

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

data class VerticalLayoutSpec(
    val fontSize: Float,
    val cellHeight: Float,
    val colStep: Float,
    val columns: List<List<String>>,
    val totalWidth: Float,
    val blockHeight: Float,
)

object VerticalTextRenderer {

    private val punctuationMap = mapOf(
        '「' to '﹁',
        '」' to '﹂',
        '『' to '﹃',
        '』' to '﹄',
        '（' to '︵',
        '）' to '︶',
        '(' to '︵',
        ')' to '︶',
        '【' to '︻',
        '】' to '︼',
        '《' to '︽',
        '》' to '︾',
        '〈' to '︿',
        '〉' to '﹀',
        '—' to '︱',
        '─' to '︱',
        'ー' to '︱',
        '―' to '︱',
        '…' to '︙',
        '～' to '︱',
        '~' to '︱',
        '[' to '﹇',
        ']' to '﹈',
        '［' to '﹇',
        '］' to '﹈',
    )

    private val upperRightShiftChars = setOf('、', '。', '，', '．')

    fun mapToVerticalCjk(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(punctuationMap[ch] ?: ch)
        }
        return sb.toString()
    }

    internal fun tokenizeVerticalCells(text: String): List<List<String>> {
        val mapped = mapToVerticalCjk(text.replace("\r\n", "\n").replace("\r", "\n"))
        val paragraphs = mapped.split('\n')
        return paragraphs.map { paragraph ->
            val cells = mutableListOf<String>()
            var i = 0
            while (i < paragraph.length) {
                val c = paragraph[i]
                if (i + 1 < paragraph.length) {
                    val next = paragraph[i + 1]
                    val isPairedExclQuest =
                        (c == '！' || c == '!' || c == '？' || c == '?') &&
                            (next == '！' || next == '!' || next == '？' || next == '?')
                    if (isPairedExclQuest) {
                        val normA = normalizeFullWidthPunct(c)
                        val normB = normalizeFullWidthPunct(next)
                        cells += "$normA$normB"
                        i += 2
                        continue
                    }
                }
                cells += normalizeFullWidthPunct(c)
                i++
            }
            cells
        }
    }

    private fun normalizeFullWidthPunct(c: Char): String = when (c) {
        '!' -> "！"
        '?' -> "？"
        ',' -> "，"
        '.' -> "。"
        else -> c.toString()
    }

    fun computeVerticalLayout(
        text: String,
        availW: Float,
        availH: Float,
        density: Float,
        charHeightRatio: Float = 1.24f,
        colStepRatio: Float = 1.20f,
        edgePadRatio: Float = 1.16f,
    ): VerticalLayoutSpec {
        val safeW = availW.coerceAtLeast(1f)
        val safeH = availH.coerceAtLeast(1f)
        val paragraphs = tokenizeVerticalCells(text.trim())

        val lo = (4f * density).coerceAtLeast(5f)
        val hi = minOf(28f * density, safeW / edgePadRatio, safeH / charHeightRatio).coerceAtLeast(lo)

        fun buildSpec(fontSize: Float): VerticalLayoutSpec {
            val cellH = fontSize * charHeightRatio
            val colStep = fontSize * colStepRatio
            val columns = layoutVerticalColumns(paragraphs, safeH, cellH)
            val maxRows = columns.maxOfOrNull { it.size } ?: 1
            val blockHeight = maxRows * cellH
            val totalWidth = if (columns.isEmpty()) 0f else (columns.size - 1) * colStep + fontSize * edgePadRatio
            return VerticalLayoutSpec(
                fontSize = fontSize,
                cellHeight = cellH,
                colStep = colStep,
                columns = columns,
                totalWidth = totalWidth,
                blockHeight = blockHeight,
            )
        }

        var searchLo = lo
        var searchHi = hi
        var bestSpec = buildSpec(lo)
        repeat(14) {
            val mid = (searchLo + searchHi) / 2f
            val candidate = buildSpec(mid)
            if (candidate.totalWidth <= safeW && candidate.blockHeight <= safeH) {
                bestSpec = candidate
                searchLo = mid
            } else {
                searchHi = mid
            }
        }

        // Strict fit safety guard: never overflow available box bounds even at minimum font size
        if (bestSpec.totalWidth > safeW || bestSpec.blockHeight > safeH) {
            val shrink = minOf(
                1f,
                safeW / bestSpec.totalWidth.coerceAtLeast(1f),
                safeH / bestSpec.blockHeight.coerceAtLeast(1f),
            )
            bestSpec = bestSpec.copy(
                fontSize = (bestSpec.fontSize * shrink).coerceAtLeast(4f),
                cellHeight = bestSpec.cellHeight * shrink,
                colStep = bestSpec.colStep * shrink,
                totalWidth = bestSpec.totalWidth * shrink,
                blockHeight = bestSpec.blockHeight * shrink,
            )
        }

        return bestSpec
    }

    fun drawVerticalMangaText(
        canvas: Canvas,
        text: String,
        rect: RectF,
        textColor: Int,
        density: Float,
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty() || rect.width() <= 4f || rect.height() <= 4f) return

        val padX = (rect.width() * 0.08f).coerceIn(3f * density, 10f * density)
        val padY = (rect.height() * 0.08f).coerceIn(3f * density, 10f * density)
        val availW = (rect.width() - padX * 2f).coerceAtLeast(1f)
        val availH = (rect.height() - padY * 2f).coerceAtLeast(1f)

        val spec = computeVerticalLayout(cleanText, availW, availH, density)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = spec.fontSize
        }

        // Guard against actual bold CJK font ascent+descent exceeding cellHeight
        var fm = paint.fontMetrics
        val actualGlyphH = fm.descent - fm.ascent
        if (actualGlyphH > spec.cellHeight && actualGlyphH > 0f) {
            val fitScale = (spec.cellHeight / actualGlyphH).coerceIn(0.6f, 1f)
            paint.textSize = spec.fontSize * fitScale
            fm = paint.fontMetrics
        }
        val activeFontSize = paint.textSize
        val baselineOffset = -(fm.ascent + fm.descent) / 2f

        val rightEdgeCenter = rect.centerX() + spec.totalWidth / 2f - spec.fontSize * 0.58f
        val startTop = rect.centerY() - spec.blockHeight / 2f

        canvas.save()
        canvas.clipRect(rect)
        spec.columns.forEachIndexed { colIndex, column ->
            val colCenterX = rightEdgeCenter - colIndex * spec.colStep
            column.forEachIndexed { rowIndex, cell ->
                val cellCenterY = startTop + rowIndex * spec.cellHeight + spec.cellHeight / 2f
                val baselineY = cellCenterY + baselineOffset
                if (cell.length == 2) {
                    // Draw paired punctuation like ！？ side-by-side in one vertical cell
                    paint.textSize = activeFontSize * 0.60f
                    val pairedFm = paint.fontMetrics
                    val pairedBaseline = cellCenterY - (pairedFm.ascent + pairedFm.descent) / 2f
                    canvas.drawText(cell[0].toString(), colCenterX - activeFontSize * 0.22f, pairedBaseline, paint)
                    canvas.drawText(cell[1].toString(), colCenterX + activeFontSize * 0.22f, pairedBaseline, paint)
                    paint.textSize = activeFontSize
                } else {
                    val ch = cell[0]
                    if (ch in upperRightShiftChars) {
                        canvas.drawText(
                            cell,
                            colCenterX + activeFontSize * 0.18f,
                            baselineY - activeFontSize * 0.16f,
                            paint,
                        )
                    } else {
                        canvas.drawText(cell, colCenterX, baselineY, paint)
                    }
                }
            }
        }
        canvas.restore()
    }

    private fun layoutVerticalColumns(
        paragraphs: List<List<String>>,
        availHeight: Float,
        cellHeight: Float,
    ): List<List<String>> {
        val maxCharsPerCol = max(1, floor(availHeight / cellHeight.coerceAtLeast(1f)).toInt())
        val columns = mutableListOf<List<String>>()
        for (para in paragraphs) {
            if (para.isEmpty()) {
                continue
            }
            var idx = 0
            while (idx < para.size) {
                val end = minOf(para.size, idx + maxCharsPerCol)
                columns += para.subList(idx, end)
                idx = end
            }
        }
        if (columns.isEmpty()) {
            columns += listOf("")
        }
        return columns
    }

    fun drawHorizontalMangaText(
        canvas: Canvas,
        text: String,
        rect: RectF,
        textColor: Int,
        density: Float,
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty() || rect.width() <= 4f || rect.height() <= 4f) return

        val padX = (rect.width() * 0.08f).coerceIn(3f * density, 10f * density)
        val padY = (rect.height() * 0.08f).coerceIn(3f * density, 10f * density)
        val availW = max(1, ceil((rect.width() - padX * 2f).toDouble()).toInt())
        val availH = (rect.height() - padY * 2f).coerceAtLeast(1f)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var lo = (4f * density).coerceAtLeast(5f)
        var hi = minOf(28f * density, availH * 0.78f).coerceAtLeast(lo)
        var bestLayout = buildHorizontalLayout(cleanText, textPaint, availW, lo)
        var bestSize = lo

        repeat(14) {
            val mid = (lo + hi) / 2f
            val layout = buildHorizontalLayout(cleanText, textPaint, availW, mid)
            if (layout.height <= availH) {
                bestLayout = layout
                bestSize = mid
                lo = mid
            } else {
                hi = mid
            }
        }

        // Extra step-down safety guard if even min font size overflows vertically
        var shrinkAttempts = 0
        while (bestLayout.height > availH && shrinkAttempts < 4) {
            bestSize = (bestSize * 0.85f).coerceAtLeast(4f)
            bestLayout = buildHorizontalLayout(cleanText, textPaint, availW, bestSize)
            shrinkAttempts++
        }

        canvas.save()
        canvas.clipRect(rect)
        val startX = rect.left + padX
        val startY = rect.centerY() - bestLayout.height / 2f
        canvas.translate(startX, startY)
        bestLayout.draw(canvas)
        canvas.restore()
    }

    private fun buildHorizontalLayout(
        text: String,
        paint: TextPaint,
        widthPx: Int,
        fontSize: Float,
    ): StaticLayout {
        paint.textSize = fontSize
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .build()
    }
}
