package com.mobileshop.invoice.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mobileshop.invoice.models.InvoiceLayout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.preferencesDataStore by preferencesDataStore(name = "shop_invoice_preferences")

class PreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.preferencesDataStore

    val defaultLayout: Flow<InvoiceLayout> = dataStore.data.map { prefs ->
        InvoiceLayout.fromKey(prefs[KEY_DEFAULT_LAYOUT])
    }

    val lastBackupAtMillis: Flow<Long?> = dataStore.data.map { prefs ->
        prefs[KEY_LAST_BACKUP_AT]
    }

    suspend fun setDefaultLayout(layout: InvoiceLayout) {
        dataStore.edit { it[KEY_DEFAULT_LAYOUT] = layout.key }
    }

    suspend fun setLastBackupAt(millis: Long) {
        dataStore.edit { it[KEY_LAST_BACKUP_AT] = millis }
    }

    private companion object {
        val KEY_DEFAULT_LAYOUT = stringPreferencesKey("default_print_layout")
        val KEY_LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
    }
}
