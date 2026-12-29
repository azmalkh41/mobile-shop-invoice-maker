package com.mobileshop.invoice.data

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import com.mobileshop.invoice.BuildConfig
import com.mobileshop.invoice.database.AppDatabase
import com.mobileshop.invoice.database.InvoiceEntity
import com.mobileshop.invoice.database.InvoiceItemEntity
import com.mobileshop.invoice.database.InvoiceSequenceEntity
import com.mobileshop.invoice.database.ShopProfileEntity
import com.mobileshop.invoice.models.Money
import com.mobileshop.invoice.models.ShopProfile
import com.mobileshop.invoice.models.ShopSnapshot
import com.mobileshop.invoice.utils.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.format.DateTimeFormatter
import java.time.LocalDateTime

data class BackupInvoice(
    val invoice: InvoiceEntity,
    val items: List<InvoiceItemEntity>
)

data class BackupPayload(
    val exportedAtMillis: Long,
    val shop: ShopProfileEntity?,
    val sequenceLastNumber: Int,
    val invoices: List<BackupInvoice>
)

data class BackupPreview(
    val exportedAtMillis: Long,
    val shopName: String,
    val invoiceCount: Int,
    val itemCount: Int,
    val totalSalesPaise: Long
)

data class RestoreResult(
    val mode: RestoreMode,
    val addedInvoices: Int,
    val skippedInvoices: Int
)

enum class RestoreMode { REPLACE, MERGE }

class BackupRepository(
    private val database: AppDatabase,
    private val contentResolver: ContentResolver
) {
    private val shopDao = database.shopDao()
    private val invoiceDao = database.invoiceDao()
    private val sequenceDao = database.sequenceDao()

    suspend fun exportTo(uri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val json = buildBackupJson()
            val bytes = json.toByteArray(Charsets.UTF_8)
            val stream = contentResolver.openOutputStream(uri, "wt")
                ?: contentResolver.openOutputStream(uri, "w")
            stream?.use { output ->
                output.write(bytes)
                output.flush()
            } ?: error("Could not open the selected file for writing")
            bytes.size.toLong()
        }
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        val shop = shopDao.getProfile()
        val sequences = sequenceDao.getAllSequences()
        val invoices = invoiceDao.getAllWithItems()
        val maxSequence = maxOf(
            sequences.maxOfOrNull { it.lastNumber } ?: 0,
            invoices.maxOfOrNull { it.invoice.sequenceNumber } ?: 0
        )

        val root = JSONObject().apply {
            put("format", FORMAT_NAME)
            put("version", FORMAT_VERSION)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("exportedAt", System.currentTimeMillis())
            put("sequenceLastNumber", maxSequence)
            put("shop", shop?.toJson() ?: JSONObject.NULL)
        }

        val invoiceArray = JSONArray()
        invoices.forEach { relation ->
            val entity = relation.invoice
            val invoiceJson = JSONObject().apply {
                put("invoiceNumber", entity.invoiceNumber)
                put("sequenceNumber", entity.sequenceNumber)
                put("invoicePrefix", entity.invoicePrefix)
                put("invoiceDate", entity.invoiceDateMillis)
                put("createdAt", entity.createdAtMillis)
                put("updatedAt", entity.updatedAtMillis)
                put("editCount", entity.editCount)
                put("customerName", entity.customerName)
                put("customerMobile", entity.customerMobile)
                put("customerAddress", entity.customerAddress)
                put("subtotalPaise", entity.subtotalPaise)
                put("discountPaise", entity.discountPaise)
                put("grandTotalPaise", entity.grandTotalPaise)
                put("paidPaise", entity.paidPaise)
                put("balancePaise", entity.balancePaise)
                put("totalQuantity", entity.totalQuantity)
                put("shopSnapshot", entity.shop.toJson())
                put("items", JSONArray().apply {
                    relation.items.sortedBy { it.position }.forEach { item ->
                        put(JSONObject().apply {
                            put("position", item.position)
                            put("brand", item.brand)
                            put("model", item.model)
                            put("ram", item.ram)
                            put("storage", item.storage)
                            put("color", item.color)
                            put("imei1", item.imei1)
                            put("imei2", item.imei2)
                            put("quantity", item.quantity)
                            put("unitPricePaise", item.unitPricePaise)
                            put("discountPaise", item.discountPaise)
                            put("lineTotalPaise", item.lineTotalPaise)
                        })
                    }
                })
            }
            invoiceArray.put(invoiceJson)
        }
        root.put("invoices", invoiceArray)
        root.toString(2)
    }

    suspend fun readBackup(uri: Uri): Result<BackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val text = contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buffer = CharArray(8192)
                    val builder = StringBuilder()
                    var total = 0
                    while (true) {
                        val read = reader.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BACKUP_CHARS) error("Backup file is too large")
                        builder.append(buffer, 0, read)
                    }
                    builder.toString()
                }
            } ?: error("Could not read the selected file")
            parseBackup(text)
        }.mapError()
    }

    fun preview(payload: BackupPayload): BackupPreview = BackupPreview(
        exportedAtMillis = payload.exportedAtMillis,
        shopName = payload.shop?.shopName ?: payload.invoices.firstOrNull()?.invoice?.shop?.name.orEmpty(),
        invoiceCount = payload.invoices.size,
        itemCount = payload.invoices.sumOf { it.items.size },
        totalSalesPaise = payload.invoices.sumOf { it.invoice.grandTotalPaise }
    )

    suspend fun restore(payload: BackupPayload, mode: RestoreMode): RestoreResult =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                if (mode == RestoreMode.REPLACE) {
                    invoiceDao.deleteAllItems()
                    invoiceDao.deleteAllInvoices()
                    sequenceDao.clear()
                    shopDao.clear()
                    payload.shop?.let { shopDao.upsert(it) }
                } else if (shopDao.getProfile() == null) {
                    payload.shop?.let { shopDao.upsert(it) }
                }

                var added = 0
                var skipped = 0
                val existingNumbers = if (mode == RestoreMode.MERGE) {
                    invoiceDao.getAllInvoiceNumbers().toMutableSet()
                } else {
                    mutableSetOf()
                }

                payload.invoices.forEach { relation ->
                    val entity = relation.invoice
                    if (mode == RestoreMode.MERGE && entity.invoiceNumber in existingNumbers) {
                        skipped++
                        return@forEach
                    }
                    val newId = invoiceDao.insertInvoice(entity.copy(id = 0))
                    val items = relation.items.mapIndexed { index, item ->
                        item.copy(
                            id = 0,
                            invoiceId = newId,
                            position = index,
                            lineTotalPaise = item.unitPricePaise * item.quantity - item.discountPaise
                        )
                    }
                    if (items.isNotEmpty()) invoiceDao.insertItems(items)
                    existingNumbers += entity.invoiceNumber
                    added++
                }

                val maxSequence = maxOf(
                    sequenceDao.getSequence()?.lastNumber ?: 0,
                    invoiceDao.maxSequenceNumber(),
                    payload.sequenceLastNumber
                )
                if (maxSequence > 0) {
                    sequenceDao.upsert(InvoiceSequenceEntity(id = 1, lastNumber = maxSequence))
                }
                RestoreResult(mode, added, skipped)
            }
        }

    private fun parseBackup(text: String): BackupPayload {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            error("This file is not a valid Shop Invoice backup")
        }
        if (root.optString("format") != FORMAT_NAME) {
            error("This file is not a Shop Invoice backup")
        }
        val version = root.optInt("version", 0)
        if (version < 1 || version > FORMAT_VERSION) {
            error("This backup was created by an unsupported app version")
        }
        val exportedAt = root.optLong("exportedAt", 0L)
        val shop = root.optJSONObject("shop")?.toShopEntity()
        val sequenceLastNumber = root.optInt("sequenceLastNumber", 0)
        val invoicesArray = root.optJSONArray("invoices")
            ?: error("Backup does not contain invoice data")

        val seenNumbers = mutableSetOf<String>()
        val invoices = buildList {
            for (index in 0 until invoicesArray.length()) {
                val json = invoicesArray.getJSONObject(index)
                val relation = json.toBackupInvoice()
                if (!seenNumbers.add(relation.invoice.invoiceNumber)) {
                    error("Backup contains duplicate invoice number ${relation.invoice.invoiceNumber}")
                }
                add(relation)
            }
        }
        return BackupPayload(exportedAt, shop, sequenceLastNumber, invoices)
    }

    private fun JSONObject.toBackupInvoice(): BackupInvoice {
        val number = requiredString("invoiceNumber")
        val customerName = requiredString("customerName")
        val shopJson = optJSONObject("shopSnapshot")
            ?: error("Invoice $number is missing its shop snapshot")
        val shop = shopJson.toSnapshot()
        val itemsArray = optJSONArray("items")
            ?: error("Invoice $number is missing its items")
        if (itemsArray.length() == 0) error("Invoice $number has no items")
        if (itemsArray.length() > MAX_ITEMS_PER_INVOICE) {
            error("Invoice $number contains too many products to restore safely")
        }
        val items = buildList {
            for (index in 0 until itemsArray.length()) {
                val item = itemsArray.getJSONObject(index)
                val quantity = item.optInt("quantity", 0)
                val price = item.optLong("unitPricePaise", -1)
                val discount = item.optLong("discountPaise", 0)
                if (quantity !in 1..99) error("Invoice $number contains an invalid quantity")
                if (price <= 0 || price > Money.MAX_AMOUNT_PAISE) {
                    error("Invoice $number contains an invalid price")
                }
                if (discount < 0 || discount > price * quantity) {
                    error("Invoice $number contains an invalid discount")
                }
                add(
                    InvoiceItemEntity(
                        invoiceId = 0,
                        position = item.optInt("position", index),
                        brand = item.optString("brand"),
                        model = item.optString("model"),
                        ram = item.optString("ram"),
                        storage = item.optString("storage"),
                        color = item.optString("color"),
                        imei1 = item.optString("imei1"),
                        imei2 = item.optString("imei2"),
                        quantity = quantity,
                        unitPricePaise = price,
                        discountPaise = discount,
                        lineTotalPaise = price * quantity - discount
                    )
                )
            }
        }
        val subtotal = items.sumOf { it.unitPricePaise * it.quantity }
        val discount = items.sumOf { it.discountPaise }
        val grand = subtotal - discount
        val paid = optLong("paidPaise", 0)
        if (paid < 0 || paid > grand) error("Invoice $number has an invalid paid amount")
        val storedGrand = optLong("grandTotalPaise", grand)
        if (storedGrand != grand) error("Invoice $number has inconsistent totals")

        val invoice = InvoiceEntity(
            invoiceNumber = number,
            sequenceNumber = optInt("sequenceNumber", 0),
            invoicePrefix = optString("invoicePrefix", ShopProfile.DEFAULT_PREFIX),
            invoiceDateMillis = optLong("invoiceDate", DateUtils.todayMillis()),
            createdAtMillis = optLong("createdAt", System.currentTimeMillis()),
            updatedAtMillis = optLong("updatedAt", System.currentTimeMillis()),
            editCount = optInt("editCount", 0),
            customerName = customerName,
            customerMobile = optString("customerMobile"),
            customerAddress = optString("customerAddress"),
            subtotalPaise = subtotal,
            discountPaise = discount,
            grandTotalPaise = grand,
            paidPaise = paid,
            balancePaise = grand - paid,
            totalQuantity = items.sumOf { it.quantity },
            shop = shop
        )
        return BackupInvoice(invoice, items)
    }

    private fun ShopProfileEntity.toJson(): JSONObject = JSONObject().apply {
        put("shopName", shopName)
        put("address", address)
        put("mobile", mobile)
        put("altMobile", altMobile)
        put("invoicePrefix", invoicePrefix)
        put("signatureName", signatureName)
        put("terms", terms)
        put("upiId", upiId)
        put("updatedAt", updatedAtMillis)
    }

    private fun JSONObject.toShopEntity(): ShopProfileEntity = ShopProfileEntity(
        shopName = optString("shopName"),
        address = optString("address"),
        mobile = optString("mobile"),
        altMobile = optString("altMobile"),
        invoicePrefix = optString("invoicePrefix", ShopProfile.DEFAULT_PREFIX),
        signatureName = optString("signatureName"),
        terms = optString("terms"),
        upiId = optString("upiId"),
        updatedAtMillis = optLong("updatedAt", System.currentTimeMillis())
    )

    private fun ShopSnapshot.toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("address", address)
        put("mobile", mobile)
        put("altMobile", altMobile)
        put("signatureName", signatureName)
        put("terms", terms)
        put("upiId", upiId)
    }

    private fun JSONObject.toSnapshot(): ShopSnapshot = ShopSnapshot(
        name = optString("name"),
        address = optString("address"),
        mobile = optString("mobile"),
        altMobile = optString("altMobile"),
        signatureName = optString("signatureName"),
        terms = optString("terms"),
        upiId = optString("upiId")
    )

    private fun JSONObject.requiredString(key: String): String {
        val value = optString(key).trim()
        if (value.isEmpty()) error("Backup is missing required field: $key")
        return value
    }

    private fun <T> Result<T>.mapError(): Result<T> = fold(
        onSuccess = { Result.success(it) },
        onFailure = { Result.failure(IllegalStateException(it.message ?: "Could not read backup", it)) }
    )

    fun suggestedBackupFileName(): String {
        val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")
            .format(LocalDateTime.now())
        return "shop-invoice-backup-$stamp.json"
    }


    companion object {
        private const val FORMAT_NAME = "mobile-shop-invoice-backup"
        private const val FORMAT_VERSION = 2
        private const val MAX_BACKUP_CHARS = 25 * 1024 * 1024
        private const val MAX_ITEMS_PER_INVOICE = 200
    }
}
