package com.mobileshop.invoice.ui.screens.preview

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mobileshop.invoice.InvoiceApplication
import com.mobileshop.invoice.data.PreferencesRepository
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceLayout
import com.mobileshop.invoice.pdf.InvoicePdfGenerator
import com.mobileshop.invoice.pdf.PdfGenerationResult
import com.mobileshop.invoice.printing.PdfExport
import com.mobileshop.invoice.repository.InvoiceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PreviewUiState(
    val loading: Boolean = true,
    val generating: Boolean = false,
    val invoice: Invoice? = null,
    val layout: InvoiceLayout = InvoiceLayout.A4_TWO_UP,
    val pages: List<Bitmap> = emptyList(),
    val totalPageCount: Int = 0,
    val previewLimited: Boolean = false,
    val pdfFile: File? = null,
    val pageWidthPt: Int = 0,
    val pageHeightPt: Int = 0,
    val error: String? = null,
    val tooLargeMessage: String? = null,
    val justSaved: Boolean = false,
    val message: String? = null,
    val messageIsError: Boolean = false
) {
    val busy: Boolean get() = loading || generating
    val canExport: Boolean get() = pdfFile != null && !busy
}

class InvoicePreviewViewModel(
    private val invoiceId: Long,
    private val layoutArg: String,
    justSaved: Boolean,
    private val invoiceRepository: InvoiceRepository,
    private val preferencesRepository: PreferencesRepository,
    private val pdfGenerator: InvoicePdfGenerator,
    private val contentResolver: ContentResolver
) : ViewModel() {

    private val _uiState = MutableStateFlow(PreviewUiState(justSaved = justSaved))
    val uiState: StateFlow<PreviewUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            try {
                val invoice = withContext(Dispatchers.IO) { invoiceRepository.getInvoice(invoiceId) }
                if (invoice == null) {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            generating = false,
                            error = "This invoice could not be found."
                        )
                    }
                    return@launch
                }
                val layout = if (layoutArg == "default" || layoutArg.isBlank()) {
                    preferencesRepository.defaultLayout.first()
                } else {
                    InvoiceLayout.fromKey(layoutArg)
                }
                _uiState.update {
                    it.copy(
                        loading = false,
                        invoice = invoice,
                        layout = layout
                    )
                }
                generate(invoice, layout)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        generating = false,
                        error = e.message ?: "Could not prepare the preview"
                    )
                }
            }
        }
    }

    fun selectLayout(layout: InvoiceLayout) {
        val invoice = _uiState.value.invoice ?: return
        if (_uiState.value.layout == layout && _uiState.value.pdfFile != null) return
        _uiState.update {
            it.copy(
                layout = layout,
                message = null,
                tooLargeMessage = null
            )
        }
        generate(invoice, layout)
    }

    fun retry() {
        val state = _uiState.value
        val invoice = state.invoice
        if (invoice == null) {
            load()
        } else {
            generate(invoice, state.layout)
        }
    }

    private fun generate(invoice: Invoice, layout: InvoiceLayout) {
        generationJob?.cancel()
        _uiState.update {
            it.copy(
                generating = true,
                error = null,
                tooLargeMessage = null,
                message = null
            )
        }
        generationJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { pdfGenerator.generate(invoice, layout) }
                when (result) {
                    is PdfGenerationResult.Success -> {
                        val rendered = withContext(Dispatchers.IO) { renderPages(result.file) }
                        _uiState.update {
                            it.copy(
                                generating = false,
                                pages = rendered.first,
                                previewLimited = rendered.second,
                                totalPageCount = result.pageCount,
                                pdfFile = result.file,
                                pageWidthPt = result.pageWidthPt,
                                pageHeightPt = result.pageHeightPt
                            )
                        }
                    }
                    is PdfGenerationResult.TooLarge -> {
                        _uiState.update {
                            it.copy(
                                generating = false,
                                pages = emptyList(),
                                pdfFile = null,
                                totalPageCount = 0,
                                tooLargeMessage = result.message
                            )
                        }
                    }
                    is PdfGenerationResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                generating = false,
                                pages = emptyList(),
                                pdfFile = null,
                                totalPageCount = 0,
                                error = result.message
                            )
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        generating = false,
                        error = e.message ?: "Could not generate the PDF"
                    )
                }
            }
        }
    }

    /**
     * Returns rendered preview bitmaps plus whether rendering stopped early.
     * The generated PDF itself is always complete; the cap only protects the
     * preview bitmap memory for pathological invoices.
     */
    private fun renderPages(file: File): Pair<List<Bitmap>, Boolean> {
        val pages = mutableListOf<Bitmap>()
        var limited = false
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount
                val limit = minOf(count, MAX_PREVIEW_PAGES)
                limited = count > limit
                for (index in 0 until limit) {
                    renderer.openPage(index).use { page ->
                        val targetWidth = if (page.width >= 500) 980 else 800
                        val scale = targetWidth.toFloat() / page.width.toFloat()
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(targetWidth, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        pages += bitmap
                    }
                }
            }
        }
        return pages to limited
    }

    fun exportPdf(uri: Uri) {
        val file = _uiState.value.pdfFile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(message = "Saving PDF…", messageIsError = false) }
            val result = withContext(Dispatchers.IO) {
                PdfExport.copyTo(file) { contentResolver.openOutputStream(uri, "wt") }
            }
            _uiState.update {
                it.copy(
                    message = if (result.isSuccess) {
                        "PDF saved to the selected location."
                    } else {
                        result.exceptionOrNull()?.message ?: "Could not save the PDF"
                    },
                    messageIsError = result.isFailure
                )
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun suggestedExportName(): String {
        val invoice = _uiState.value.invoice ?: return "invoice.pdf"
        return pdfGenerator.suggestedExportName(invoice)
    }

    override fun onCleared() {
        generationJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val MAX_PREVIEW_PAGES = 20

        fun factory(
            app: InvoiceApplication,
            invoiceId: Long,
            layout: String,
            justSaved: Boolean
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                InvoicePreviewViewModel(
                    invoiceId = invoiceId,
                    layoutArg = layout,
                    justSaved = justSaved,
                    invoiceRepository = app.container.invoiceRepository,
                    preferencesRepository = app.container.preferencesRepository,
                    pdfGenerator = InvoicePdfGenerator(app),
                    contentResolver = app.contentResolver
                )
            }
        }
    }
}
