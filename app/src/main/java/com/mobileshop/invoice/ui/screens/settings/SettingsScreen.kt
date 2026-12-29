package com.mobileshop.invoice.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mobileshop.invoice.BuildConfig
import com.mobileshop.invoice.data.RestoreMode
import com.mobileshop.invoice.models.InvoiceLayout
import com.mobileshop.invoice.models.Money
import com.mobileshop.invoice.models.ShopProfile
import com.mobileshop.invoice.models.UpiPayment
import com.mobileshop.invoice.ui.components.BottomActionBar
import com.mobileshop.invoice.ui.components.InfoBanner
import com.mobileshop.invoice.ui.components.LabeledTextField
import com.mobileshop.invoice.ui.components.PrimaryButton
import com.mobileshop.invoice.ui.components.ScreenLoading
import com.mobileshop.invoice.ui.components.ScreenTopBar
import com.mobileshop.invoice.ui.components.SecondaryButton
import com.mobileshop.invoice.ui.components.SectionEyebrow
import com.mobileshop.invoice.ui.components.SelectableOption
import com.mobileshop.invoice.ui.components.ShopCard
import com.mobileshop.invoice.ui.rememberInvoiceApplication
import com.mobileshop.invoice.ui.theme.Gold050
import com.mobileshop.invoice.ui.theme.Brand700
import com.mobileshop.invoice.ui.theme.InkMuted
import com.mobileshop.invoice.ui.theme.Paper
import com.mobileshop.invoice.ui.theme.StatusUnpaid
import com.mobileshop.invoice.ui.theme.StatusUnpaidBg
import com.mobileshop.invoice.utils.DateUtils
import com.mobileshop.invoice.utils.QrImageDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(onBack: (() -> Unit)? = null) {
    val app = rememberInvoiceApplication()
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(app))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val exportName = remember { viewModel.suggestedBackupName }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.previewRestore(uri)
    }

    // QR scan: the system camera app captures a photo (no camera permission is
    // declared by this app) and ZXing decodes the QR from that image offline.
    var pendingQrPhoto by remember { mutableStateOf<File?>(null) }
    var readingQr by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val takeQrPhoto = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val photo = pendingQrPhoto
        pendingQrPhoto = null
        if (success && photo != null && photo.length() > 0L) {
            readingQr = true
            scope.launch {
                val scanned = withContext(Dispatchers.IO) {
                    val decoded = QrImageDecoder.decodeFile(photo)
                    photo.delete()
                    decoded
                }
                readingQr = false
                if (scanned == null) viewModel.onUpiQrScanFailed()
                else viewModel.onUpiQrScanned(scanned)
            }
        } else {
            photo?.delete()
        }
    }

    val launchQrScan = {
        if (!readingQr) {
            var photo: File? = null
            try {
                photo = QrImageDecoder.createCaptureFile(context)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    photo
                )
                pendingQrPhoto = photo
                takeQrPhoto.launch(uri)
            } catch (_: Exception) {
                photo?.delete()
                pendingQrPhoto = null
                viewModel.onUpiQrScanFailed(
                    "No camera app is available to scan the QR. Enter the UPI ID manually."
                )
            }
        }
    }

    Scaffold(
        containerColor = Paper,
        topBar = { ScreenTopBar(title = "Shop settings", onBack = onBack) },
        bottomBar = {
            if (!state.loading) {
                BottomActionBar {
                    PrimaryButton(
                        text = "Save shop settings",
                        onClick = viewModel::save,
                        modifier = Modifier.weight(1f),
                        loading = state.saving,
                        enabled = !state.backupBusy
                    )
                }
            }
        }
    ) { padding ->
        if (state.loading) {
            ScreenLoading("Loading shop settings…", modifier = Modifier.padding(padding))
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 6.dp, bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            state.message?.let { message ->
                item(key = "message") {
                    InfoBanner(
                        title = if (state.messageIsError) "Could not complete that" else "Saved",
                        message = message,
                        icon = if (state.messageIsError) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                        tint = if (state.messageIsError) StatusUnpaid else Brand700,
                        background = if (state.messageIsError) StatusUnpaidBg else Gold050,
                        onDismiss = viewModel::clearMessage
                    )
                }
            }

            if (!state.isExistingShop) {
                item(key = "welcome") {
                    InfoBanner(
                        title = "Welcome to Shop Invoice",
                        message = "Start with your shop name. These details are printed on your bills and can be changed later.",
                        icon = Icons.Rounded.Lock
                    )
                }
            }

            item(key = "shop") {
                ShopCard {
                    SectionEyebrow("Shop details")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Printed on every new invoice. Existing invoices keep their original copy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(16.dp))

                    LabeledTextField(
                        label = "Shop name",
                        value = state.shopName,
                        onValueChange = viewModel::onShopNameChange,
                        placeholder = "e.g. Sharma Mobile World",
                        error = state.errors[SettingsViewModel.FIELD_SHOP_NAME],
                        required = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next)
                    )
                    Spacer(Modifier.height(13.dp))

                    LabeledTextField(
                        label = "Shop address",
                        value = state.address,
                        onValueChange = viewModel::onAddressChange,
                        placeholder = "Street, area, city, PIN code",
                        error = state.errors[SettingsViewModel.FIELD_ADDRESS],
                        optional = true,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4
                    )
                    Spacer(Modifier.height(13.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LabeledTextField(
                            label = "Mobile",
                            value = state.mobile,
                            onValueChange = viewModel::onMobileChange,
                            placeholder = "98765 43210",
                            error = state.errors[SettingsViewModel.FIELD_MOBILE],
                            optional = true,
                            modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Next
                            )
                        )
                        LabeledTextField(
                            label = "Alternate mobile",
                            value = state.altMobile,
                            onValueChange = viewModel::onAltMobileChange,
                            placeholder = "Optional",
                            error = state.errors[SettingsViewModel.FIELD_ALT_MOBILE],
                            optional = true,
                            modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Next
                            )
                        )
                    }
                    Spacer(Modifier.height(13.dp))

                    LabeledTextField(
                        label = "Invoice prefix",
                        value = state.invoicePrefix,
                        onValueChange = viewModel::onPrefixChange,
                        placeholder = ShopProfile.DEFAULT_PREFIX,
                        error = state.errors[SettingsViewModel.FIELD_PREFIX],
                        required = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next)
                    )
                    Spacer(Modifier.height(7.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.nextInvoiceNumber != null) {
                            Text(
                                "Next invoice number",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                state.nextInvoiceNumber.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = Brand700
                            )
                        } else {
                            Text(
                                "1–10 letters or numbers. Use / - _ if you like.",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                    }
                    Spacer(Modifier.height(13.dp))

                    LabeledTextField(
                        label = "Authorised signature name",
                        value = state.signatureName,
                        onValueChange = viewModel::onSignatureNameChange,
                        placeholder = "Name printed above the signature line",
                        optional = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next)
                    )
                    Spacer(Modifier.height(13.dp))

                    LabeledTextField(
                        label = "UPI ID for payment QR",
                        value = state.upiId,
                        onValueChange = viewModel::onUpiIdChange,
                        placeholder = "e.g. sharmamobile@okhdfcbank",
                        error = state.errors[SettingsViewModel.FIELD_UPI],
                        optional = true,
                        leadingIcon = Icons.Rounded.Payments,
                        trailingContent = {
                            androidx.compose.material3.IconButton(
                                onClick = { launchQrScan() },
                                enabled = !readingQr
                            ) {
                                Icon(
                                    Icons.Rounded.QrCodeScanner,
                                    contentDescription = "Scan UPI QR code",
                                    tint = Brand700
                                )
                            }
                        },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        )
                    )
                    Spacer(Modifier.height(9.dp))
                    SecondaryButton(
                        text = if (readingQr) "Reading QR code…" else "Scan QR code to set UPI ID",
                        onClick = { launchQrScan() },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.QrCodeScanner,
                        enabled = !readingQr && !state.saving
                    )
                    Spacer(Modifier.height(7.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = Brand700,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (state.upiId.isBlank()) {
                                "Optional. Type it or scan your UPI QR; invoices will show a payment QR."
                            } else if (UpiPayment.isValid(state.upiId)) {
                                "QR will show on new invoices with the pending balance."
                            } else {
                                "Enter a valid UPI ID like shop@bank."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                    }
                    Spacer(Modifier.height(13.dp))

                    LabeledTextField(
                        label = "Terms & conditions",
                        value = state.terms,
                        onValueChange = viewModel::onTermsChange,
                        placeholder = "Warranty, returns, service notes…",
                        error = state.errors[SettingsViewModel.FIELD_TERMS],
                        optional = true,
                        singleLine = false,
                        minLines = 4,
                        maxLines = 7
                    )
                }
            }

            item(key = "printing") {
                ShopCard {
                    SectionEyebrow("Printing")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Default layout when you open an invoice preview.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(14.dp))
                    SelectableOption(
                        title = InvoiceLayout.A4_TWO_UP.title,
                        description = InvoiceLayout.A4_TWO_UP.description,
                        selected = state.defaultLayout == InvoiceLayout.A4_TWO_UP,
                        onSelect = { viewModel.setDefaultLayout(InvoiceLayout.A4_TWO_UP) }
                    )
                    Spacer(Modifier.height(9.dp))
                    SelectableOption(
                        title = InvoiceLayout.A5_SINGLE.title,
                        description = InvoiceLayout.A5_SINGLE.description,
                        selected = state.defaultLayout == InvoiceLayout.A5_SINGLE,
                        onSelect = { viewModel.setDefaultLayout(InvoiceLayout.A5_SINGLE) }
                    )
                }
            }

            item(key = "backup") {
                ShopCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionEyebrow("Backup & restore")
                        Spacer(Modifier.weight(1f))
                        if (state.backupBusy) {
                            CircularProgressIndicator(
                                color = Brand700,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Create a single file with your shop profile, invoice numbers and every saved invoice. Keep it on a drive or send it to yourself.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(14.dp))
                    SecondaryButton(
                        text = "Export backup file",
                        onClick = { exportLauncher.launch(exportName) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.Download,
                        enabled = !state.backupBusy
                    )
                    Spacer(Modifier.height(9.dp))
                    SecondaryButton(
                        text = "Restore from backup",
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/json", "text/plain", "application/octet-stream")
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.Refresh,
                        enabled = !state.backupBusy
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        state.lastBackupAtMillis?.let {
                            "Last backup: ${DateUtils.formatDateTime(it)}"
                        } ?: "No backup has been created on this phone yet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
            }

            item(key = "about") {
                ShopCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Brand700,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Private by design", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Shop Invoice works fully offline. It has no login, no ads and no internet permission. Everything you enter is stored only on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
            }
        }
    }

    val preview = state.restorePreview
    if (state.showRestoreDialog && preview != null) {
        RestoreDialog(
            shopName = preview.shopName,
            invoiceCount = preview.invoiceCount,
            itemCount = preview.itemCount,
            totalSalesPaise = preview.totalSalesPaise,
            exportedAtMillis = preview.exportedAtMillis,
            mode = state.restoreMode,
            onModeChange = viewModel::setRestoreMode,
            busy = state.backupBusy,
            onDismiss = viewModel::dismissRestore,
            onConfirm = viewModel::confirmRestore
        )
    }
}

@Composable
private fun RestoreDialog(
    shopName: String,
    invoiceCount: Int,
    itemCount: Int,
    totalSalesPaise: Long,
    exportedAtMillis: Long,
    mode: RestoreMode,
    onModeChange: (RestoreMode) -> Unit,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        title = { Text("Restore this backup?") },
        text = {
            Column {
                Text(
                    shopName.ifBlank { "Unknown shop" },
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "$invoiceCount invoice${if (invoiceCount == 1) "" else "s"} · " +
                        "$itemCount product${if (itemCount == 1) "" else "s"} · " +
                        Money.formatRupees(totalSalesPaise, forceDecimals = false),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
                Text(
                    "Backed up ${DateUtils.formatDateTime(exportedAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
                Spacer(Modifier.height(16.dp))
                SelectableOption(
                    title = "Merge with this phone",
                    description = "Add missing invoices. Existing invoices are kept unchanged.",
                    selected = mode == RestoreMode.MERGE,
                    onSelect = { onModeChange(RestoreMode.MERGE) }
                )
                Spacer(Modifier.height(9.dp))
                SelectableOption(
                    title = "Replace everything",
                    description = "Delete local invoices and shop settings, then restore this backup.",
                    selected = mode == RestoreMode.REPLACE,
                    onSelect = { onModeChange(RestoreMode.REPLACE) }
                )
                if (mode == RestoreMode.REPLACE) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "This cannot be undone. Export a backup of the current phone first if you may need it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusUnpaid
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(
                    if (mode == RestoreMode.REPLACE) "Replace & restore" else "Merge backup",
                    color = if (mode == RestoreMode.REPLACE) StatusUnpaid else Brand700
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text("Cancel", color = InkMuted)
            }
        }
    )
}
