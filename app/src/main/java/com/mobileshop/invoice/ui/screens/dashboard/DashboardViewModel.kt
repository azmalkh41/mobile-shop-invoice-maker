package com.mobileshop.invoice.ui.screens.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mobileshop.invoice.InvoiceApplication
import com.mobileshop.invoice.models.InvoiceSummary
import com.mobileshop.invoice.models.ShopProfile
import com.mobileshop.invoice.repository.InvoiceRepository
import com.mobileshop.invoice.repository.ShopRepository
import com.mobileshop.invoice.utils.DateUtils
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val loading: Boolean = true,
    val shop: ShopProfile? = null,
    val totalInvoices: Int = 0,
    val todayInvoices: Int = 0,
    val totalSalesPaise: Long = 0,
    val pendingPaise: Long = 0,
    val pendingInvoices: Int = 0,
    val recent: List<InvoiceSummary> = emptyList(),
    val error: String? = null
)

class DashboardViewModel(
    shopRepository: ShopRepository,
    invoiceRepository: InvoiceRepository
) : ViewModel() {

    val uiState = combine(
        shopRepository.observeProfile(),
        invoiceRepository.observeSummaries()
    ) { shop, invoices ->
        val todayStart = DateUtils.todayMillis()
        val todayEnd = DateUtils.endOfDay(DateUtils.toLocalDate(todayStart))
        DashboardUiState(
            loading = false,
            shop = shop,
            totalInvoices = invoices.size,
            todayInvoices = invoices.count { it.invoiceDateMillis in todayStart..todayEnd },
            totalSalesPaise = invoices.sumOf { it.grandTotalPaise },
            pendingPaise = invoices.sumOf { it.balancePaise },
            pendingInvoices = invoices.count { it.balancePaise > 0 },
            recent = invoices.take(4)
        )
    }.catch { error ->
        emit(
            DashboardUiState(
                loading = false,
                error = error.message ?: "Could not load dashboard"
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState()
    )

    companion object {
        fun factory(app: InvoiceApplication): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                DashboardViewModel(
                    shopRepository = app.container.shopRepository,
                    invoiceRepository = app.container.invoiceRepository
                )
            }
        }
    }
}
