package com.mobileshop.invoice.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ShopDao {
    @Query("SELECT * FROM shop_profile WHERE id = 1")
    fun observeProfile(): Flow<ShopProfileEntity?>

    @Query("SELECT * FROM shop_profile WHERE id = 1")
    suspend fun getProfile(): ShopProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ShopProfileEntity)

    @Query("DELETE FROM shop_profile")
    suspend fun clear()
}

@Dao
interface InvoiceDao {
    @Query("SELECT * FROM invoices ORDER BY invoiceDateMillis DESC, createdAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<InvoiceEntity>>

    @Query(
        """
        SELECT * FROM invoices
        WHERE invoiceDateMillis BETWEEN :fromMillis AND :toMillis
          AND (
            :query = ''
            OR invoiceNumber LIKE '%' || :query || '%'
            OR customerName LIKE '%' || :query || '%'
            OR customerMobile LIKE '%' || :query || '%'
            OR (
              :imeiQuery != ''
              AND EXISTS (
                SELECT 1 FROM invoice_items ii
                WHERE ii.invoiceId = invoices.id
                  AND (ii.imei1 LIKE '%' || :imeiQuery || '%' OR ii.imei2 LIKE '%' || :imeiQuery || '%')
              )
            )
          )
          AND (
            :status = 'ALL'
            OR (:status = 'PAID' AND balancePaise <= 0)
            OR (:status = 'PARTIAL' AND paidPaise > 0 AND balancePaise > 0)
            OR (:status = 'UNPAID' AND paidPaise = 0 AND balancePaise > 0)
          )
        ORDER BY invoiceDateMillis DESC, createdAtMillis DESC, id DESC
        """
    )
    fun observeFiltered(
        query: String,
        imeiQuery: String,
        fromMillis: Long,
        toMillis: Long,
        status: String
    ): Flow<List<InvoiceEntity>>

    @Transaction
    @Query("SELECT * FROM invoices WHERE id = :id")
    fun observeWithItems(id: Long): Flow<InvoiceWithItems?>

    @Transaction
    @Query("SELECT * FROM invoices WHERE id = :id")
    suspend fun getWithItems(id: Long): InvoiceWithItems?

    @Transaction
    @Query("SELECT * FROM invoices ORDER BY id")
    suspend fun getAllWithItems(): List<InvoiceWithItems>

    @Query("SELECT * FROM invoices ORDER BY id")
    suspend fun getAll(): List<InvoiceEntity>

    @Query("SELECT * FROM invoice_items ORDER BY invoiceId, position")
    suspend fun getAllItems(): List<InvoiceItemEntity>

    @Insert
    suspend fun insertInvoice(invoice: InvoiceEntity): Long

    @Update
    suspend fun updateInvoice(invoice: InvoiceEntity)

    @Insert
    suspend fun insertItems(items: List<InvoiceItemEntity>)

    @Query("DELETE FROM invoice_items WHERE invoiceId = :invoiceId")
    suspend fun deleteItemsForInvoice(invoiceId: Long)

    @Query("DELETE FROM invoices WHERE id = :invoiceId")
    suspend fun deleteInvoice(invoiceId: Long)

    @Query("DELETE FROM invoice_items")
    suspend fun deleteAllItems()

    @Query("DELETE FROM invoices")
    suspend fun deleteAllInvoices()

    @Query("SELECT COUNT(*) FROM invoices WHERE invoiceNumber = :number")
    suspend fun countByNumber(number: String): Int

    @Query("SELECT COALESCE(MAX(sequenceNumber), 0) FROM invoices")
    suspend fun maxSequenceNumber(): Int

    @Query("SELECT * FROM invoices WHERE invoiceNumber = :number LIMIT 1")
    suspend fun getByNumber(number: String): InvoiceEntity?

    @Query("SELECT invoiceNumber FROM invoices")
    suspend fun getAllInvoiceNumbers(): List<String>

    @Query(
        """
        SELECT inv.invoiceNumber AS invoiceNumber,
               inv.customerName AS customerName,
               item.imei1 AS imei1,
               item.imei2 AS imei2
        FROM invoice_items item
        INNER JOIN invoices inv ON inv.id = item.invoiceId
        WHERE inv.id != :excludeInvoiceId
          AND (item.imei1 IN (:imeis) OR item.imei2 IN (:imeis))
        """
    )
    suspend fun findImeiConflictsRaw(imeis: List<String>, excludeInvoiceId: Long): List<ImeiConflictRow>
}

@Dao
interface SequenceDao {
    @Query("SELECT * FROM invoice_sequence WHERE id = 1")
    suspend fun getSequence(): InvoiceSequenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sequence: InvoiceSequenceEntity)

    @Query("SELECT * FROM invoice_sequence")
    suspend fun getAllSequences(): List<InvoiceSequenceEntity>

    @Query("DELETE FROM invoice_sequence")
    suspend fun clear()
}
