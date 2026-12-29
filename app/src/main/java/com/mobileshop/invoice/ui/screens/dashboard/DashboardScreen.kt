package com.mobileshop.invoice.ui.screens.dashboard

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mobileshop.invoice.models.Money
import com.mobileshop.invoice.ui.components.HeaderIconButton
import com.mobileshop.invoice.ui.components.InfoBanner
import com.mobileshop.invoice.ui.components.InitialsAvatar
import com.mobileshop.invoice.ui.components.InvoiceRowCard
import com.mobileshop.invoice.ui.components.ScreenLoading
import com.mobileshop.invoice.ui.components.SectionEyebrow
import com.mobileshop.invoice.ui.components.ShopCard
import com.mobileshop.invoice.ui.components.TextAction
import com.mobileshop.invoice.ui.rememberInvoiceApplication
import com.mobileshop.invoice.ui.theme.Brand600
import com.mobileshop.invoice.ui.theme.Brand700
import com.mobileshop.invoice.ui.theme.Brand800
import com.mobileshop.invoice.ui.theme.Gold050
import com.mobileshop.invoice.ui.theme.Gold100
import com.mobileshop.invoice.ui.theme.Gold500
import com.mobileshop.invoice.ui.theme.InkMuted
import com.mobileshop.invoice.ui.theme.Paper
import com.mobileshop.invoice.ui.theme.StatusPartial
import com.mobileshop.invoice.ui.theme.StatusPartialBg
import com.mobileshop.invoice.ui.theme.StatusUnpaid
import com.mobileshop.invoice.ui.theme.StatusUnpaidBg
import com.mobileshop.invoice.utils.DateUtils

@Composable
fun DashboardScreen(
    onNewInvoice: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInvoice: (Long) -> Unit
) {
    val app = rememberInvoiceApplication()
    val viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.factory(app))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.loading && state.shop == null && state.error == null) {
        Box(modifier = Modifier.fillMaxSize().background(Paper)) {
            ScreenLoading("Opening your invoice book…")
        }
        return
    }

    val shopName = state.shop?.shopName?.takeIf { it.isNotBlank() } ?: "Your mobile shop"
    val createAction = if (state.shop?.isConfigured == true) onNewInvoice else onOpenSettings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InitialsAvatar(
                name = shopName,
                size = 42.dp,
                background = Brand700,
                foreground = Gold500
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    shopName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "Offline invoice book",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
            }
            HeaderIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Shop settings",
                onClick = onOpenSettings
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 8.dp, bottom = 30.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.error != null) {
                item(key = "error") {
                    InfoBanner(
                        title = "Could not refresh everything",
                        message = state.error.orEmpty(),
                        icon = Icons.Rounded.WarningAmber,
                        tint = StatusUnpaid,
                        background = StatusUnpaidBg
                    )
                }
            }

            if (state.shop?.isConfigured != true) {
                item(key = "setup") {
                    InfoBanner(
                        title = "Finish setting up your shop",
                        message = "Add your shop name, mobile and invoice prefix. Your first bill will be ready in under a minute.",
                        icon = Icons.Rounded.Storefront,
                        actionLabel = "Open settings",
                        onAction = onOpenSettings
                    )
                }
            }

            item(key = "hero") {
                HeroCard(
                    greeting = DateUtils.greeting(),
                    dateLine = "${DateUtils.formatWeekday(DateUtils.todayMillis())}, ${DateUtils.formatShortDate(DateUtils.todayMillis())}",
                    shopReady = state.shop?.isConfigured == true,
                    onCreate = createAction
                )
            }

            item(key = "stats") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SalesCard(
                        totalSalesPaise = state.totalSalesPaise,
                        pendingPaise = state.pendingPaise,
                        pendingInvoices = state.pendingInvoices
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MiniStat(
                            icon = Icons.Rounded.ReceiptLong,
                            label = "Invoices",
                            value = state.totalInvoices.toString(),
                            supporting = "All saved",
                            modifier = Modifier.weight(1f)
                        )
                        MiniStat(
                            icon = Icons.Rounded.Today,
                            label = "Today",
                            value = state.todayInvoices.toString(),
                            supporting = DateUtils.relativeDayLabel(DateUtils.todayMillis()),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item(key = "recent_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionEyebrow("Recent invoices")
                    if (state.recent.isNotEmpty()) {
                        TextAction(text = "View all", onClick = onOpenHistory)
                    }
                }
            }

            item(key = "recent_list") {
                if (state.recent.isEmpty()) {
                    ShopCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Gold050),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.ReceiptLong,
                                    contentDescription = null,
                                    tint = Brand700,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "No invoices yet",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    "Your first saved invoice will appear here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkMuted
                                )
                            }
                            Icon(
                                Icons.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = Brand700,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.recent.forEach { invoice ->
                            InvoiceRowCard(
                                invoice = invoice,
                                onClick = { onOpenInvoice(invoice.id) }
                            )
                        }
                    }
                }
            }

            item(key = "quick") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionEyebrow("Quick access")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QuickAccessCard(
                            icon = Icons.Rounded.History,
                            title = "Invoice history",
                            subtitle = "Search, reprint, export",
                            onClick = onOpenHistory,
                            modifier = Modifier.weight(1f)
                        )
                        QuickAccessCard(
                            icon = Icons.Rounded.Settings,
                            title = "Shop settings",
                            subtitle = "Profile, UPI, paper, backup",
                            onClick = onOpenSettings,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item(key = "privacy") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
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
                        "100% offline · Your data stays on this phone",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    greeting: String,
    dateLine: String,
    shopReady: Boolean,
    onCreate: () -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(listOf(Brand800, Brand600))
            )
            .border(1.dp, Gold500.copy(alpha = 0.28f), shape)
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Gold500.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.TrendingUp,
                    contentDescription = null,
                    tint = Gold500,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    greeting.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    ),
                    color = Gold500
                )
                Text(
                    dateLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            if (shopReady) "Ready for your\nnext customer?" else "Set up your shop,\nthen start billing.",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (shopReady) {
                "Create a bill in seconds. Print, share or export it as a clean PDF."
            } else {
                "Your shop name, UPI ID and invoice prefix live in Settings."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.74f)
        )
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Gold500)
                .clickable(onClick = onCreate)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = null,
                tint = Brand800,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                if (shopReady) "Create new invoice" else "Open shop settings",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Brand800,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Rounded.ArrowForward,
                contentDescription = null,
                tint = Brand800,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SalesCard(
    totalSalesPaise: Long,
    pendingPaise: Long,
    pendingInvoices: Int
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionEyebrow("Lifetime sales")
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Rounded.TrendingUp,
                contentDescription = null,
                tint = Gold500,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            Money.formatRupees(totalSalesPaise, forceDecimals = false),
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Billed across every saved invoice",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (pendingPaise > 0) StatusPartialBg else Gold050)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Rounded.AccountBalanceWallet,
                contentDescription = null,
                tint = if (pendingPaise > 0) StatusPartial else Brand700,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Pending payments",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
                Text(
                    Money.formatRupees(pendingPaise, forceDecimals = false),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (pendingPaise > 0) StatusPartial else Brand700
                )
            }
            Text(
                if (pendingInvoices == 0) {
                    "All settled"
                } else {
                    "$pendingInvoices to collect"
                },
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted
            )
        }
    }
}

@Composable
private fun MiniStat(
    icon: ImageVector,
    label: String,
    value: String,
    supporting: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Gold050),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Brand700, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted,
                maxLines = 1
            )
            Text(
                supporting,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickAccessCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(15.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Gold050),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Brand700, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Rounded.ArrowForward,
                contentDescription = null,
                tint = InkMuted,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(2.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted,
            maxLines = 2
        )
    }
}
