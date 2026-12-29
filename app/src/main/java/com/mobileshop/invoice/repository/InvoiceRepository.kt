package com.mobileshop.invoice.repository

import androidx.room.withTransaction
import com.mobileshop.invoice.database.AppDatabase
import com.mobileshop.invoice.database.InvoiceEntity
import com.mobileshop.invoice.database.InvoiceSequenceEntity
import com.mobileshop.invoice.database.toDomain
import com.mobileshop.invoice.database.toEntity
import com.mobileshop.invoice.database.toSummary
import com.mobileshop.invoice.models.ImeiConflict
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceCalculator
import com.mobileshop.invoice.models.InvoiceDraft
import com.mobileshop.invoice.models.InvoiceItem
import com.mobileshop.invoice.models.InvoiceSummary
import com.mobileshop.invoice.models.ShopProfile
import com.mobileshop.invoice.models.Validators
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class InvoiceRepository(private val database: AppDatabase) {
    private val invoiceDao = database.invoiceDao()
    private val sequenceDao = database.sequenceDao()

    fun observeSummaries(): Flow<List<InvoiceSummary>> =
        invoiceDao.observeAll().map { rows -> rows.map { it.toSummary() } }

    fun observeFiltered(
        query: String,
        fromMillis: Long,
        toMillis: Long,
        status: String
    ): Flow<List<InvoiceSummary>> {
        val trimmed = query.trim()
        val digits = trimmed.filter { it.isDigit() }
        val imeiQuery = if (digits.length in 5..17) digits else ""
        // A phone number typed with spaces/+/hyphens should still match the
        // normalized digits stored on the invoice.
        val textQuery = if (
            digits.isNotEmpty() &&
            trimmed.all { it.isDigit() || it.isWhitespace() || it == '+' || it == '-' || it == '(' || it == ')' }
        ) {
            digits
        } else {
            trimmed
        }
        return invoiceDao.observeFiltered(
            query = textQuery,
            imeiQuery = imeiQuery,
            fromMillis = fromMillis,
            toMillis = toMillis,
            status = status
        ).map { rows -> rows.map { it.toSummary() } }
    }

    fun observeInvoice(id: Long): Flow<Invoice?> =
        invoiceDao.observeWithItems(id).map { it?.toDomain() }

    suspend fun getInvoice(id: Long): Invoice? =
        invoiceDao.getWithItems(id)?.toDomain()

    suspend fun peekNextInvoiceNumber(prefix: String): String {
        val normalizedPrefix = normalizedPrefix(prefix)
        val lastSequence = maxOf(
            sequenceDao.getSequence()?.lastNumber ?: 0,
            invoiceDao.maxSequenceNumber()
        )
        var next = lastSequence + 1
        while (invoiceDao.countByNumber(formatInvoiceNumber(normalizedPrefix, next)) > 0) {
            next++
        }
        return formatInvoiceNumber(normalizedPrefix, next)
    }

    suspend fun createInvoice(draft: InvoiceDraft, shop: ShopProfile): Invoice {
        require(shop.isConfigured) { "Set up your shop before creating an invoice" }
        val validated = validateDraft(draft)
        val prefix = normalizedPrefix(shop.invoicePrefix)
        val snapshot = shop.toSnapshot()
        val now = System.currentTimeMillis()

        val invoiceId = database.withTransaction {
            val lastSequence = maxOf(
                sequenceDao.getSequence()?.lastNumber ?: 0,
                invoiceDao.maxSequenceNumber()
            )
            var sequence = lastSequence + 1
            while (invoiceDao.countByNumber(formatInvoiceNumber(prefix, sequence)) > 0) {
                sequence++
            }
            val number = formatInvoiceNumber(prefix, sequence)
            val entity = InvoiceEntity(
                invoiceNumber = number,
                sequenceNumber = sequence,
                invoicePrefix = prefix,
                invoiceDateMillis = draft.invoiceDateMillis,
                createdAtMillis = now,
                updatedAtMillis = now,
                editCount = 0,
                customerName = draft.customerName.trim(),
                customerMobile = Validators.normalizePhone(draft.customerMobile),
                customerAddress = draft.customerAddress.trim(),
                subtotalPaise = validated.totals.subtotalPaise,
                discountPaise = validated.totals.discountPaise,
                grandTotalPaise = validated.totals.grandTotalPaise,
                paidPaise = draft.paidPaise,
                balancePaise = validated.totals.grandTotalPaise - draft.paidPaise,
                totalQuantity = validated.totals.totalQuantity,
                shop = snapshot
            )
            val newId = invoiceDao.insertInvoice(entity)
            invoiceDao.insertItems(validated.items.mapIndexed { index, item ->
                item.copy(position = index).toEntity(newId)
            })
            sequenceDao.upsert(InvoiceSequenceEntity(id = 1, lastNumber = sequence))
            newId
        }
        return requireNotNull(invoiceDao.getWithItems(invoiceId)?.toDomain()) {
            "Unable to load saved invoice"
        }
    }

    /**
     * Updates an issued invoice while preserving its number, date, original shop
     * snapshot and creation time. The edit counter makes changes visible.
     */
    suspend fun updateInvoice(id: Long, draft: InvoiceDraft): Invoice {
        val validated = validateDraft(draft)
        database.withTransaction {
            val existing = requireNotNull(invoiceDao.getWithItems(id)) { "Invoice no longer exists" }
            val now = System.currentTimeMillis()
            val updated = existing.invoice.copy(
                customerName = draft.customerName.trim(),
                customerMobile = Validators.normalizePhone(draft.customerMobile),
                customerAddress = draft.customerAddress.trim(),
                subtotalPaise = validated.totals.subtotalPaise,
                discountPaise = validated.totals.discountPaise,
                grandTotalPaise = validated.totals.grandTotalPaise,
                paidPaise = draft.paidPaise,
                balancePaise = validated.totals.grandTotalPaise - draft.paidPaise,
                totalQuantity = validated.totals.totalQuantity,
                updatedAtMillis = now,
                editCount = existing.invoice.editCount + 1
            )
            invoiceDao.updateInvoice(updated)
            invoiceDao.deleteItemsForInvoice(id)
            invoiceDao.insertItems(validated.items.mapIndexed { index, item ->
                item.copy(position = index).toEntity(id)
            })
        }
        return requireNotNull(invoiceDao.getWithItems(id)?.toDomain()) {
            "Unable to load updated invoice"
        }
    }

    suspend fun deleteInvoice(id: Long) {
        database.withTransaction {
            invoiceDao.deleteInvoice(id)
        }
    }

    suspend fun findImeiConflicts(imeis: List<String>, excludeInvoiceId: Long?): List<ImeiConflict> {
        val normalized = imeis
            .map { Validators.normalizeImei(it) }
            .filter { it.isNotBlank() }
            .distinct()
        if (normalized.isEmpty()) return emptyList()
        val rows = invoiceDao.findImeiConflictsRaw(normalized, excludeInvoiceId ?: -1L)
        return buildList {
            normalized.forEach { imei ->
                rows.forEach { row ->
                    if (row.imei1 == imei || row.imei2 == imei) {
                        add(ImeiConflict(imei, row.invoiceNumber, row.customerName))
                    }
                }
            }
        }.distinctBy { it.imei to it.invoiceNumber }
    }

    private fun validateDraft(draft: InvoiceDraft): ValidatedDraft {
        require(draft.items.isNotEmpty()) { "Add at least one product" }
        require(draft.customerName.isNotBlank()) { "Customer name is required" }
        require(Validators.isValidMobile(draft.customerMobile)) { "Customer mobile is invalid" }
        require(draft.paidPaise >= 0) { "Paid amount cannot be negative" }

        val items = draft.items.mapIndexed { index, item ->
            require(item.quantity in 1..99) { "Quantity must be between 1 and 99" }
            require(item.unitPricePaise > 0) { "Unit price must be greater than zero" }
            require(item.discountPaise >= 0) { "Discount cannot be negative" }
            require(item.discountPaise <= item.grossPaise) { "Discount cannot exceed the item amount" }
            item.copy(position = index)
        }
        val totals = InvoiceCalculator.totals(items)
        require(totals.grandTotalPaise >= 0) { "Grand total cannot be negative" }
        require(draft.paidPaise <= totals.grandTotalPaise) {
            "Amount paid cannot exceed the grand total"
        }
        // Guard against duplicate IMEIs inside the same invoice as well.
        val imeis = items.flatMap { it.allImeis() }
        require(imeis.size == imeis.distinct().size) {
            "The same IMEI is used more than once in this invoice"
        }
        return ValidatedDraft(items, totals)
    }

    private data class ValidatedDraft(
        val items: List<InvoiceItem>,
        val totals: com.mobileshop.invoice.models.InvoiceTotals
    )

    companion object {
        fun normalizedPrefix(prefix: String): String =
            Validators.normalizePrefix(prefix).ifBlank { ShopProfile.DEFAULT_PREFIX }

        fun formatInvoiceNumber(prefix: String, sequence: Int): String =
            normalizedPrefix(prefix) + sequence.toString().padStart(3, '0')
    }
}
