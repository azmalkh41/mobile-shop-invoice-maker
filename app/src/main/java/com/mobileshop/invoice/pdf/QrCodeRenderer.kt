package com.mobileshop.invoice.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Draws a QR code directly into the PDF canvas as vector rectangles. Keeping
 * the matrix as vectors makes the printed code crisp at any printer DPI and
 * avoids allocating a Bitmap. The encoder is bundled with the app, so no
 * internet connection or image service is used.
 */
internal object QrCodeRenderer {
    private const val QUIET_ZONE_MODULES = 4

    fun draw(canvas: Canvas, content: String, left: Float, top: Float, size: Float): Boolean {
        if (size <= 0f || content.isBlank()) return false
        val matrix = try {
            QRCodeWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                0,
                0,
                mapOf(
                    EncodeHintType.CHARACTER_SET to "UTF-8",
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                    EncodeHintType.MARGIN to 0
                )
            )
        } catch (_: Exception) {
            return false
        }
        val modules = matrix.width
        if (modules <= 0) return false

        val totalModules = modules + QUIET_ZONE_MODULES * 2
        val moduleSize = size / totalModules
        val originX = left + QUIET_ZONE_MODULES * moduleSize
        val originY = top + QUIET_ZONE_MODULES * moduleSize

        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val black = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        canvas.drawRect(left, top, left + size, top + size, white)

        // Merge adjacent dark modules into runs to keep the PDF compact.
        for (y in 0 until modules) {
            var runStart = -1
            for (x in 0..modules) {
                val dark = x < modules && matrix.get(x, y)
                if (dark && runStart < 0) {
                    runStart = x
                } else if (!dark && runStart >= 0) {
                    canvas.drawRect(
                        originX + runStart * moduleSize,
                        originY + y * moduleSize,
                        originX + x * moduleSize,
                        originY + (y + 1) * moduleSize,
                        black
                    )
                    runStart = -1
                }
            }
        }
        return true
    }
}
