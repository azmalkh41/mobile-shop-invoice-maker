package com.mobileshop.invoice.pdf

import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.utils.DateUtils

/**
 * Maps the app's paise-based [Invoice] model onto the teal A4 design model.
 * Amounts stay exact: per-unit discount is derived from the line discount so
 * TealItem.amount reproduces items.amountPaise.
 */
internal fun Invoice.toTealInvoice(): TealInvoice {
    val shopName = shop.name.trim().ifBlank { "Mobile Shop" }
    val addressLine = shop.address.lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString(", ")
    val phone = shop.mobile.trim().ifBlank { shop.altMobile.trim() }
    val address = customerAddress.lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString(", ")

    val tealItems = items.map { item ->
        val qty = item.quantity.coerceAtLeast(1)
        TealItem(
            name = item.productLabel.trim().ifBlank { "Item" },
            ramStorage = item.ramStorageLabel.trim(),
            colour = item.color.trim(),
            imei1 = item.imei1.trim(),
            imei2 = item.imei2.trim(),
            qty = qty,
            rate = item.unitPricePaise / 100.0,
            discount = (item.discountPaise / 100.0) / qty
        )
    }

    return TealInvoice(
        shop = TealShop(
            name = shopName,
            addressLine = addressLine,
            phone = phone,
            upiId = shop.upiId.trim(),
            signatoryName = shop.signatureName.trim()
        ),
        no = invoiceNumber,
        dateText = DateUtils.formatShortDate(invoiceDateMillis),
        customerName = customerName.trim().ifBlank { "Customer" },
        customerMobile = customerMobile.trim(),
        customerAddress = address,
        items = tealItems,
        paid = paidPaise / 100.0,
        terms = shop.terms.trim()
    )
}
