package com.mobileshop.invoice.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceItem
import com.mobileshop.invoice.models.ShopSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the invoice pages on the JVM with Robolectric so the layout can be
 * checked without a device, and writes PNGs to build/reports/invoice-samples.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class InvoicePageRendererTest {

    private fun sampleInvoice(upiId: String = "khanstore@upi"): Invoice {
        val items = listOf(
            InvoiceItem(
                id = 1,
                position = 0,
                brand = "OPPO",
                model = "A31",
                ram = "6 GB",
                storage = "128 GB",
                color = "Black",
                imei1 = "872728767672766",
                imei2 = "",
                quantity = 1,
                unitPricePaise = 1_000_000,
                discountPaise = 10_000
            ),
            InvoiceItem(
                id = 2,
                position = 1,
                brand = "Samsung",
                model = "Galaxy M14 5G Smartphone",
                ram = "4 GB",
                storage = "128 GB",
                color = "Berry Blue",
                imei1 = "356789012345678",
                imei2 = "356789012345679",
                quantity = 2,
                unitPricePaise = 1_349_900,
                discountPaise = 50_000
            )
        )
        val subtotal = items.sumOf { it.grossPaise }
        val discount = items.sumOf { it.discountPaise }
        val grand = subtotal - discount
        return Invoice(
            id = 1,
            invoiceNumber = "INV001",
            sequenceNumber = 1,
            invoicePrefix = "INV",
            invoiceDateMillis = 1_780_000_000_000,
            createdAtMillis = 1_780_000_000_000,
            updatedAtMillis = 1_780_000_000_000,
            editCount = 0,
            customerName = "Rakibul Islam",
            customerMobile = "9127236448",
            customerAddress = "Barpeta, Assam 781301",
            items = items,
            subtotalPaise = subtotal,
            discountPaise = discount,
            grandTotalPaise = grand,
            paidPaise = grand / 2,
            balancePaise = grand - grand / 2,
            totalQuantity = items.sumOf { it.quantity },
            shop = ShopSnapshot(
                name = "Khan Store",
                address = "Main Road, Barpeta",
                mobile = "8822968173",
                altMobile = "",
                signatureName = "Azmal",
                terms = "Goods once sold will not be taken back or exchanged.\nWarranty, if any, is as per the manufacturer's policy.",
                upiId = upiId
            )
        )
    }

    @Test
    fun `A5 invoice fits on a single page and renders`() {
        val renderer = InvoicePageRenderer(
            invoice = sampleInvoice(),
            pageWidth = 420f,
            pageHeight = 595f,
            compact = false,
            typefaces = PdfTypefaces.from(RuntimeEnvironment.getApplication())
        )
        val plans = renderer.pagePlans()
        assertEquals(1, plans.size)
        val bitmap = Bitmap.createBitmap(420, 595, Bitmap.Config.ARGB_8888)
        renderer.drawPage(Canvas(bitmap), plans.first(), 1, plans.size)
        save(bitmap, "a5-invoice.png")
        assertTrue(hasInk(bitmap))
    }

    @Test
    fun `missing UPI ID still renders a placeholder invoice`() {
        val renderer = InvoicePageRenderer(
            invoice = sampleInvoice(upiId = ""),
            pageWidth = 420f,
            pageHeight = 595f,
            compact = false,
            typefaces = PdfTypefaces.from(RuntimeEnvironment.getApplication())
        )
        val plans = renderer.pagePlans()
        val bitmap = Bitmap.createBitmap(420, 595, Bitmap.Config.ARGB_8888)
        renderer.drawPage(Canvas(bitmap), plans.first(), 1, plans.size)
        save(bitmap, "a5-no-upi.png")
        assertTrue(hasInk(bitmap))
    }

    @Test
    fun `QR renderer draws a square matrix for a UPI URI`() {
        val bitmap = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        val ok = QrCodeRenderer.draw(
            canvas,
            "upi://pay?pa=khanstore@upi&pn=Khan%20Store&am=1234.56&cu=INR",
            0f,
            0f,
            160f
        )
        assertTrue(ok)
        save(bitmap, "upi-qr.png")
        assertTrue(hasInk(bitmap))
    }

    @Test
    fun `long invoice paginates in A5 mode`() {
        val base = sampleInvoice()
        val manyItems = (0 until 26).map { index ->
            base.items[index % base.items.size].copy(id = index.toLong() + 1, position = index)
        }
        val subtotal = manyItems.sumOf { it.grossPaise }
        val discount = manyItems.sumOf { it.discountPaise }
        val grand = subtotal - discount
        val invoice = base.copy(
            items = manyItems,
            subtotalPaise = subtotal,
            discountPaise = discount,
            grandTotalPaise = grand,
            paidPaise = 0,
            balancePaise = grand,
            totalQuantity = manyItems.sumOf { it.quantity }
        )
        val renderer = InvoicePageRenderer(invoice, 420f, 595f, compact = false, typefaces = PdfTypefaces.from(RuntimeEnvironment.getApplication()))
        val plans = renderer.pagePlans()
        assertTrue(plans.size > 1)
        plans.forEachIndexed { index, plan ->
            val bitmap = Bitmap.createBitmap(420, 595, Bitmap.Config.ARGB_8888)
            renderer.drawPage(Canvas(bitmap), plan, index + 1, plans.size)
            if (index == plans.lastIndex) save(bitmap, "a5-multipage-last.png")
        }
    }

    private fun hasInk(bitmap: Bitmap): Boolean {
        for (y in 0 until bitmap.height step 4) {
            for (x in 0 until bitmap.width step 4) {
                if (bitmap.getPixel(x, y) != android.graphics.Color.WHITE) return true
            }
        }
        return false
    }

    private fun save(bitmap: Bitmap, name: String) {
        val dir = File("build/reports/invoice-samples").apply { mkdirs() }
        val file = File(dir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertNotNull(file.takeIf { it.length() > 0 })
    }
}
