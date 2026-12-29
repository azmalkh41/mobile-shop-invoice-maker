package com.mobileshop.invoice.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.mobileshop.invoice.InvoiceApplication

@Composable
fun rememberInvoiceApplication(): InvoiceApplication {
    val context = LocalContext.current
    return remember(context) { context.applicationContext as InvoiceApplication }
}
