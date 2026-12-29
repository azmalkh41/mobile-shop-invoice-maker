package com.mobileshop.invoice.ui.screens.preview

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mobileshop.invoice.models.InvoiceLayout
import com.mobileshop.invoice.printing.PdfActions
import com.mobileshop.invoice.ui.components.BottomActionBar
import com.mobileshop.invoice.ui.components.EmptyState
import com.mobileshop.invoice.ui.components.HeaderIconButton
import com.mobileshop.invoice.ui.components.InfoBanner
import com.mobileshop.invoice.ui.components.PrimaryButton
import com.mobileshop.invoice.ui.components.ScreenLoading
import com.mobileshop.invoice.ui.components.ScreenTopBar
import com.mobileshop.invoice.ui.components.SecondaryButton
import com.mobileshop.invoice.ui.components.SectionEyebrow
import com.mobileshop.invoice.ui.components.ShopCard
import com.mobileshop.invoice.ui.rememberInvoiceApplication
import com.mobileshop.invoice.ui.theme.Gold050
import com.mobileshop.invoice.ui.theme.Gold100
import com.mobileshop.invoice.ui.theme.Brand700
import com.mobileshop.invoice.ui.theme.InkMuted
import com.mobileshop.invoice.ui.theme.Paper
import com.mobileshop.invoice.ui.theme.StatusUnpaid
import com.mobileshop.invoice.ui.theme.StatusUnpaidBg

@Composable
fun InvoicePreviewScreen(
    invoiceId: Long,
    layoutArg: String,
    justSaved: Boolean,
    onBack: () -> Unit
) {
    val app = rememberInvoiceApplication()
    val viewModel: InvoicePreviewViewModel = viewModel(
        factory = InvoicePreviewViewModel.factory(app, invoiceId, layoutArg, justSaved)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showSavedBanner by remember { mutableStateOf(justSaved) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportPdf(uri)
    }

    val invoice = state.invoice
    Scaffold(
        containerColor = Paper,
        topBar = {
            ScreenTopBar(
                title = "Invoice preview",
                onBack = onBack,
                subtitle = invoice?.invoiceNumber ?: "Preparing PDF"
            ) {
                HeaderIconButton(
                    icon = Icons.Rounded.Share,
                    contentDescription = "Share invoice PDF",
                    onClick = {
                        val file = state.pdfFile
                        if (file != null && invoice != null) {
                            PdfActions.share(context, file, invoice.invoiceNumber)
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (invoice != null) {
                BottomActionBar {
                    SecondaryButton(
                        text = "Export PDF",
                        onClick = { exportLauncher.launch(viewModel.suggestedExportName()) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Download,
                        enabled = state.canExport
                    )
                    PrimaryButton(
                        text = "Print",
                        onClick = {
                            val file = state.pdfFile
                            if (file != null) {
                                try {
                                    PdfActions.print(
                                        context = context,
                                        pdfFile = file,
                                        jobName = "Invoice ${invoice.invoiceNumber}",
                                        pageCount = state.totalPageCount,
                                        layout = state.layout
                                    )
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        e.message ?: "No print service is available. Export the PDF instead.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1.2f),
                        icon = Icons.Rounded.Print,
                        enabled = state.canExport
                    )
                }
            }
        }
    ) { padding ->
        if (state.loading) {
            ScreenLoading("Preparing your invoice…", modifier = Modifier.padding(padding))
            return@Scaffold
        }

        if (invoice == null) {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                EmptyState(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "Preview unavailable",
                    message = state.error ?: "This invoice could not be loaded.",
                    actionLabel = "Try again",
                    onAction = viewModel::retry,
                    modifier = Modifier.weight(1f)
                )
            }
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
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            if (showSavedBanner) {
                item(key = "saved") {
                    InfoBanner(
                        title = "Invoice saved",
                        message = "${invoice.invoiceNumber} is ready. Check the preview, then print or export a PDF.",
                        icon = Icons.Rounded.CheckCircle,
                        tint = Brand700,
                        background = Gold050,
                        onDismiss = { showSavedBanner = false }
                    )
                }
            }

            state.message?.let { message ->
                item(key = "message") {
                    InfoBanner(
                        title = if (state.messageIsError) "Could not save the PDF" else "PDF export",
                        message = message,
                        icon = if (state.messageIsError) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                        tint = if (state.messageIsError) StatusUnpaid else Brand700,
                        background = if (state.messageIsError) StatusUnpaidBg else Gold050,
                        onDismiss = viewModel::clearMessage
                    )
                }
            }

            state.tooLargeMessage?.let { message ->
                item(key = "too_large") {
                    InfoBanner(
                        title = "This layout is too small",
                        message = message,
                        icon = Icons.Rounded.WarningAmber,
                        tint = StatusUnpaid,
                        background = StatusUnpaidBg,
                        actionLabel = "Use A5 single",
                        onAction = { viewModel.selectLayout(InvoiceLayout.A5_SINGLE) }
                    )
                }
            }

            if (state.error != null && state.tooLargeMessage == null) {
                item(key = "error") {
                    InfoBanner(
                        title = "Preview could not be generated",
                        message = state.error.orEmpty(),
                        icon = Icons.Rounded.WarningAmber,
                        tint = StatusUnpaid,
                        background = StatusUnpaidBg,
                        actionLabel = "Try again",
                        onAction = viewModel::retry
                    )
                }
            }

            item(key = "layout") {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SectionEyebrow("Paper layout")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LayoutChoiceCard(
                            layout = InvoiceLayout.A4_TWO_UP,
                            selected = state.layout == InvoiceLayout.A4_TWO_UP,
                            onClick = { viewModel.selectLayout(InvoiceLayout.A4_TWO_UP) },
                            modifier = Modifier.weight(1f)
                        )
                        LayoutChoiceCard(
                            layout = InvoiceLayout.A5_SINGLE,
                            selected = state.layout == InvoiceLayout.A5_SINGLE,
                            onClick = { viewModel.selectLayout(InvoiceLayout.A5_SINGLE) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (state.generating) {
                item(key = "progress") {
                    Column {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = Brand700,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Rendering print-ready PDF…",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                    }
                }
            }

            if (state.pages.isEmpty() && !state.generating) {
                item(key = "no_pages") {
                    ShopCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.Print,
                                contentDescription = null,
                                tint = Brand700,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "No preview to show",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Choose a paper layout above to render the invoice.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            state.pages.forEachIndexed { index, bitmap ->
                item(key = "page-$index") {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Page ${index + 1} of ${state.totalPageCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = InkMuted
                            )
                            Text(
                                when {
                                    state.layout == InvoiceLayout.A5_SINGLE -> "A5 portrait"
                                    invoice.items.size <= 4 -> "A4 · two copies"
                                    index == 0 -> "A4 · customer copy"
                                    else -> "A4 · shop copy"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Brand700
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(androidx.compose.ui.graphics.Color.White)
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(12.dp)
                                )
                        ) {
                            val image = remember(bitmap) { bitmap.asImageBitmap() }
                            Image(
                                bitmap = image,
                                contentDescription = "Invoice page ${index + 1}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat()),
                                contentScale = ContentScale.FillWidth
                            )
                            if (state.generating) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = Brand700,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.previewLimited) {
                item(key = "limited") {
                    Text(
                        "Preview shows the first ${state.pages.size} pages to keep the app responsive. Printing and export include all ${state.totalPageCount} pages.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                }
            }

            item(key = "print_hint") {
                ShopCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Gold050),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Print,
                                contentDescription = null,
                                tint = Brand700,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Before you print", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Android handles the printer connection.",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                        }
                    }
                    Spacer(Modifier.height(11.dp))
                    Text(
                        "Install your printer maker's Android print plugin, then keep the phone and printer on the same Wi-Fi network. The Android print dialog lets you choose copies, paper and the print service.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        if (state.layout == InvoiceLayout.A5_SINGLE) {
                            "Choose A5 paper (or let the print service scale the A5 page). The PDF matches this preview exactly."
                        } else if (invoice.items.size <= 4) {
                            "Print this sheet on A4, then cut along the dashed guide. The top half is the customer copy and the bottom half is your shop copy."
                        } else {
                            "Print both pages on A4. Page 1 is the customer copy and page 2 is your shop copy."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "No printer plugin? Use Export PDF and share or save the file. Printing directly from a Wi-Fi printer without an Android print service is not possible.",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun LayoutChoiceCard(
    layout: InvoiceLayout,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) Gold050 else MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Brand700.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (layout == InvoiceLayout.A5_SINGLE) Icons.Rounded.ReceiptLong else Icons.Rounded.ContentCopy,
                contentDescription = null,
                tint = if (selected) Brand700 else InkMuted,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                layout.title,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Brand700 else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            layout.description,
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted,
            maxLines = 2
        )
        if (selected) {
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = Brand700,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Selected", style = MaterialTheme.typography.labelSmall, color = Brand700)
            }
        }
    }
}
