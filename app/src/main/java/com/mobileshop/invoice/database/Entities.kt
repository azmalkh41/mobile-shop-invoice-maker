package com.mobileshop.invoice.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.mobileshop.invoice.models.ShopSnapshot

@Entity(tableName = "shop_profile")
data class ShopProfileEntity(
    @PrimaryKey val id: Int = 1,
    val shopName: String,
    val address: String = "",
    val mobile: String = "",
    val altMobile: String = "",
    val invoicePrefix: String = "INV",
    val signatureName: String = "",
    val terms: String = "",
    @ColumnInfo(defaultValue = "''") val upiId: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "invoices",
    indices = [
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["invoiceDateMillis"]),
        Index(value = ["createdAtMillis"]),
        Index(value = ["customerName"]),
        Index(value = ["customerMobile"])
    ]
)
data class InvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
    val subtotalPaise: Long,
    val discountPaise: Long,
    val grandTotalPaise: Long,
    val paidPaise: Long,
    val balancePaise: Long,
    val totalQuantity: Int,
    @Embedded(prefix = "shop_") val shop: ShopSnapshot
)

@Entity(
    tableName = "invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = InvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["invoiceId"]),
        Index(value = ["imei1"]),
        Index(value = ["imei2"])
    ]
)
data class InvoiceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val position: Int,
    val brand: String,
    val model: String,
    val ram: String,
    val storage: String,
    val color: String,
    val imei1: String,
    val imei2: String,
    val quantity: Int,
    val unitPricePaise: Long,
    val discountPaise: Long,
    val lineTotalPaise: Long
)

@Entity(tableName = "invoice_sequence")
data class InvoiceSequenceEntity(
    @PrimaryKey val id: Int = 1,
    val lastNumber: Int
)

data class InvoiceWithItems(
    @Embedded val invoice: InvoiceEntity,
    @Relation(parentColumn = "id", entityColumn = "invoiceId")
    val items: List<InvoiceItemEntity>
)

data class ImeiConflictRow(
    val invoiceNumber: String,
    val customerName: String,
    val imei1: String,
    val imei2: String
)
