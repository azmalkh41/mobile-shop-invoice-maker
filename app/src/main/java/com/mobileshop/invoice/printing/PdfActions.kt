package com.mobileshop.invoice.printing

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.print.PrintDocumentAdapter
import androidx.core.content.FileProvider
import com.mobileshop.invoice.models.InvoiceLayout
import java.io.File

object PdfActions {

    fun print(
        context: Context,
        pdfFile: File,
        jobName: String,
        pageCount: Int,
        layout: InvoiceLayout
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val mediaSize = when (layout) {
            InvoiceLayout.A5_SINGLE -> PrintAttributes.MediaSize.ISO_A5
            InvoiceLayout.A4_TWO_UP -> PrintAttributes.MediaSize.ISO_A4
        }
        val attributes = PrintAttributes.Builder()
            .setMediaSize(mediaSize)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build()
        val adapter: PrintDocumentAdapter = InvoicePrintAdapter(
            pdfFile = pdfFile,
            jobName = jobName,
            pageCount = pageCount
        )
        printManager.print(jobName, adapter, attributes)
    }

    fun share(context: Context, pdfFile: File, invoiceNumber: String) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Invoice $invoiceNumber")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share invoice PDF"))
        } catch (_: ActivityNotFoundException) {
            // No share target installed — the file can still be exported from the preview.
        }
    }
}

object PdfExport {
    fun copyTo(
        pdfFile: File,
        openOutputStream: () -> java.io.OutputStream?
    ): Result<Unit> = runCatching {
        openOutputStream()?.use { output ->
            pdfFile.inputStream().use { input ->
                input.copyTo(output)
                output.flush()
            }
        } ?: error("Could not open the selected destination")
        Unit
    }
}
