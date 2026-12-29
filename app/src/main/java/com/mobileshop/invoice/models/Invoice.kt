package com.mobileshop.invoice.models

import androidx.room.ColumnInfo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ShopProfile(
    val id: Int = 1,
    val shopName: String,
    val address: String = "",
    val mobile: String = "",
    val altMobile: String = "",
    val invoicePrefix: String = DEFAULT_PREFIX,
    val signatureName: String = "",
    val terms: String = DEFAULT_TERMS,
    val upiId: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val isConfigured: Boolean get() = shopName.isNotBlank()

    fun toSnapshot(): ShopSnapshot = ShopSnapshot(
        name = shopName.trim(),
        address = address.trim(),
        mobile = mobile.trim(),
        altMobile = altMobile.trim(),
        signatureName = signatureName.trim(),
        terms = terms.trim(),
        upiId = upiId.trim()
    )

    companion object {
        const val DEFAULT_PREFIX = "INV"
        const val DEFAULT_TERMS =
            "Goods once sold will not be taken back or exchanged.\nWarranty, if any, is as per the manufacturer's policy."
    }
}

data class ShopSnapshot(
    val name: String,
    val address: String,
    val mobile: String,
    val altMobile: String,
    val signatureName: String,
    val terms: String,
    @ColumnInfo(defaultValue = "''") val upiId: String = ""
) {
    val initials: String
        get() = name.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "SI" }

    val contactLine: String
        get() = listOf(mobile, altMobile)
            .filter { it.isNotBlank() }
            .joinToString("  ·  ") { "Mob: $it" }
}

data class InvoiceItem(
    val id: Long = 0,
    val position: Int = 0,
    val brand: String,
    val model: String,
    val ram: String,
    val storage: String,
    val color: String,
    val imei1: String,
    val imei2: String = "",
    val quantity: Int,
    val unitPricePaise: Long,
    val discountPaise: Long = 0
) {
    val grossPaise: Long get() = unitPricePaise * quantity.toLong()
    val amountPaise: Long get() = grossPaise - discountPaise
    val productLabel: String get() = listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ")
    val ramStorageLabel: String get() = listOf(ram, storage).filter { it.isNotBlank() }.joinToString(" / ")

    fun allImeis(): List<String> = listOf(imei1, imei2).filter { it.isNotBlank() }
}

data class InvoiceTotals(
    val subtotalPaise: Long,
    val discountPaise: Long,
    val grandTotalPaise: Long,
    val totalQuantity: Int
)

data class Invoice(
    val id: Long,
    val invoiceNumber: String,
    val sequenceNumber: Int,
    val invoicePrefix: String,
    val invoiceDateMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val editCount: Int,
    val customerName: String,
    val customerMobile: String,
    val customerAddress: String,
    val items: List<InvoiceItem>,
    val subtotalPaise: Long,
    val discountPaise: Long,
    val grandTotalPaise: Long,
    val paidPaise: Long,
    val balancePaise: Long,
    val totalQuantity: Int,
    val shop: ShopSnapshot
) {
    val paymentStatus: PaymentStatus
        get() = PaymentStatus.from(balancePaise, paidPaise)

    val isEdited: Boolean get() = editCount > 0

    val invoiceDate: LocalDate
        get() = Instant.ofEpochMilli(invoiceDateMillis)
            .atZone(ZoneId.systemDefault()).toLocalDate()

    val primaryImeis: List<String>
        get() = items.flatMap { it.allImeis() }
}

data class InvoiceSummary(
    val id: Long,
    val invoiceNumber: String,
    val invoiceDateMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val editCount: Int,
    val customerName: String,
    val customerMobile: String,
    val grandTotalPaise: Long,
    val paidPaise: Long,
    val balancePaise: Long,
    val totalQuantity: Int
) {
    val paymentStatus: PaymentStatus
        get() = PaymentStatus.from(balancePaise, paidPaise)

    val isEdited: Boolean get() = editCount > 0
}

enum class PaymentStatus(val label: String, val shortLabel: String) {
    PAID("Paid", "PAID"),
    PARTIAL("Partially paid", "PARTIAL"),
    UNPAID("Payment pending", "UNPAID");

    companion object {
        fun from(balancePaise: Long, paidPaise: Long): PaymentStatus = when {
            balancePaise <= 0 -> PAID
            paidPaise > 0 -> PARTIAL
            else -> UNPAID
        }
    }
}

data class ImeiConflict(
    val imei: String,
    val invoiceNumber: String,
    val customerName: String
)

data class InvoiceDraft(
    val customerName: String,
    val customerMobile: String,
    val customerAddress: String,
    val invoiceDateMillis: Long,
    val items: List<InvoiceItem>,
    val paidPaise: Long
)

object InvoiceCalculator {
    fun totals(items: List<InvoiceItem>): InvoiceTotals {
        var subtotal = 0L
        var discount = 0L
        var quantity = 0
        items.forEach {
            subtotal += it.grossPaise
            discount += it.discountPaise
            quantity += it.quantity
        }
        return InvoiceTotals(
            subtotalPaise = subtotal,
            discountPaise = discount,
            grandTotalPaise = subtotal - discount,
            totalQuantity = quantity
        )
    }
}

enum class InvoiceLayout(
    val key: String,
    val title: String,
    val description: String
) {
    A5_SINGLE(
        key = "A5_SINGLE",
        title = "A5 single",
        description = "One full-detail invoice on A5 paper"
    ),
    A4_TWO_UP(
        key = "A4_TWO_UP",
        title = "A4 · Teal 2 copies",
        description = "Customer + shop copy; up to 4 items on one sheet, 5–20 on two pages"
    );

    companion object {
        fun fromKey(key: String?): InvoiceLayout =
            entries.firstOrNull { it.key == key } ?: A4_TWO_UP
    }
}
