package com.mobileshop.invoice.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mobileshop.invoice.InvoiceApplication
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.repository.InvoiceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InvoiceDetailUiState(
    val loading: Boolean = true,
    val invoice: Invoice? = null,
    val notFound: Boolean = false,
    val deleting: Boolean = false,
    val deleted: Boolean = false,
    val error: String? = null
)

class InvoiceDetailViewModel(
    private val invoiceId: Long,
    private val invoiceRepository: InvoiceRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(InvoiceDetailUiState())
    val uiState: StateFlow<InvoiceDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            invoiceRepository.observeInvoice(invoiceId)
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            error = error.message ?: "Could not load this invoice"
                        )
                    }
                }
                .collect { invoice ->
                    _uiState.update { current ->
                        current.copy(
                            loading = false,
                            invoice = invoice,
                            notFound = invoice == null && !current.deleting && !current.deleted
                        )
                    }
                }
        }
    }

    fun deleteInvoice() {
        val state = _uiState.value
        if (state.deleting || state.invoice == null) return
        _uiState.update { it.copy(deleting = true, error = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { invoiceRepository.deleteInvoice(invoiceId) }
                _uiState.update { it.copy(deleting = false, deleted = true) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        deleting = false,
                        error = e.message ?: "Could not delete this invoice"
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        fun factory(app: InvoiceApplication, invoiceId: Long): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    InvoiceDetailViewModel(
                        invoiceId = invoiceId,
                        invoiceRepository = app.container.invoiceRepository
                    )
                }
            }
    }
}
