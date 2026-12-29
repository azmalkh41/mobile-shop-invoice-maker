package com.mobileshop.invoice.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.mobileshop.invoice.models.UpiPayment
import com.mobileshop.invoice.pdf.QrCodeRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class QrImageDecoderTest {

    private fun qrBitmap(content: String): Bitmap {
        val bitmap = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        QrCodeRenderer.draw(canvas, content, 0f, 0f, 480f)
        return bitmap
    }

    @Test
    fun `decodes a UPI QR drawn like the invoice QR`() {
        val payload = "upi://pay?pa=khanstore@upi&pn=Khan%20Store&cu=INR"
        val bitmap = qrBitmap(payload)
        val decoded = QrImageDecoder.decode(bitmap)
        assertEquals(payload, decoded)
        assertEquals("khanstore@upi", UpiPayment.extractUpiId(decoded.orEmpty()))
    }

    @Test
    fun `returns null for an image without a QR code`() {
        val blank = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        Canvas(blank).drawColor(Color.WHITE)
        assertNull(QrImageDecoder.decode(blank))
    }

    @Test
    fun `decodes a QR code from a saved image file`() {
        val payload = "upi://pay?pa=shop.name@okhdfcbank&pn=Shop&cu=INR"
        val file = File.createTempFile("qr-scan-test", ".png")
        try {
            qrBitmap(payload).compress(Bitmap.CompressFormat.PNG, 100, file.outputStream())
            assertEquals(payload, QrImageDecoder.decodeFile(file))
        } finally {
            file.delete()
        }
    }
}
