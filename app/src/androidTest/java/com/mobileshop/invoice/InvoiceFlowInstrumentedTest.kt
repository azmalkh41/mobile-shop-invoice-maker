package com.mobileshop.invoice

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mobileshop.invoice.database.AppDatabase
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceDraft
import com.mobileshop.invoice.models.InvoiceItem
import com.mobileshop.invoice.models.InvoiceLayout
import com.mobileshop.invoice.models.ShopProfile
import com.mobileshop.invoice.pdf.InvoicePdfGenerator
import com.mobileshop.invoice.pdf.PdfGenerationResult
import com.mobileshop.invoice.repository.InvoiceRepository
import com.mobileshop.invoice.repository.ShopRepository
import com.mobileshop.invoice.utils.DateUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class InvoiceFlowInstrumentedTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var invoiceRepository: InvoiceRepository
    private lateinit var shopRepository: ShopRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        invoiceRepository = InvoiceRepository(database)
        shopRepository = ShopRepository(database.shopDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun numberingEditingSnapshotSearchAndPdfRendering() = runBlocking {
        val shop = shopRepository.saveProfile(
            ShopProfile(
                shopName = "Mobile Point",
                address = "12 Market Road, Bengaluru",
                mobile = "9876543210",
                invoicePrefix = "INV",
                signatureName = "Authorised Signatory"
            )
        )

        val firstDraft = draft(
            customerName = "Ravi Kumar",
            customerMobile = "98765 00001",
            imei = "356789012345671"
        )
        val first = invoiceRepository.createInvoice(firstDraft, shop)
        assertEquals("INV001", first.invoiceNumber)
        assertEquals(1, first.sequenceNumber)

        val secondDraft = draft(
            customerName = "Anita Sharma",
            customerMobile = "9876500002",
            imei = "356789012345680"
        ).copy(paidPaise = 0)
        val second = invoiceRepository.createInvoice(secondDraft, shop)
        assertEquals("INV002", second.invoiceNumber)
        assertEquals(2, second.sequenceNumber)

        // Later shop edits must not rewrite the snapshot already issued.
        val updatedShop = shopRepository.saveProfile(shop.copy(shopName = "Mobile Point Pvt Ltd"))
        val thirdDraft = draft(
            customerName = "Vikram Rao",
            customerMobile = "9876500003",
            imei = "356789012345699"
        )
        val third = invoiceRepository.createInvoice(thirdDraft, updatedShop)
        assertEquals("INV003", third.invoiceNumber)
        assertEquals("Mobile Point", first.shop.name)
        assertEquals("Mobile Point Pvt Ltd", third.shop.name)

        // Editing keeps number, date, creation time, and snapshot.
        val edited = invoiceRepository.updateInvoice(
            first.id,
            firstDraft.copy(
                customerName = "Ravi Kumar",
                paidPaise = firstDraft.items.first().unitPricePaise - 1_000_00,
                items = firstDraft.items.map { it.copy(discountPaise = 1_000_00) }
            )
        )
        assertEquals("INV001", edited.invoiceNumber)
        assertEquals(1, edited.sequenceNumber)
        assertEquals(first.createdAtMillis, edited.createdAtMillis)
        assertEquals(first.invoiceDateMillis, edited.invoiceDateMillis)
        assertEquals("Mobile Point", edited.shop.name)
        assertEquals(1, edited.editCount)
        assertEquals(0L, edited.balancePaise)
        assertEquals(first.invoiceNumber, invoiceRepository.getInvoice(first.id)?.invoiceNumber)

        // Phone number search accepts spaces but matches normalized digits.
        val searchResults = invoiceRepository.observeFiltered(
            query = "98765 00001",
            fromMillis = 0L,
            toMillis = Long.MAX_VALUE,
            status = "ALL"
        ).first()
        assertEquals(1, searchResults.size)
        assertEquals("INV001", searchResults.first().invoiceNumber)

        // A5 single page, rendered with real text.
        val generator = InvoicePdfGenerator(context)
        val a5 = generator.generate(edited, InvoiceLayout.A5_SINGLE)
        val a5Success = assertPdf(a5, InvoiceLayout.A5_SINGLE, expectedPages = 1)
        assertPdfInk(a5Success.file, requireAllHalves = false)

        // A4 two-up: exactly one page with both customer and shop copy inked.
        val a4 = generator.generate(edited, InvoiceLayout.A4_TWO_UP)
        val a4Success = assertPdf(a4, InvoiceLayout.A4_TWO_UP, expectedPages = 1)
        assertPdfInk(a4Success.file, requireAllHalves = true)

        // A long A5 invoice must paginate rather than clip, and still open cleanly.
        val longDraft = firstDraft.copy(
            items = (1..30).map { index ->
                val item = firstDraft.items.first()
                item.copy(
                    id = 0,
                    position = index - 1,
                    model = "Galaxy Model $index",
                    imei1 = "35678901234${index.toString().padStart(4, '0')}",
                    imei2 = ""
                )
            }
        )
        val longInvoice = invoiceRepository.createInvoice(longDraft, shop)
        val a5Long = generator.generate(longInvoice, InvoiceLayout.A5_SINGLE)
        val longSuccess = assertPdf(
            a5Long,
            InvoiceLayout.A5_SINGLE,
            expectedPages = null,
            minimumPages = 2
        )
        assertPdfInk(longSuccess.file, requireAllHalves = false)
    }

    private fun draft(customerName: String, customerMobile: String, imei: String) =
        InvoiceDraft(
            customerName = customerName,
            customerMobile = customerMobile,
            customerAddress = "Indiranagar, Bengaluru",
            invoiceDateMillis = DateUtils.todayMillis(),
            items = listOf(
                InvoiceItem(
                    brand = "Samsung",
                    model = "Galaxy S24",
                    ram = "8 GB",
                    storage = "256 GB",
                    color = "Black",
                    imei1 = imei,
                    quantity = 1,
                    unitPricePaise = 79_999_00,
                    discountPaise = 250_00
                )
            ),
            paidPaise = 30_000_00
        )

    private fun assertPdf(
        result: PdfGenerationResult,
        layout: InvoiceLayout,
        expectedPages: Int?,
        minimumPages: Int = 1
    ): PdfGenerationResult.Success {
        assertTrue("PDF generation failed: $result", result is PdfGenerationResult.Success)
        val success = result as PdfGenerationResult.Success
        assertEquals(layout, success.layout)
        assertTrue("PDF file missing", success.file.isFile)
        assertTrue("PDF file is empty", success.file.length() > 0)
        val header = ByteArray(4)
        success.file.inputStream().use { assertEquals(4, it.read(header)) }
        assertEquals("%PDF", header.toString(Charsets.US_ASCII))
        val actualPages = ParcelFileDescriptor.open(
            success.file,
            ParcelFileDescriptor.MODE_READ_ONLY
        ).use { descriptor ->
            PdfRenderer(descriptor).use { it.pageCount }
        }
        assertEquals("Renderer page count", expectedPages ?: actualPages, actualPages)
        assertTrue("Expected at least $minimumPages pages, got $actualPages", actualPages >= minimumPages)
        assertEquals(actualPages, success.pageCount)
        return success
    }

    private fun assertPdfInk(file: File, requireAllHalves: Boolean) {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val page = renderer.openPage(0)
                try {
                    val bitmap = Bitmap.createBitmap(
                        page.width,
                        page.height,
                        Bitmap.Config.ARGB_8888
                    )
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    if (requireAllHalves) {
                        assertTrue("Top copy has no rendered content", bitmap.hasInk(0, 0, page.width, page.height / 2))
                        assertTrue("Bottom copy has no rendered content", bitmap.hasInk(0, page.height / 2, page.width, page.height))
                    } else {
                        assertTrue("PDF page has no rendered content", bitmap.hasInk(0, 0, page.width, page.height))
                    }
                    bitmap.recycle()
                } finally {
                    page.close()
                }
            }
        }
    }

    private fun Bitmap.hasInk(left: Int, top: Int, right: Int, bottom: Int): Boolean {
        var darkPixels = 0
        for (y in top until bottom step 4) {
            for (x in left until right step 4) {
                val color = getPixel(x, y)
                val luminance = (Color.red(color) + Color.green(color) + Color.blue(color)) / 3
                if (luminance < 230) darkPixels++
                if (darkPixels > 120) return true
            }
        }
        return false
    }
}
