package com.mobileshop.invoice.pdf

import android.graphics.Canvas
import android.graphics.Paint

internal object PdfText {

    fun lineHeight(paint: Paint): Float =
        (paint.fontMetrics.descent - paint.fontMetrics.ascent) + 0.25f

    /**
     * Wraps text to [maxWidth]. Explicit newlines are preserved. Long tokens
     * (e.g. an IMEI) are broken character by character so nothing is clipped.
     */
    fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        text.split('\n').forEach { paragraph ->
            if (paragraph.isBlank()) {
                result += ""
                return@forEach
            }
            var current = ""
            val words = paragraph.trim().split(Regex("\\s+"))
            words.forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) {
                        result += current
                        current = ""
                    }
                    if (paint.measureText(word) <= maxWidth) {
                        current = word
                    } else {
                        var chunk = ""
                        word.forEach { character ->
                            val next = chunk + character
                            if (chunk.isNotEmpty() && paint.measureText(next) > maxWidth) {
                                result += chunk
                                chunk = character.toString()
                            } else {
                                chunk = next
                            }
                        }
                        current = chunk
                    }
                }
            }
            if (current.isNotEmpty()) result += current
        }
        while (result.lastOrNull() == "") result.removeAt(result.lastIndex)
        return result
    }

    fun drawLines(
        canvas: Canvas,
        lines: List<String>,
        paint: Paint,
        left: Float,
        right: Float,
        top: Float,
        align: Paint.Align = Paint.Align.LEFT
    ): Float {
        if (lines.isEmpty()) return top
        val metrics = paint.fontMetrics
        var baseline = top - metrics.ascent
        val height = lineHeight(paint)
        paint.textAlign = align
        val x = when (align) {
            Paint.Align.LEFT -> left
            Paint.Align.CENTER -> (left + right) / 2f
            Paint.Align.RIGHT -> right
        }
        lines.forEach { line ->
            canvas.drawText(line, x, baseline, paint)
            baseline += height
        }
        return top + lines.size * height
    }

    fun blockHeight(lines: List<String>, paint: Paint): Float =
        lines.size * lineHeight(paint)

    fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return text.substring(0, end) + ellipsis
    }
}
