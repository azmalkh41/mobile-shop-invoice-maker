package com.mobileshop.invoice.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ShopProfileEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class,
        InvoiceSequenceEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun shopDao(): ShopDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun sequenceDao(): SequenceDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /**
         * v2 adds the UPI ID to the saved shop profile and to each invoice's
         * shop snapshot. Existing rows are preserved and print without a QR
         * until the shop saves a UPI ID and issues a new invoice.
         */
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `shop_profile` ADD COLUMN `upiId` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE `invoices` ADD COLUMN `shop_upiId` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mobile_shop_invoice.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
