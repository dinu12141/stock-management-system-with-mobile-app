package com.stockline.fieldsales.receipt

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import kotlin.math.ceil

object ReceiptBitmapRenderer {
    fun containsNonAscii(text: String): Boolean = text.any { it.code >= 128 }

    fun pixelWidthForColumns(columns: Int): Int = when {
        columns <= 34 -> 384   // 58mm (48 bytes/row)
        columns <= 44 -> 512   // 76mm (64 bytes/row)
        columns <= 52 -> 576   // 80mm (72 bytes/row)
        else -> 832            // 110mm (104 bytes/row)
    }

    private sealed interface RenderedRow {
        val heightPx: Int
        data class Blank(override val heightPx: Int) : RenderedRow
        data class Divider(val doubleLine: Boolean, override val heightPx: Int) : RenderedRow
        data class Centered(val text: String, val paint: Paint, override val heightPx: Int, val baseline: Float) : RenderedRow
        data class LeftRight(val left: String, val right: String, val leftPaint: Paint, val rightPaint: Paint, override val heightPx: Int, val baseline: Float) : RenderedRow
        data class SingleLeft(val text: String, val paint: Paint, override val heightPx: Int, val baseline: Float) : RenderedRow
    }

    fun toRasterEscPosBytes(
        receiptText: String,
        columns: Int = 32,
        autoCut: Boolean = false,
        extraFeedLines: Int = 3,
    ): ByteArray {
        val widthPx = pixelWidthForColumns(columns)
        val rawLines = receiptText.trimEnd('\r', '\n').split("\n")

        val horizontalMargin = 8f
        val usableWidth = widthPx - horizontalMargin * 2f
        val baseSize = when {
            widthPx <= 384 -> 20f
            widthPx <= 512 -> 21f
            widthPx <= 576 -> 22f
            else -> 24f
        }

        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.SANS_SERIF
            textSize = baseSize
        }
        val boldPaint = Paint(regularPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerPaint = Paint(regularPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = baseSize + 8f
        }
        val subHeaderPaint = Paint(regularPaint).apply {
            textSize = (baseSize - 3f).coerceAtLeast(15f)
        }
        val itemTitlePaint = Paint(regularPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = baseSize + 4f
        }
        val itemPricePaint = Paint(regularPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = baseSize + 1f
        }
        val metaPaint = Paint(regularPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = baseSize + 2.5f
        }
        val footerPaint = Paint(regularPaint).apply {
            textSize = (baseSize - 3.5f).coerceAtLeast(14f)
        }

        val rows = mutableListOf<RenderedRow>()
        var dividerCount = 0
        var passedItemHeader = false

        for ((index, raw) in rawLines.withIndex()) {
            val line = raw.trimEnd('\r')
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                rows += RenderedRow.Blank((baseSize * 0.55f).toInt().coerceAtLeast(10))
                continue
            }

            if (trimmed.length >= 8 && trimmed.all { it == '=' || it == '-' }) {
                dividerCount++
                val isDouble = trimmed.all { it == '=' }
                rows += RenderedRow.Divider(doubleLine = isDouble, heightPx = if (isDouble) 12 else 10)
                continue
            }

            val isCompanyTitle = index == 0
            val isSubHeader = dividerCount == 0 && index > 0
            val isPoweredBy = trimmed.startsWith("Powered by Cosmo Solutions", ignoreCase = true) ||
                trimmed == "0717266563"
            val isItemsSection = dividerCount in 2..3 && passedItemHeader
            val isMetaSection = dividerCount == 1 && (
                trimmed.startsWith("Invoice:", ignoreCase = true) ||
                    trimmed.startsWith("Date:", ignoreCase = true) ||
                    trimmed.startsWith("Officer:", ignoreCase = true) ||
                    trimmed.startsWith("Shop:", ignoreCase = true) ||
                    trimmed.startsWith("Area:", ignoreCase = true)
                )
            if (trimmed.startsWith("Item") && trimmed.contains("Amount")) {
                passedItemHeader = true
            }

            val isHeader = isCompanyTitle || trimmed.contains("COSMO STOCK")
            val isEmphasis = isHeader ||
                trimmed.startsWith("Total:") ||
                trimmed.startsWith("Balance:") ||
                trimmed.startsWith("Collected:") ||
                trimmed.startsWith("Remaining:") ||
                trimmed.contains("COPY / REPRINT") ||
                (trimmed.startsWith("Item") && trimmed.contains("Amount"))

            // Check if line has a left-right column split (at least 2 consecutive spaces inside trimmed text)
            val gapMatch = Regex("^(.*?)\\s{2,}(\\S.*)$").find(trimmed)
            if (gapMatch != null) {
                val leftText = gapMatch.groupValues[1].trim()
                val rightText = gapMatch.groupValues[2].trim()
                val basePairPaint = when {
                    isEmphasis -> boldPaint
                    isMetaSection -> metaPaint
                    isItemsSection -> itemPricePaint
                    else -> regularPaint
                }
                val lp = fitPaintForWidth(
                    basePairPaint,
                    leftText,
                    usableWidth * 0.58f,
                )
                val rp = fitPaintForWidth(
                    basePairPaint,
                    rightText,
                    usableWidth - lp.measureText(leftText) - 12f,
                )
                val fm = if (lp.textSize >= rp.textSize) lp.fontMetrics else rp.fontMetrics
                val h = ceil(fm.descent - fm.ascent + 7f).toInt()
                rows += RenderedRow.LeftRight(leftText, rightText, lp, rp, h, -fm.ascent + 2f)
                continue
            }

            // Centered lines: leading 2+ spaces in raw line, or header/address/phone/thank-you/footer lines
            val isCentered = isCompanyTitle || isSubHeader || isPoweredBy ||
                (line.startsWith("  ") && !trimmed.startsWith("x ") && !trimmed.contains("LKR ")) ||
                trimmed.startsWith("Thank you") ||
                trimmed.startsWith("CREDIT COLLECTION") ||
                trimmed.startsWith("Bluetooth printer ready") ||
                trimmed.startsWith("PRINTER ALIGNMENT")

            if (isCentered) {
                val targetPaint = when {
                    isCompanyTitle -> headerPaint
                    isPoweredBy -> footerPaint
                    isSubHeader -> subHeaderPaint
                    isEmphasis -> boldPaint
                    else -> regularPaint
                }
                val p = fitPaintForWidth(
                    targetPaint,
                    trimmed,
                    usableWidth,
                )
                val fm = p.fontMetrics
                val h = ceil(fm.descent - fm.ascent + 7f).toInt()
                rows += RenderedRow.Centered(trimmed, p, h, -fm.ascent + 2f)
                continue
            }

            // Standard left-aligned or Sinhala wrapped text (larger bold for product items!)
            val p = when {
                isItemsSection -> itemTitlePaint
                isMetaSection -> metaPaint
                isEmphasis -> boldPaint
                else -> regularPaint
            }
            val chunks = breakByWidth(trimmed, p, usableWidth)
            val fm = p.fontMetrics
            val h = ceil(fm.descent - fm.ascent + 8f).toInt()
            for (chunk in chunks) {
                rows += RenderedRow.SingleLeft(chunk, p, h, -fm.ascent + 2f)
            }
        }

        val totalHeight = (rows.sumOf { it.heightPx } + 16).coerceAtLeast(32)
        val bitmap = Bitmap.createBitmap(widthPx, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val linePaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
        }

        var y = 8f
        for (row in rows) {
            when (row) {
                is RenderedRow.Blank -> Unit
                is RenderedRow.Divider -> {
                    val midY = y + row.heightPx / 2f
                    if (row.doubleLine) {
                        linePaint.strokeWidth = 2f
                        canvas.drawLine(horizontalMargin, midY - 2f, widthPx - horizontalMargin, midY - 2f, linePaint)
                        canvas.drawLine(horizontalMargin, midY + 2f, widthPx - horizontalMargin, midY + 2f, linePaint)
                    } else {
                        linePaint.strokeWidth = 1.5f
                        var dx = horizontalMargin
                        while (dx < widthPx - horizontalMargin) {
                            val endX = minOf(dx + 6f, widthPx - horizontalMargin)
                            canvas.drawLine(dx, midY, endX, midY, linePaint)
                            dx += 10f
                        }
                    }
                }
                is RenderedRow.Centered -> {
                    val cp = Paint(row.paint).apply { textAlign = Paint.Align.CENTER }
                    canvas.drawText(row.text, widthPx / 2f, y + row.baseline, cp)
                }
                is RenderedRow.LeftRight -> {
                    val lp = Paint(row.leftPaint).apply { textAlign = Paint.Align.LEFT }
                    val rp = Paint(row.rightPaint).apply { textAlign = Paint.Align.RIGHT }
                    canvas.drawText(row.left, horizontalMargin, y + row.baseline, lp)
                    canvas.drawText(row.right, widthPx - horizontalMargin, y + row.baseline, rp)
                }
                is RenderedRow.SingleLeft -> {
                    canvas.drawText(row.text, horizontalMargin, y + row.baseline, row.paint)
                }
            }
            y += row.heightPx
        }

        return encodeBitmapToEscPos(bitmap, autoCut = autoCut, extraFeedLines = extraFeedLines).also {
            bitmap.recycle()
        }
    }

    private fun fitPaintForWidth(base: Paint, text: String, maxWidth: Float): Paint {
        val measured = base.measureText(text)
        if (measured <= maxWidth || measured <= 0f) return base
        val ratio = (maxWidth / measured).coerceIn(0.62f, 1f)
        return Paint(base).apply {
            textSize = (base.textSize * ratio).coerceAtLeast(13f)
        }
    }

    private fun breakByWidth(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (paint.measureText(text) <= maxWidth) return listOf(text)
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current.clear()
                current.append(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines += current.toString()
                    current.clear()
                }
                if (paint.measureText(word) <= maxWidth) {
                    current.append(word)
                } else {
                    var start = 0
                    while (start < word.length) {
                        val count = paint.breakText(word, start, word.length, true, maxWidth, null).coerceAtLeast(1)
                        lines += word.substring(start, start + count)
                        start += count
                    }
                }
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return if (lines.isEmpty()) listOf("") else lines
    }

    private fun encodeBitmapToEscPos(
        bitmap: Bitmap,
        autoCut: Boolean,
        extraFeedLines: Int,
    ): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val bytesPerRow = (width + 7) / 8
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40)) // ESC @ initialize

        // Send raster image in horizontal bands of max 256 px height so printer buffer never overflows
        val maxBandHeight = 256
        var yOffset = 0
        while (yOffset < height) {
            val bandHeight = minOf(maxBandHeight, height - yOffset)
            val xL = (bytesPerRow and 0xFF).toByte()
            val xH = ((bytesPerRow shr 8) and 0xFF).toByte()
            val yL = (bandHeight and 0xFF).toByte()
            val yH = ((bandHeight shr 8) and 0xFF).toByte()
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, xL, xH, yL, yH))

            for (row in 0 until bandHeight) {
                val py = yOffset + row
                val rowBase = py * width
                for (bx in 0 until bytesPerRow) {
                    var byteVal = 0
                    val pxStart = bx * 8
                    for (bit in 0 until 8) {
                        val px = pxStart + bit
                        if (px < width) {
                            val color = pixels[rowBase + px]
                            val r = (color shr 16) and 0xFF
                            val g = (color shr 8) and 0xFF
                            val b = color and 0xFF
                            val luminance = (r * 299 + g * 587 + b * 114) / 1000
                            if (luminance < 168) {
                                byteVal = byteVal or (1 shl (7 - bit))
                            }
                        }
                    }
                    out.write(byteVal)
                }
            }
            yOffset += bandHeight
        }

        repeat(extraFeedLines.coerceIn(1, 8)) {
            out.write('\n'.code)
        }
        if (autoCut) {
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        }
        return out.toByteArray()
    }
}
