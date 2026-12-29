package com.mobileshop.invoice.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mobileshop.invoice.InvoiceApplication
import com.mobileshop.invoice.models.InvoiceSummary
import com.mobileshop.invoice.repository.InvoiceRepository
import com.mobileshop.invoice.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

enum class HistoryDateFilter(val label: String) {
    ALL("All time"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7 days"),
    THIS_MONTH("This month"),
    CUSTOM("Custom")
}

data class HistoryUiState(
    val loading: Boolean = true,
    val pending: Boolean = false,
    val query: String = "",
    val dateFilter: HistoryDateFilter = HistoryDateFilter.ALL,
    val status: String = "ALL",
    val customFromMillis: Long? = null,
    val customToMillis: Long? = null,
    val invoices: List<InvoiceSummary> = emptyList(),
    val error: String? = null
) {
    val totalSalesPaise: Long get() = invoices.sumOf { it.grandTotalPaise }
    val totalPaidPaise: Long get() = invoices.sumOf { it.paidPaise }
    val totalBalancePaise: Long get() = invoices.sumOf { it.balancePaise }
    val totalItems: Int get() = invoices.sumOf { it.totalQuantity }

    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || dateFilter != HistoryDateFilter.ALL || status != "ALL"
}

private data class HistoryFilter(
    val query: String = "",
    val dateFilter: HistoryDateFilter = HistoryDateFilter.ALL,
    val status: String = "ALL",
    val fromMillis: Long = 0L,
    val toMillis: Long = Long.MAX_VALUE,
    val customFromMillis: Long? = null,
    val customToMillis: Long? = null
)

private data class FilteredResult(
    val filter: HistoryFilter,
    val invoices: List<InvoiceSummary>
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val invoiceRepository: InvoiceRepository
) : ViewModel() {

    private val filter = MutableStateFlow(HistoryFilter())

    private val results = filter.flatMapLatest { active ->
        invoiceRepository.observeFiltered(
            query = active.query,
            fromMillis = active.fromMillis,
            toMillis = active.toMillis,
            status = active.status
        ).map { FilteredResult(active, it) }
    }

    val uiState: StateFlow<HistoryUiState> = combine(filter, results) { active, result ->
        HistoryUiState(
            loading = false,
            pending = result.filter != active,
            query = active.query,
            dateFilter = active.dateFilter,
            status = active.status,
            customFromMillis = active.customFromMillis,
            customToMillis = active.customToMillis,
            invoices = result.invoices
        )
    }.catch { error ->
        emit(
            HistoryUiState(
                loading = false,
                error = error.message ?: "Could not load invoice history"
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState()
    )

    fun setQuery(query: String) {
        filter.update { it.copy(query = query.take(80)) }
    }

    fun setDateFilter(dateFilter: HistoryDateFilter) {
        if (dateFilter == HistoryDateFilter.CUSTOM) {
            val todayStart = DateUtils.todayMillis()
            val todayEnd = DateUtils.endOfDay(DateUtils.toLocalDate(todayStart))
            val from = filter.value.customFromMillis ?: todayStart
            val to = filter.value.customToMillis ?: todayEnd
            filter.update {
                it.copy(
                    dateFilter = HistoryDateFilter.CUSTOM,
                    fromMillis = from,
                    toMillis = to,
                    customFromMillis = from,
                    customToMillis = to
                )
            }
            return
        }
        val today = LocalDate.now(DateUtils.zone())
        val todayStart = DateUtils.startOfDay(today)
        val todayEnd = DateUtils.endOfDay(today)
        val (from, to) = when (dateFilter) {
            HistoryDateFilter.ALL -> 0L to Long.MAX_VALUE
            HistoryDateFilter.TODAY -> todayStart to todayEnd
            HistoryDateFilter.LAST_7_DAYS -> DateUtils.startOfDay(today.minusDays(6)) to todayEnd
            HistoryDateFilter.THIS_MONTH -> DateUtils.startOfDay(today.withDayOfMonth(1)) to todayEnd
            HistoryDateFilter.CUSTOM -> todayStart to todayEnd
        }
        filter.update {
            it.copy(
                dateFilter = dateFilter,
                fromMillis = from,
                toMillis = to,
                customFromMillis = if (dateFilter == HistoryDateFilter.ALL) null else it.customFromMillis,
                customToMillis = if (dateFilter == HistoryDateFilter.ALL) null else it.customToMillis
            )
        }
    }

    fun applyCustomRange(fromMillis: Long, toMillis: Long) {
        val fromDate = DateUtils.toLocalDate(fromMillis)
        val toDate = DateUtils.toLocalDate(toMillis)
        val start = DateUtils.startOfDay(if (fromDate <= toDate) fromDate else toDate)
        val end = DateUtils.endOfDay(if (fromDate <= toDate) toDate else fromDate)
        filter.update {
            it.copy(
                dateFilter = HistoryDateFilter.CUSTOM,
                fromMillis = start,
                toMillis = end,
                customFromMillis = start,
                customToMillis = end
            )
        }
    }

    fun setStatus(status: String) {
        if (status !in setOf("ALL", "PAID", "PARTIAL", "UNPAID")) return
        filter.update { it.copy(status = status) }
    }

    fun clearFilters() {
        filter.value = HistoryFilter()
    }

    companion object {
        fun factory(app: InvoiceApplication): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HistoryViewModel(app.container.invoiceRepository)
            }
        }
    }
}
