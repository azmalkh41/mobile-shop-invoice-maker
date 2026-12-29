package com.mobileshop.invoice.ui.screens.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mobileshop.invoice.models.InvoiceItem
import com.mobileshop.invoice.models.Money
import com.mobileshop.invoice.models.Validators
import com.mobileshop.invoice.ui.components.AppTextField
import com.mobileshop.invoice.ui.components.BottomActionBar
import com.mobileshop.invoice.ui.components.ConfirmDialog
import com.mobileshop.invoice.ui.components.EmptyState
import com.mobileshop.invoice.ui.components.ErrorText
import com.mobileshop.invoice.ui.components.FieldLabel
import com.mobileshop.invoice.ui.components.ImeiConflictDialog
import com.mobileshop.invoice.ui.components.InfoBanner
import com.mobileshop.invoice.ui.components.LabeledTextField
import com.mobileshop.invoice.ui.components.MoneyTextField
import com.mobileshop.invoice.ui.components.PrimaryButton
import com.mobileshop.invoice.ui.components.QuickPill
import com.mobileshop.invoice.ui.components.QuantityStepper
import com.mobileshop.invoice.ui.components.ScreenLoading
import com.mobileshop.invoice.ui.components.ScreenTopBar
import com.mobileshop.invoice.ui.components.SecondaryButton
import com.mobileshop.invoice.ui.components.SectionEyebrow
import com.mobileshop.invoice.ui.components.ShopCard
import com.mobileshop.invoice.ui.components.SuggestField
import com.mobileshop.invoice.ui.rememberInvoiceApplication
import com.mobileshop.invoice.ui.theme.Gold050
import com.mobileshop.invoice.ui.theme.Gold100
import com.mobileshop.invoice.ui.theme.Brand700
import com.mobileshop.invoice.ui.theme.InkMuted
import com.mobileshop.invoice.ui.theme.Paper
import com.mobileshop.invoice.ui.theme.StatusUnpaid
import com.mobileshop.invoice.utils.DateUtils
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoiceEditorScreen(
    invoiceId: Long,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val app = rememberInvoiceApplication()
    val viewModel: InvoiceEditorViewModel = viewModel(
        factory = InvoiceEditorViewModel.factory(app, invoiceId)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showDatePicker by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var deleteIndex by remember { mutableStateOf<Int?>(null) }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshShopIfNeeded()
        onPauseOrDispose { }
    }

    LaunchedEffect(state.savedInvoiceId) {
        state.savedInvoiceId?.let(onSaved)
    }

    if (state.loading) {
        Box(modifier = Modifier.fillMaxSize().background(Paper)) {
            ScreenLoading("Preparing invoice…")
        }
        return
    }

    if (state.notFound) {
        Column(modifier = Modifier.fillMaxSize().background(Paper)) {
            ScreenTopBar(title = "Invoice", onBack = onBack)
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

    val requestBack = {
        when {
            state.itemForm != null -> viewModel.dismissItemForm()
            state.dirty -> showDiscardDialog = true
            else -> onBack()
        }
    }

    BackHandler(enabled = state.itemForm == null && state.dirty) {
        showDiscardDialog = true
    }

    Scaffold(
        containerColor = Paper,
        topBar = {
            ScreenTopBar(
                title = if (state.isEdit) "Edit invoice" else "New invoice",
                onBack = requestBack,
                subtitle = state.invoiceNumber ?: "Fill in the details below"
            )
        },
        bottomBar = {
            BottomActionBar {
                Column(modifier = Modifier.weight(0.9f)) {
                    Text(
                        "Grand total",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                    Text(
                        Money.formatRupees(state.totals.grandTotalPaise),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PrimaryButton(
                    text = if (state.isEdit) "Save changes" else "Save & preview",
                    onClick = { viewModel.save() },
                    modifier = Modifier.weight(1.5f),
                    loading = state.saving,
                    enabled = state.canSave
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            state.message?.let { message ->
                item(key = "message") {
                    InfoBanner(
                        title = if (state.messageIsError) "Could not save yet" else "Saved",
                        message = message,
                        icon = if (state.messageIsError) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                        tint = if (state.messageIsError) StatusUnpaid else Brand700,
                        background = if (state.messageIsError) com.mobileshop.invoice.ui.theme.StatusUnpaidBg else Gold050,
                        onDismiss = viewModel::clearMessage
                    )
                }
            }

            if (!state.isEdit && !state.shopConfigured) {
                item(key = "setup") {
                    InfoBanner(
                        title = "Set up your shop first",
                        message = "Add your shop name and invoice prefix so this bill can be issued.",
                        icon = Icons.Rounded.WarningAmber,
                        tint = StatusUnpaid,
                        background = com.mobileshop.invoice.ui.theme.StatusUnpaidBg,
                        actionLabel = "Open settings",
                        onAction = onOpenSettings
                    )
                }
            }

            item(key = "invoice_meta") {
                ShopCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionEyebrow("Invoice number")
                            Spacer(Modifier.height(3.dp))
                            Text(
                                state.invoiceNumber
                                    ?: state.nextInvoiceNumber
                                    ?: "Assigned on save",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            SectionEyebrow("Date")
                            Spacer(Modifier.height(3.dp))
                            Text(
                                DateUtils.formatShortDate(state.invoiceDateMillis),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (state.dateLocked) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = InkMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Invoice number and date are locked so existing records stay intact.",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showDatePicker = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.DateRange,
                                contentDescription = null,
                                tint = Brand700,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Change invoice date",
                                style = MaterialTheme.typography.labelMedium,
                                color = Brand700
                            )
                        }
                    }
                }
            }

            item(key = "customer") {
                ShopCard {
                    SectionEyebrow("Customer")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "The name and mobile number printed on the bill.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(15.dp))
                    LabeledTextField(
                        label = "Customer name",
                        value = state.customerName,
                        onValueChange = viewModel::onCustomerNameChange,
                        placeholder = "e.g. Rahul Sharma",
                        error = state.errors[InvoiceEditorViewModel.FIELD_CUSTOMER_NAME],
                        required = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                    )
                    Spacer(Modifier.height(13.dp))
                    LabeledTextField(
                        label = "Mobile number",
                        value = state.customerMobile,
                        onValueChange = viewModel::onCustomerMobileChange,
                        placeholder = "10-digit mobile number",
                        error = state.errors[InvoiceEditorViewModel.FIELD_CUSTOMER_MOBILE],
                        required = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Next
                        )
                    )
                    Spacer(Modifier.height(13.dp))
                    LabeledTextField(
                        label = "Address",
                        value = state.customerAddress,
                        onValueChange = viewModel::onCustomerAddressChange,
                        placeholder = "Optional address for the bill",
                        error = state.errors[InvoiceEditorViewModel.FIELD_CUSTOMER_ADDRESS],
                        optional = true,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4
                    )
                }
            }

            item(key = "products_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionEyebrow("Products · ${state.items.size}")
                    androidx.compose.material3.TextButton(
                        onClick = viewModel::openAddItem,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add item")
                    }
                }
            }

            state.errors[InvoiceEditorViewModel.FIELD_ITEMS]?.let { error ->
                item(key = "items_error") {
                    ErrorText(error)
                }
            }

            item(key = "products") {
                if (state.items.isEmpty()) {
                    ShopCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Gold050),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.ReceiptLong,
                                    contentDescription = null,
                                    tint = Brand700,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            Spacer(Modifier.height(11.dp))
                            Text("No products added", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Add the phone, its IMEI and price to build the invoice.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            SecondaryButton(
                                text = "Add product",
                                onClick = viewModel::openAddItem,
                                modifier = Modifier.fillMaxWidth(),
                                icon = Icons.Rounded.Add
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.items.forEachIndexed { index, item ->
                            EditorItemCard(
                                index = index,
                                item = item,
                                onEdit = { viewModel.openEditItem(index) },
                                onDelete = { deleteIndex = index }
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        SecondaryButton(
                            text = "Add another product",
                            onClick = viewModel::openAddItem,
                            modifier = Modifier.fillMaxWidth(),
                            icon = Icons.Rounded.Add
                        )
                    }
                }
            }

            item(key = "payment") {
                ShopCard {
                    SectionEyebrow("Payment")
                    Spacer(Modifier.height(12.dp))
                    com.mobileshop.invoice.ui.components.SummaryLine(
                        label = "Subtotal",
                        value = Money.formatRupees(state.totals.subtotalPaise)
                    )
                    com.mobileshop.invoice.ui.components.SummaryLine(
                        label = "Total discount",
                        value = if (state.totals.discountPaise > 0) {
                            "− ${Money.formatRupees(state.totals.discountPaise)}"
                        } else {
                            Money.formatRupees(0)
                        }
                    )
                    Spacer(Modifier.height(5.dp))
                    androidx.compose.material3.HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Spacer(Modifier.height(5.dp))
                    com.mobileshop.invoice.ui.components.SummaryLine(
                        label = "Grand total",
                        value = Money.formatRupees(state.totals.grandTotalPaise),
                        emphasized = true
                    )
                    Spacer(Modifier.height(13.dp))

                    if (state.totals.grandTotalPaise > 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickPill(
                                text = "Full amount",
                                selected = state.paidPaise == state.totals.grandTotalPaise,
                                onClick = viewModel::markFullyPaid
                            )
                            QuickPill(
                                text = "No payment",
                                selected = state.paidPaise == 0L,
                                onClick = viewModel::markUnpaid
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    MoneyTextField(
                        label = "Amount paid",
                        value = state.paidInput,
                        onValueChange = viewModel::onPaidChange,
                        error = state.errors[InvoiceEditorViewModel.FIELD_PAID],
                        required = true,
                        imeAction = ImeAction.Done
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(Gold050)
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Balance due",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            if (state.balancePaise < 0) "—" else Money.formatRupees(state.balancePaise),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (state.balancePaise > 0) StatusUnpaid else Brand700
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "Partial payments are allowed. The balance can be collected later.",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
            }

            item(key = "note") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = InkMuted,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "Saved only on this phone · no internet needed",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
            }
        }
    }

    val form = state.itemForm
    if (form != null) {
        ItemEditorSheet(
            form = form,
            viewModel = viewModel
        )
    }

    if (showDatePicker) {
        val todayPicker = DateUtils.toPickerMillis(DateUtils.todayMillis())
        val selectable = remember(todayPicker) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= todayPicker
            }
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateUtils.toPickerMillis(state.invoiceDateMillis),
            selectableDates = selectable
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            viewModel.onDateChange(DateUtils.fromPickerMillis(it))
                        }
                        showDatePicker = false
                    }
                ) { Text("Set date") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDiscardDialog) {
        ConfirmDialog(
            title = if (state.isEdit) "Discard changes?" else "Discard this invoice?",
            message = "Anything you have entered but not saved will be lost.",
            confirmLabel = "Discard",
            onConfirm = {
                showDiscardDialog = false
                onBack()
            },
            onDismiss = { showDiscardDialog = false },
            destructive = true
        )
    }

    deleteIndex?.let { index ->
        val item = state.items.getOrNull(index)
        if (item != null) {
            ConfirmDialog(
                title = "Remove product?",
                message = "${item.productLabel} will be removed from this invoice.",
                confirmLabel = "Remove",
                onConfirm = {
                    viewModel.removeItem(index)
                    deleteIndex = null
                },
                onDismiss = { deleteIndex = null },
                destructive = true
            )
        } else {
            deleteIndex = null
        }
    }

    if (state.showImeiDialog) {
        ImeiConflictDialog(
            conflicts = state.imeiConflicts,
            onReview = viewModel::dismissImeiDialog,
            onSaveAnyway = { viewModel.save(confirmDuplicateImeis = true) }
        )
    }
}

@Composable
private fun EditorItemCard(
    index: Int,
    item: InvoiceItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    ShopCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Gold050),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    (index + 1).toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Brand700
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.productLabel.ifBlank { "Product" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOf(item.ramStorageLabel, item.color)
                    .filter { it.isNotBlank() }
                    .joinToString("  ·  ")
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    "IMEI 1  ${item.imei1}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.imei2.isNotBlank()) {
                    Text(
                        "IMEI 2  ${item.imei2}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    Money.formatRupees(item.amountPaise, forceDecimals = false),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Edit product",
                            tint = InkMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Remove product",
                            tint = StatusUnpaid,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${item.quantity} × ${Money.formatRupees(item.unitPricePaise, forceDecimals = false)}",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted
            )
            if (item.discountPaise > 0) {
                Text(
                    "Discount − ${Money.formatRupees(item.discountPaise, forceDecimals = false)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Brand700
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemEditorSheet(
    form: ItemFormState,
    viewModel: InvoiceEditorViewModel
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = viewModel::dismissItemForm,
        sheetState = sheetState,
        containerColor = Paper,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        if (form.isEditing) "Edit product" else "Add product",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        "IMEI is required for every phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                }
                IconButton(onClick = viewModel::dismissItemForm) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = InkMuted)
                }
            }
            Spacer(Modifier.height(18.dp))

            SuggestField(
                label = "Brand",
                value = form.brand,
                onValueChange = viewModel::onItemBrandChange,
                options = BRANDS,
                placeholder = "e.g. Samsung",
                error = form.errors[InvoiceEditorViewModel.FIELD_BRAND],
                required = true
            )
            Spacer(Modifier.height(13.dp))

            LabeledTextField(
                label = "Model",
                value = form.model,
                onValueChange = viewModel::onItemModelChange,
                placeholder = "e.g. Galaxy S24 Ultra",
                error = form.errors[InvoiceEditorViewModel.FIELD_MODEL],
                required = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
            )
            Spacer(Modifier.height(13.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SuggestField(
                    label = "RAM",
                    value = form.ram,
                    onValueChange = viewModel::onItemRamChange,
                    options = RAM_OPTIONS,
                    placeholder = "8 GB",
                    modifier = Modifier.weight(1f)
                )
                SuggestField(
                    label = "Storage",
                    value = form.storage,
                    onValueChange = viewModel::onItemStorageChange,
                    options = STORAGE_OPTIONS,
                    placeholder = "256 GB",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(13.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    FieldLabel("Colour", optional = true)
                    Spacer(Modifier.height(7.dp))
                    AppTextField(
                        value = form.color,
                        onValueChange = viewModel::onItemColorChange,
                        placeholder = "e.g. Titanium Black",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                    )
                }
                Column {
                    FieldLabel("Quantity")
                    Spacer(Modifier.height(7.dp))
                    QuantityStepper(
                        quantity = form.quantity,
                        onQuantityChange = viewModel::onItemQuantityChange
                    )
                }
            }
            Spacer(Modifier.height(13.dp))

            LabeledTextField(
                label = "IMEI 1 · 15 digits",
                value = form.imei1,
                onValueChange = viewModel::onItemImei1Change,
                placeholder = "Enter the first IMEI",
                error = form.errors[InvoiceEditorViewModel.FIELD_IMEI1],
                required = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                )
            )
            Spacer(Modifier.height(13.dp))

            LabeledTextField(
                label = "IMEI 2 · optional",
                value = form.imei2,
                onValueChange = viewModel::onItemImei2Change,
                placeholder = "Last 5+ digits are enough",
                error = form.errors[InvoiceEditorViewModel.FIELD_IMEI2],
                optional = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                )
            )
            if (form.imei2.isNotBlank() && Validators.normalizeImei(form.imei2).length < 15) {
                Spacer(Modifier.height(6.dp))
                val expanded = Validators.expandImei2(form.imei1, form.imei2)
                Text(
                    if (expanded.length == 15) {
                        "Will be saved as $expanded"
                    } else {
                        "Type the last 5 or more digits: the rest is copied from IMEI 1."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
            }
            Spacer(Modifier.height(13.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MoneyTextField(
                    label = "Unit price",
                    value = form.unitPrice,
                    onValueChange = viewModel::onItemUnitPriceChange,
                    placeholder = "0",
                    error = form.errors[InvoiceEditorViewModel.FIELD_UNIT_PRICE],
                    required = true,
                    modifier = Modifier.weight(1f)
                )
                MoneyTextField(
                    label = "Discount",
                    value = form.discount,
                    onValueChange = viewModel::onItemDiscountChange,
                    placeholder = "0",
                    error = form.errors[InvoiceEditorViewModel.FIELD_DISCOUNT],
                    optional = true,
                    modifier = Modifier.weight(1f)
                )
            }

            val lineTotal = form.lineTotalPaise
            if (lineTotal != null && lineTotal >= 0) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(Gold050)
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Item amount", style = MaterialTheme.typography.titleSmall)
                    Text(
                        Money.formatRupees(lineTotal),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Brand700
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton(
                    text = "Cancel",
                    onClick = viewModel::dismissItemForm,
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton(
                    text = if (form.isEditing) "Save changes" else "Add to invoice",
                    onClick = viewModel::saveItemForm,
                    modifier = Modifier.weight(1.35f)
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

private val BRANDS = listOf(
    "Apple", "Samsung", "Vivo", "Oppo", "Realme", "Redmi", "Xiaomi",
    "OnePlus", "Motorola", "Nothing", "Google", "Nokia", "Infinix",
    "Tecno", "iQOO", "Honor", "Poco"
)

private val RAM_OPTIONS = listOf("2 GB", "3 GB", "4 GB", "6 GB", "8 GB", "12 GB", "16 GB")
private val STORAGE_OPTIONS = listOf("32 GB", "64 GB", "128 GB", "256 GB", "512 GB", "1 TB")
