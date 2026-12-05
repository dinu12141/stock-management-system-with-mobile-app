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

    fun toRasterEscPosBytes(
        receiptText: String,
        columns: Int = 32,
        autoCut: Boolean = false,
        extraFeedLines: Int = 3,
    ): ByteArray {
        val widthPx = pixelWidthForColumns(columns)
        val rawLines = receiptText.trimEnd('\r', '\n').split("\n")

        // Choose base monospace text size so `columns` ASCII characters fit comfortably within widthPx
        val horizontalMargin = 8f
        val usableWidth = widthPx - horizontalMargin * 2f
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.MONOSPACE
            textSize = 22f
        }
        val probe = "W".repeat(columns.coerceAtLeast(24))
        val measuredProbe = monoPaint.measureText(probe).coerceAtLeast(1f)
        val baseTextSize = (22f * (usableWidth / measuredProbe)).coerceIn(14f, 26f)
        monoPaint.textSize = baseTextSize

        val boldMonoPaint = Paint(monoPaint).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val sinhalaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.SANS_SERIF
            textSize = (baseTextSize * 1.12f).coerceIn(16f, 28f)
        }
        val sinhalaBoldPaint = Paint(sinhalaPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        // Pre-layout lines (wrapping long Sinhala lines if needed so nothing clips)
        data class DrawLine(val text: String, val paint: Paint, val heightPx: Int, val baselineOffset: Float)
        val laidOut = mutableListOf<DrawLine>()

        for ((index, raw) in rawLines.withIndex()) {
            val line = raw.trimEnd('\r')
            val isHeader = index == 0 || line.contains("COSMO STOCK")
            val isEmphasis = isHeader ||
                line.trimStart().startsWith("Total:") ||
                line.trimStart().startsWith("Balance:") ||
                line.trimStart().startsWith("Collected:") ||
                line.trimStart().startsWith("Remaining:") ||
                line.contains("COPY / REPRINT")
            val hasUnicode = containsNonAscii(line)

            if (line.isBlank()) {
                val h = (baseTextSize * 0.7f).toInt().coerceAtLeast(10)
                laidOut += DrawLine("", monoPaint, h, h * 0.8f)
                continue
            }

            if (!hasUnicode) {
                val p = if (isEmphasis) boldMonoPaint else monoPaint
                val fm = p.fontMetrics
                val h = ceil(fm.descent - fm.ascent + 6f).toInt()
                laidOut += DrawLine(line, p, h, -fm.ascent + 2f)
            } else {
                val p = if (isEmphasis) sinhalaBoldPaint else sinhalaPaint
                // Break line by pixel width if it exceeds usableWidth
                val chunks = breakByWidth(line.trim(), p, usableWidth)
                val fm = p.fontMetrics
                val h = ceil(fm.descent - fm.ascent + 7f).toInt()
                for (chunk in chunks) {
                    laidOut += DrawLine(chunk, p, h, -fm.ascent + 2f)
                }
            }
        }

        val totalHeight = (laidOut.sumOf { it.heightPx } + 16).coerceAtLeast(32)
        val bitmap = Bitmap.createBitmap(widthPx, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        var y = 8f
        for (dl in laidOut) {
            if (dl.text.isNotEmpty()) {
                canvas.drawText(dl.text, horizontalMargin, y + dl.baselineOffset, dl.paint)
            }
            y += dl.heightPx
        }

        return encodeBitmapToEscPos(bitmap, autoCut = autoCut, extraFeedLines = extraFeedLines).also {
            bitmap.recycle()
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
