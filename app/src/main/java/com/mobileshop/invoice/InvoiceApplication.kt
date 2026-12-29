package com.mobileshop.invoice

import android.app.Application
import android.content.Context
import com.mobileshop.invoice.data.BackupRepository
import com.mobileshop.invoice.data.PreferencesRepository
import com.mobileshop.invoice.database.AppDatabase
import com.mobileshop.invoice.repository.InvoiceRepository
import com.mobileshop.invoice.repository.ShopRepository

class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.getInstance(context)
    val shopRepository: ShopRepository = ShopRepository(database.shopDao())
    val invoiceRepository: InvoiceRepository = InvoiceRepository(database)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(context)
    val backupRepository: BackupRepository = BackupRepository(database, context.contentResolver)
}

class InvoiceApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

val Context.invoiceContainer: AppContainer
    get() = (applicationContext as InvoiceApplication).container
