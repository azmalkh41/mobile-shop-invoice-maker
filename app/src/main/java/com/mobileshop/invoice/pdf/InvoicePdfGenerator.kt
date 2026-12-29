package com.mobileshop.invoice.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceLayout
import java.io.File
import java.io.FileOutputStream

sealed interface PdfGenerationResult {
    data class Success(
        val file: File,
        val pageCount: Int,
        val layout: InvoiceLayout,
        val pageWidthPt: Int,
        val pageHeightPt: Int
    ) : PdfGenerationResult

    data class TooLarge(
        val message: String,
        val layout: InvoiceLayout
    ) : PdfGenerationResult

    data class Failure(val message: String) : PdfGenerationResult
}

class InvoicePdfGenerator(context: Context) {
    private val outputDir = File(context.cacheDir, "invoices").apply { mkdirs() }
    private val appContext = context.applicationContext

    private fun typefaces(): PdfTypefaces = PdfTypefaces.from(appContext)

    /**
     * Renders the invoice to a self-contained PDF. Call from a background dispatcher.
     *
     * A5_SINGLE: one A5 portrait page per rendered sheet; long invoices paginate
     *            automatically with a repeated table header.
     * A4_TWO_UP: teal A4 design — up to 4 items print as customer + shop copies
     *            on one A4 sheet with a cut guide; 5–20 items print as two A4
     *            pages (customer copy, then shop copy). More than 20 items
     *            returns TooLarge so the user can switch to A5 single.
     */
    fun generate(invoice: Invoice, layout: InvoiceLayout): PdfGenerationResult {
        val file = File(outputDir, fileNameFor(invoice, layout))
        return try {
            when (layout) {
                InvoiceLayout.A5_SINGLE -> generateA5(invoice, file)
                InvoiceLayout.A4_TWO_UP -> generateTwoUp(invoice, file)
            }
        } catch (e: PdfContentTooLargeException) {
            PdfGenerationResult.TooLarge(
                message = e.message ?: "The invoice is too large for this layout.",
                layout = layout
            )
        } catch (e: Exception) {
            PdfGenerationResult.Failure(
                message = e.message ?: "Could not generate the invoice PDF."
            )
        }
    }

    private fun generateA5(invoice: Invoice, file: File): PdfGenerationResult {
        val renderer = InvoicePageRenderer(
            invoice = invoice,
            pageWidth = A5_WIDTH.toFloat(),
            pageHeight = A5_HEIGHT.toFloat(),
            compact = false,
            typefaces = typefaces()
        )
        val plans = renderer.pagePlans()
        val document = PdfDocument()
        try {
            plans.forEachIndexed { index, plan ->
                val pageInfo = PdfDocument.PageInfo.Builder(A5_WIDTH, A5_HEIGHT, index + 1).create()
                val page = document.startPage(pageInfo)
                renderer.drawPage(page.canvas, plan, index + 1, plans.size)
                document.finishPage(page)
            }
            writeAtomically(document, file)
        } finally {
            document.close()
        }
        return PdfGenerationResult.Success(
            file = file,
            pageCount = plans.size,
            layout = InvoiceLayout.A5_SINGLE,
            pageWidthPt = A5_WIDTH,
            pageHeightPt = A5_HEIGHT
        )
    }

    private fun generateTwoUp(invoice: Invoice, file: File): PdfGenerationResult {
        if (invoice.items.size > TealInvoicePdf.MAX_ITEMS) {
            throw PdfContentTooLargeException(
                "This A4 design supports up to ${TealInvoicePdf.MAX_ITEMS} items per invoice. " +
                    "Print it as an A5 single or split the invoice."
            )
        }
        val tealInvoice = invoice.toTealInvoice()
        val temp = File.createTempFile("invoice-", ".pdf", outputDir)
        try {
            TealInvoicePdf.write(appContext, tealInvoice, temp)
            if (temp.length() <= 0L) error("The generated PDF is empty")
            if (file.exists() && !file.delete()) {
                error("Could not replace the previous PDF")
            }
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
        return PdfGenerationResult.Success(
            file = file,
            pageCount = TealInvoicePdf.pageCount(invoice.items.size),
            layout = InvoiceLayout.A4_TWO_UP,
            pageWidthPt = A4_WIDTH,
            pageHeightPt = A4_HEIGHT
        )
    }

    private fun writeAtomically(document: PdfDocument, destination: File) {
        val temp = File.createTempFile("invoice-", ".pdf", outputDir)
        try {
            FileOutputStream(temp).use { output ->
                document.writeTo(output)
                output.flush()
            }
            if (temp.length() <= 0L) error("The generated PDF is empty")
            if (destination.exists() && !destination.delete()) {
                error("Could not replace the previous PDF")
            }
            if (!temp.renameTo(destination)) {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
            }
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    fun fileNameFor(invoice: Invoice, layout: InvoiceLayout): String {
        val safeNumber = invoice.invoiceNumber
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "invoice-${invoice.id}" }
        return "$safeNumber-${layout.key.lowercase()}.pdf"
    }

    fun suggestedExportName(invoice: Invoice): String {
        val safeNumber = invoice.invoiceNumber
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "invoice-${invoice.id}" }
        return "$safeNumber.pdf"
    }

    companion object {
        const val A5_WIDTH = 420
        const val A5_HEIGHT = 595
        const val A4_WIDTH = 595
        const val A4_HEIGHT = 842
        val HALF_A4_HEIGHT = A4_HEIGHT / 2f
    }
}
