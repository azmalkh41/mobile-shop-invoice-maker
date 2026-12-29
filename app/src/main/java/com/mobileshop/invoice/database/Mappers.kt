package com.mobileshop.invoice.database

import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceItem
import com.mobileshop.invoice.models.InvoiceSummary
import com.mobileshop.invoice.models.ShopProfile

fun ShopProfileEntity.toDomain(): ShopProfile = ShopProfile(
    id = id,
    shopName = shopName,
    address = address,
    mobile = mobile,
    altMobile = altMobile,
    invoicePrefix = invoicePrefix,
    signatureName = signatureName,
    terms = terms,
    upiId = upiId,
    updatedAtMillis = updatedAtMillis
)

fun ShopProfile.toEntity(): ShopProfileEntity = ShopProfileEntity(
    id = 1,
    shopName = shopName.trim(),
    address = address.trim(),
    mobile = mobile.trim(),
    altMobile = altMobile.trim(),
    invoicePrefix = invoicePrefix.trim().uppercase(),
    signatureName = signatureName.trim(),
    terms = terms.trim(),
    upiId = upiId.trim(),
    updatedAtMillis = System.currentTimeMillis()
)

fun InvoiceItemEntity.toDomain(): InvoiceItem = InvoiceItem(
    id = id,
    position = position,
    brand = brand,
    model = model,
    ram = ram,
    storage = storage,
    color = color,
    imei1 = imei1,
    imei2 = imei2,
    quantity = quantity,
    unitPricePaise = unitPricePaise,
    discountPaise = discountPaise
)

fun InvoiceItem.toEntity(invoiceId: Long): InvoiceItemEntity = InvoiceItemEntity(
    id = 0,
    invoiceId = invoiceId,
    position = position,
    brand = brand,
    model = model,
    ram = ram,
    storage = storage,
    color = color,
    imei1 = imei1,
    imei2 = imei2,
    quantity = quantity,
    unitPricePaise = unitPricePaise,
    discountPaise = discountPaise,
    lineTotalPaise = amountPaise
)

fun InvoiceEntity.toSummary(): InvoiceSummary = InvoiceSummary(
    id = id,
    invoiceNumber = invoiceNumber,
    invoiceDateMillis = invoiceDateMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    editCount = editCount,
    customerName = customerName,
    customerMobile = customerMobile,
    grandTotalPaise = grandTotalPaise,
    paidPaise = paidPaise,
    balancePaise = balancePaise,
    totalQuantity = totalQuantity
)

fun InvoiceWithItems.toDomain(): Invoice {
    val sortedItems = items.sortedBy { it.position }.map { it.toDomain() }
    return Invoice(
        id = invoice.id,
        invoiceNumber = invoice.invoiceNumber,
        sequenceNumber = invoice.sequenceNumber,
        invoicePrefix = invoice.invoicePrefix,
        invoiceDateMillis = invoice.invoiceDateMillis,
        createdAtMillis = invoice.createdAtMillis,
        updatedAtMillis = invoice.updatedAtMillis,
        editCount = invoice.editCount,
        customerName = invoice.customerName,
        customerMobile = invoice.customerMobile,
        customerAddress = invoice.customerAddress,
        items = sortedItems,
        subtotalPaise = invoice.subtotalPaise,
        discountPaise = invoice.discountPaise,
        grandTotalPaise = invoice.grandTotalPaise,
        paidPaise = invoice.paidPaise,
        balancePaise = invoice.balancePaise,
        totalQuantity = invoice.totalQuantity,
        shop = invoice.shop
    )
}
