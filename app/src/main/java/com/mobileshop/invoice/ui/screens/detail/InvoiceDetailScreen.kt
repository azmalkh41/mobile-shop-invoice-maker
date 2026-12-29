package com.mobileshop.invoice.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.Money
import com.mobileshop.invoice.ui.components.BottomActionBar
import com.mobileshop.invoice.ui.components.ConfirmDialog
import com.mobileshop.invoice.ui.components.EditedTag
import com.mobileshop.invoice.ui.components.EmptyState
import com.mobileshop.invoice.ui.components.HeaderIconButton
import com.mobileshop.invoice.ui.components.InfoBanner
import com.mobileshop.invoice.ui.components.PaymentStatusChip
import com.mobileshop.invoice.ui.components.PrimaryButton
import com.mobileshop.invoice.ui.components.ScreenLoading
import com.mobileshop.invoice.ui.components.ScreenTopBar
import com.mobileshop.invoice.ui.components.SecondaryButton
import com.mobileshop.invoice.ui.components.SectionEyebrow
import com.mobileshop.invoice.ui.components.ShopCard
import com.mobileshop.invoice.ui.components.SummaryLine
import com.mobileshop.invoice.ui.rememberInvoiceApplication
import com.mobileshop.invoice.ui.theme.Gold050
import com.mobileshop.invoice.ui.theme.Brand700
import com.mobileshop.invoice.ui.theme.InkMuted
import com.mobileshop.invoice.ui.theme.Paper
import com.mobileshop.invoice.ui.theme.StatusUnpaid
import com.mobileshop.invoice.ui.theme.StatusUnpaidBg
import com.mobileshop.invoice.utils.DateUtils

@Composable
fun InvoiceDetailScreen(
    invoiceId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onPreview: (Long) -> Unit,
    onDeleted: () -> Unit
) {
    val app = rememberInvoiceApplication()
    val viewModel: InvoiceDetailViewModel = viewModel(
        factory = InvoiceDetailViewModel.factory(app, invoiceId)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.deleted) {
        if (state.deleted) onDeleted()
    }

    if (state.loading) {
        Box(modifier = Modifier.fillMaxSize().background(Paper)) {
            ScreenLoading("Loading invoice…")
        }
        return
    }

    if (state.notFound) {
        Column(modifier = Modifier.fillMaxSize().background(Paper)) {
            ScreenTopBar(title = "Invoice details", onBack = onBack)
            EmptyState(
                icon = Icons.Rounded.ReceiptLong,
                title = "Invoice not found",
                message = "It may have been deleted from this phone.",
                actionLabel = "Go back",
                onAction = onBack,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    val invoice = state.invoice
    Scaffold(
        containerColor = Paper,
        topBar = {
            ScreenTopBar(
                title = "Invoice details",
                onBack = onBack,
                subtitle = invoice?.invoiceNumber
            ) {
                if (invoice != null) {
                    HeaderIconButton(
                        icon = Icons.Rounded.Delete,
                        contentDescription = "Delete invoice",
                        onClick = { showDeleteDialog = true },
                        tint = StatusUnpaid
                    )
                }
            }
        },
        bottomBar = {
            if (invoice != null) {
                BottomActionBar {
                    SecondaryButton(
                        text = "Edit",
                        onClick = { onEdit(invoice.id) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Edit
                    )
                    PrimaryButton(
                        text = "Print / PDF",
                        onClick = { onPreview(invoice.id) },
                        modifier = Modifier.weight(1.35f),
                        icon = Icons.Rounded.Print
                    )
                }
            }
        }
    ) { padding ->
        if (invoice == null) {
            ScreenLoading("Loading invoice…", modifier = Modifier.padding(padding))
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.error != null) {
                item(key = "error") {
                    InfoBanner(
                        title = "Something went wrong",
                        message = state.error.orEmpty(),
                        icon = Icons.Rounded.WarningAmber,
                        tint = StatusUnpaid,
                        background = StatusUnpaidBg,
                        onDismiss = viewModel::clearError
                    )
                }
            }

            item(key = "hero") {
                ShopCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    invoice.invoiceNumber,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Brand700
                                )
                                if (invoice.isEdited) {
                                    Spacer(Modifier.width(6.dp))
                                    EditedTag()
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                Money.formatRupees(invoice.grandTotalPaise),
                                style = MaterialTheme.typography.headlineLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${DateUtils.formatShortDate(invoice.invoiceDateMillis)} · " +
                                    "${invoice.totalQuantity} item${if (invoice.totalQuantity == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted
                            )
                        }
                        PaymentStatusChip(invoice.paymentStatus)
                    }
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(13.dp))
                    SectionEyebrow("Billed to")
                    Spacer(Modifier.height(4.dp))
                    Text(invoice.customerName, style = MaterialTheme.typography.titleMedium)
                    if (invoice.customerMobile.isNotBlank()) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            invoice.customerMobile,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkMuted
                        )
                    }
                    if (invoice.customerAddress.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            invoice.customerAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                }
            }

            item(key = "items") {
                ShopCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionEyebrow("Products")
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${invoice.items.size} line${if (invoice.items.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    invoice.items.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 11.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        } else {
                            Spacer(Modifier.height(5.dp))
                        }
                        DetailItemRow(index + 1, item.productLabel, item.ramStorageLabel, item.color, item.imei1, item.imei2, item.quantity, item.unitPricePaise, item.amountPaise, item.discountPaise)
                    }
                }
            }

            item(key = "payment") {
                ShopCard {
                    SectionEyebrow("Payment summary")
                    Spacer(Modifier.height(11.dp))
                    SummaryLine("Subtotal", Money.formatRupees(invoice.subtotalPaise))
                    SummaryLine(
                        "Discount",
                        if (invoice.discountPaise > 0) "− ${Money.formatRupees(invoice.discountPaise)}" else Money.formatRupees(0)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 7.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    SummaryLine("Grand total", Money.formatRupees(invoice.grandTotalPaise), emphasized = true)
                    Spacer(Modifier.height(4.dp))
                    SummaryLine("Amount paid", Money.formatRupees(invoice.paidPaise))
                    SummaryLine(
                        "Balance due",
                        Money.formatRupees(invoice.balancePaise),
                        valueColor = if (invoice.balancePaise > 0) StatusUnpaid else Brand700
                    )
                }
            }

            item(key = "snapshot") {
                ShopCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionEyebrow("Issued by")
                        Spacer(Modifier.weight(1f))
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = InkMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Saved copy",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(invoice.shop.name, style = MaterialTheme.typography.titleSmall)
                    if (invoice.shop.address.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            invoice.shop.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                    if (invoice.shop.contactLine.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            invoice.shop.contactLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "This is the shop details snapshot used when the invoice was issued. Changing shop settings later does not alter this bill.",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
            }

            item(key = "timeline") {
                ShopCard(padding = 15.dp) {
                    TimelineLine("Created", DateUtils.formatDateTime(invoice.createdAtMillis))
                    Spacer(Modifier.height(7.dp))
                    TimelineLine(
                        if (invoice.editCount > 0) "Last edited" else "Last updated",
                        DateUtils.formatDateTime(invoice.updatedAtMillis)
                    )
                    Spacer(Modifier.height(7.dp))
                    TimelineLine("Invoice sequence", "Number ${invoice.sequenceNumber} · prefix ${invoice.invoicePrefix}")
                }
            }
        }
    }

    if (showDeleteDialog && invoice != null) {
        ConfirmDialog(
            title = "Delete ${invoice.invoiceNumber}?",
            message = "This invoice and its products will be permanently removed from this phone. This cannot be undone.",
            confirmLabel = "Delete invoice",
            onConfirm = {
                showDeleteDialog = false
                viewModel.deleteInvoice()
            },
            onDismiss = { showDeleteDialog = false },
            destructive = true
        )
    }
}

@Composable
private fun DetailItemRow(
    number: Int,
    productLabel: String,
    ramStorage: String,
    color: String,
    imei1: String,
    imei2: String,
    quantity: Int,
    unitPricePaise: Long,
    amountPaise: Long,
    discountPaise: Long
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(Gold050),
            contentAlignment = Alignment.Center
        ) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Brand700
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                productLabel.ifBlank { "Product" },
                style = MaterialTheme.typography.titleSmall
            )
            val meta = listOf(ramStorage, color).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(meta, style = MaterialTheme.typography.labelSmall, color = InkMuted)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "IMEI 1  $imei1",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (imei2.isNotBlank()) {
                Text(
                    "IMEI 2  $imei2",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "$quantity × ${Money.formatRupees(unitPricePaise, forceDecimals = false)}" +
                    if (discountPaise > 0) "  ·  discount ${Money.formatRupees(discountPaise, forceDecimals = false)}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            Money.formatRupees(amountPaise, forceDecimals = false),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}

@Composable
private fun TimelineLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
