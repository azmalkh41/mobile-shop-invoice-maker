package com.mobileshop.invoice.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceItem
import com.mobileshop.invoice.models.InvoiceLayout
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TealInvoicePdfTest {

    private val context get() = RuntimeEnvironment.getApplication()

    private fun item(
        position: Int,
        brand: String = "OPPO",
        model: String = "A31",
        ram: String = "6 GB",
        storage: String = "128 GB",
        color: String = "Black",
        imei1: String = "872728767672766",
        imei2: String = "",
        qty: Int = 1,
        pricePaise: Long = 1_000_000,
        discountPaise: Long = 10_000
    ) = InvoiceItem(
        id = position + 1L,
        position = position,
        brand = brand,
        model = model,
        ram = ram,
        storage = storage,
        color = color,
        imei1 = imei1,
        imei2 = imei2,
        quantity = qty,
        unitPricePaise = pricePaise,
        discountPaise = discountPaise
    )

    private fun invoice(items: List<InvoiceItem>): Invoice {
        val subtotal = items.sumOf { it.grossPaise }
        val discount = items.sumOf { it.discountPaise }
        val grand = subtotal - discount
        val paid = grand / 2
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
            paidPaise = paid,
            balancePaise = grand - paid,
            totalQuantity = items.sumOf { it.quantity },
            shop = ShopSnapshot(
                name = "Khan Store",
                address = "Main Road, Barpeta",
                mobile = "8822968173",
                altMobile = "",
                signatureName = "Azmal",
                terms = "Goods once sold will not be taken back or exchanged.\nWarranty, if any, is as per the manufacturer's policy.",
                upiId = "khanstore@upi"
            )
        )
    }

    private fun sampleItems() = listOf(
        item(position = 0),
        item(
            position = 1,
            brand = "Samsung",
            model = "Galaxy M14 5G Smartphone",
            ram = "4 GB",
            storage = "128 GB",
            color = "Berry Blue",
            imei1 = "356789012345678",
            imei2 = "356789012345679",
            qty = 2,
            pricePaise = 1_349_900,
            discountPaise = 50_000
        )
    )

    @Test
    fun `teal A4 two-up renders customer and shop copies on one page`() {
        val teal = invoice(sampleItems()).toTealInvoice()
        val fonts = TealInvoicePdf.Fonts(context, false)
        val bitmap = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        TealInvoicePdf.drawTwoUpPage(canvas, fonts, teal, null)
        save(bitmap, "a4-two-up.png")
        assertTrue(hasInk(bitmap))
    }

    @Test
    fun `teal A4 renders 5 to 20 items on two pages`() {
        val items = (0 until 6).map { index ->
            sampleItems()[index % 2].copy(id = index + 1L, position = index)
        }
        val teal = invoice(items).toTealInvoice()
        val fonts = TealInvoicePdf.Fonts(context, false)
        listOf("CUSTOMER COPY" to "a4-page1-customer.png", "SHOP COPY" to "a4-page2-shop.png")
            .forEach { (label, fileName) ->
                val bitmap = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                TealInvoicePdf.drawSingleCopyPage(canvas, fonts, teal, label, null)
                save(bitmap, fileName)
                assertTrue(hasInk(bitmap))
            }
    }

    @Test
    fun `mapper keeps paise amounts exact and derives per-unit discount`() {
        val teal = invoice(sampleItems()).toTealInvoice()
        assertEquals("INV001", teal.no)
        assertEquals("Khan Store", teal.shop.name)
        assertEquals("Main Road, Barpeta", teal.shop.addressLine)
        assertEquals("8822968173", teal.shop.phone)
        assertEquals("khanstore@upi", teal.shop.upiId)
        assertEquals("Rakibul Islam", teal.customerName)
        assertEquals("Barpeta, Assam 781301", teal.customerAddress)
        // Item 1: ₹10,000 with ₹100 discount, qty 1.
        assertEquals(10_000.0, teal.items[0].rate, 0.0001)
        assertEquals(100.0, teal.items[0].discount, 0.0001)
        assertEquals(9_900.0, teal.items[0].amount, 0.0001)
        // Item 2: ₹13,499 with ₹500 line discount spread across qty 2.
        assertEquals(2, teal.items[1].qty)
        assertEquals(250.0, teal.items[1].discount, 0.0001)
        assertEquals(26_498.0, teal.items[1].amount, 0.0001)
        assertEquals(36_998.0, teal.subtotal, 0.0001)
        assertEquals(600.0, teal.discount, 0.0001)
        assertEquals(36_398.0, teal.total, 0.0001)
        assertEquals(18_199.0, teal.paidApplied, 0.0001)
        assertEquals(18_199.0, teal.balance, 0.0001)
        assertEquals(TealStatus.PARTIAL, teal.status)
    }

    @Test
    fun `page count is one sheet for 1 to 4 items and two pages for 5 to 20`() {
        assertEquals(1, TealInvoicePdf.pageCount(1))
        assertEquals(1, TealInvoicePdf.pageCount(4))
        assertEquals(2, TealInvoicePdf.pageCount(5))
        assertEquals(2, TealInvoicePdf.pageCount(20))
    }

    @Test
    fun `more than 20 items returns TooLarge for the A4 teal layout`() {
        val items = (0 until 21).map { sampleItems()[0].copy(id = it + 1L, position = it) }
        val result = InvoicePdfGenerator(context).generate(invoice(items), InvoiceLayout.A4_TWO_UP)
        assertTrue(result is PdfGenerationResult.TooLarge)
        assertTrue((result as PdfGenerationResult.TooLarge).message.contains("20 items"))
    }

    @Test
    fun `default layout is the teal A4 two-copy design`() {
        assertEquals(InvoiceLayout.A4_TWO_UP, InvoiceLayout.fromKey(null))
    }

    private fun hasInk(bitmap: Bitmap): Boolean {
        for (y in 0 until bitmap.height step 4) {
            for (x in 0 until bitmap.width step 4) {
                if (bitmap.getPixel(x, y) != Color.WHITE) return true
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
