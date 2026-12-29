package com.mobileshop.invoice.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mobileshop.invoice.models.Money
import com.mobileshop.invoice.ui.components.DateGroupHeader
import com.mobileshop.invoice.ui.components.EmptyState
import com.mobileshop.invoice.ui.components.HeaderIconButton
import com.mobileshop.invoice.ui.components.InfoBanner
import com.mobileshop.invoice.ui.components.InvoiceRowCard
import com.mobileshop.invoice.ui.components.QuickPill
import com.mobileshop.invoice.ui.components.ScreenLoading
import com.mobileshop.invoice.ui.components.ScreenTopBar
import com.mobileshop.invoice.ui.components.SearchInput
import com.mobileshop.invoice.ui.components.SectionEyebrow
import com.mobileshop.invoice.ui.components.ShopCard
import com.mobileshop.invoice.ui.rememberInvoiceApplication
import com.mobileshop.invoice.ui.theme.Brand700
import com.mobileshop.invoice.ui.theme.InkMuted
import com.mobileshop.invoice.ui.theme.Paper
import com.mobileshop.invoice.ui.theme.StatusPartial
import com.mobileshop.invoice.ui.theme.StatusUnpaid
import com.mobileshop.invoice.ui.theme.StatusUnpaidBg
import com.mobileshop.invoice.utils.DateUtils
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: (() -> Unit)?,
    onNewInvoice: () -> Unit,
    onOpenInvoice: (Long) -> Unit
) {
    val app = rememberInvoiceApplication()
    val viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.factory(app))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showRangeDialog by rememberSaveable { mutableStateOf(false) }
    var rangeStart by rememberSaveable { mutableStateOf(DateUtils.todayMillis()) }
    var rangeEnd by rememberSaveable { mutableStateOf(DateUtils.todayMillis()) }
    var pickerTarget by rememberSaveable { mutableStateOf(-1) }

    val customFrom = state.customFromMillis
    val customTo = state.customToMillis
    val groups = remember(state.invoices) {
        state.invoices
            .groupBy { DateUtils.toLocalDate(it.invoiceDateMillis) }
            .toSortedMap(compareByDescending<LocalDate> { it })
    }

    Scaffold(
        containerColor = Paper,
        topBar = {
            ScreenTopBar(
                title = "Invoice history",
                onBack = onBack,
                subtitle = if (state.loading) null else "${state.invoices.size} shown"
            ) {
                HeaderIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Create invoice",
                    onClick = onNewInvoice
                )
            }
        }
    ) { padding ->
        if (state.loading) {
            ScreenLoading("Loading your invoices…", modifier = Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "search") {
                    SearchInput(
                        value = state.query,
                        onValueChange = viewModel::setQuery
                    )
                }

                item(key = "filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(HistoryDateFilter.entries) { filter ->
                                QuickPill(
                                    text = when {
                                        filter != HistoryDateFilter.CUSTOM -> filter.label
                                        state.dateFilter == HistoryDateFilter.CUSTOM &&
                                            customFrom != null && customTo != null ->
                                            "${DateUtils.formatShortDate(customFrom)} – ${DateUtils.formatShortDate(customTo)}"
                                        else -> "Custom dates"
                                    },
                                    icon = if (filter == HistoryDateFilter.CUSTOM) Icons.Rounded.DateRange else null,
                                    selected = state.dateFilter == filter,
                                    onClick = {
                                        if (filter == HistoryDateFilter.CUSTOM) {
                                            rangeStart = state.customFromMillis ?: DateUtils.todayMillis()
                                            rangeEnd = state.customToMillis ?: DateUtils.todayMillis()
                                            showRangeDialog = true
                                        } else {
                                            viewModel.setDateFilter(filter)
                                        }
                                    }
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(STATUS_FILTERS) { option ->
                                QuickPill(
                                    text = option.second,
                                    selected = state.status == option.first,
                                    onClick = { viewModel.setStatus(option.first) }
                                )
                            }
                        }
                    }
                }

                if (state.pending) {
                    item(key = "pending") {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = Brand700,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }

                if (state.error != null) {
                    item(key = "error") {
                        InfoBanner(
                            title = "Could not load history",
                            message = state.error.orEmpty(),
                            icon = Icons.Rounded.WarningAmber,
                            tint = StatusUnpaid,
                            background = StatusUnpaidBg
                        )
                    }
                }

                if (state.invoices.isNotEmpty()) {
                    item(key = "summary") {
                        HistorySummaryCard(state)
                    }
                }

                groups.forEach { (date, invoices) ->
                    item(key = "group-$date") {
                        DateGroupHeader(
                            dateMillis = DateUtils.startOfDay(date),
                            count = invoices.size
                        )
                    }
                    items(invoices, key = { it.id }) { invoice ->
                        InvoiceRowCard(
                            invoice = invoice,
                            onClick = { onOpenInvoice(invoice.id) }
                        )
                    }
                }

                if (state.invoices.isEmpty()) {
                    item(key = "empty") {
                        if (state.hasActiveFilters) {
                            EmptyState(
                                icon = Icons.Rounded.Search,
                                title = "No matching invoices",
                                message = "Try a different number, customer, mobile or IMEI, or clear the filters.",
                                actionLabel = "Clear filters",
                                onAction = { viewModel.clearFilters() }
                            )
                        } else {
                            EmptyState(
                                icon = Icons.Rounded.ReceiptLong,
                                title = "No invoices yet",
                                message = "Create your first invoice and it will appear here, ready to reprint or export.",
                                actionLabel = "Create invoice",
                                onAction = onNewInvoice
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRangeDialog) {
        CustomRangeDialog(
            startMillis = rangeStart,
            endMillis = rangeEnd,
            onPickStart = { pickerTarget = 0 },
            onPickEnd = { pickerTarget = 1 },
            onDismiss = { showRangeDialog = false },
            onApply = {
                viewModel.applyCustomRange(rangeStart, rangeEnd)
                showRangeDialog = false
            }
        )
    }

    if (pickerTarget >= 0) {
        key(pickerTarget) {
            val initial = if (pickerTarget == 0) rangeStart else rangeEnd
            val pickerState = rememberDatePickerState(
                initialSelectedDateMillis = DateUtils.toPickerMillis(initial)
            )
            DatePickerDialog(
                onDismissRequest = { pickerTarget = -1 },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pickerState.selectedDateMillis?.let { selected ->
                                val local = DateUtils.fromPickerMillis(selected)
                                if (pickerTarget == 0) rangeStart = local else rangeEnd = local
                            }
                            pickerTarget = -1
                        }
                    ) { Text("Set date") }
                },
                dismissButton = {
                    TextButton(onClick = { pickerTarget = -1 }) { Text("Cancel") }
                }
            ) {
                DatePicker(state = pickerState)
            }
        }
    }
}

@Composable
private fun HistorySummaryCard(state: HistoryUiState) {
    ShopCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SectionEyebrow("Filtered total")
                Spacer(Modifier.height(3.dp))
                Text(
                    "${state.invoices.size} invoice${if (state.invoices.size == 1) "" else "s"} · " +
                        "${state.totalItems} item${if (state.totalItems == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
            }
            Text(
                Money.formatRupees(state.totalSalesPaise),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(13.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(11.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SummaryMetric(
                label = "Received",
                value = Money.formatRupees(state.totalPaidPaise, forceDecimals = false),
                color = Brand700,
                modifier = Modifier.weight(1f)
            )
            SummaryMetric(
                label = "Pending",
                value = Money.formatRupees(state.totalBalancePaise, forceDecimals = false),
                color = if (state.totalBalancePaise > 0) StatusPartial else InkMuted,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CustomRangeDialog(
    startMillis: Long,
    endMillis: Long,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit
) {
    val invalid = startMillis > endMillis
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        title = { Text("Custom date range") },
        text = {
            Column {
                Text(
                    "Show invoices dated between these days, inclusive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onPickStart,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text("From", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            Text(
                                DateUtils.formatShortDate(startMillis),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onPickEnd,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text("To", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            Text(
                                DateUtils.formatShortDate(endMillis),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                if (invalid) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The start date must be on or before the end date.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusUnpaid
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onApply, enabled = !invalid) {
                Text("Apply", color = Brand700)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkMuted) }
        }
    )
}

private val STATUS_FILTERS = listOf(
    "ALL" to "All payments",
    "PAID" to "Paid",
    "PARTIAL" to "Partial",
    "UNPAID" to "Unpaid"
)
