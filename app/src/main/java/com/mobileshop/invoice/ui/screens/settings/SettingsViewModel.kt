package com.mobileshop.invoice.ui.screens.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mobileshop.invoice.InvoiceApplication
import com.mobileshop.invoice.data.BackupPayload
import com.mobileshop.invoice.data.BackupPreview
import com.mobileshop.invoice.data.BackupRepository
import com.mobileshop.invoice.data.PreferencesRepository
import com.mobileshop.invoice.data.RestoreMode
import com.mobileshop.invoice.models.InvoiceLayout
import com.mobileshop.invoice.models.ShopProfile
import com.mobileshop.invoice.models.UpiPayment
import com.mobileshop.invoice.models.Validators
import com.mobileshop.invoice.repository.InvoiceRepository
import com.mobileshop.invoice.repository.ShopRepository
import com.mobileshop.invoice.utils.DateUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val loading: Boolean = true,
    val isExistingShop: Boolean = false,
    val shopName: String = "",
    val address: String = "",
    val mobile: String = "",
    val altMobile: String = "",
    val invoicePrefix: String = ShopProfile.DEFAULT_PREFIX,
    val signatureName: String = "",
    val terms: String = ShopProfile.DEFAULT_TERMS,
    val upiId: String = "",
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val nextInvoiceNumber: String? = null,
    val defaultLayout: InvoiceLayout = InvoiceLayout.A4_TWO_UP,
    val lastBackupAtMillis: Long? = null,
    val backupBusy: Boolean = false,
    val restorePreview: BackupPreview? = null,
    val showRestoreDialog: Boolean = false,
    val restoreMode: RestoreMode = RestoreMode.MERGE,
    val message: String? = null,
    val messageIsError: Boolean = false,
    val messageId: Long = 0L
)

class SettingsViewModel(
    private val shopRepository: ShopRepository,
    private val invoiceRepository: InvoiceRepository,
    private val preferencesRepository: PreferencesRepository,
    private val backupRepository: BackupRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var pendingRestore: BackupPayload? = null
    private var previewJob: Job? = null
    private var initialized = false

    val suggestedBackupName: String
        get() = backupRepository.suggestedBackupFileName()

    init {
        viewModelScope.launch {
            val profile = shopRepository.getProfile()
            applyProfile(profile)
            _uiState.update { it.copy(loading = false, isExistingShop = profile != null) }
            refreshNextInvoiceNumber(_uiState.value.invoicePrefix)
        }
        viewModelScope.launch {
            preferencesRepository.defaultLayout.collect { layout ->
                _uiState.update { it.copy(defaultLayout = layout) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.lastBackupAtMillis.collect { millis ->
                _uiState.update { it.copy(lastBackupAtMillis = millis) }
            }
        }
    }

    private fun applyProfile(profile: ShopProfile?) {
        _uiState.update { current ->
            if (profile == null) {
                current.copy(
                    shopName = "",
                    address = "",
                    mobile = "",
                    altMobile = "",
                    invoicePrefix = ShopProfile.DEFAULT_PREFIX,
                    signatureName = "",
                    terms = ShopProfile.DEFAULT_TERMS,
                    upiId = ""
                )
            } else {
                current.copy(
                    shopName = profile.shopName,
                    address = profile.address,
                    mobile = profile.mobile,
                    altMobile = profile.altMobile,
                    invoicePrefix = profile.invoicePrefix,
                    signatureName = profile.signatureName,
                    terms = profile.terms,
                    upiId = profile.upiId
                )
            }
        }
        initialized = true
    }

    fun onShopNameChange(value: String) {
        if (value.length <= 80) {
            _uiState.update { it.copy(shopName = value, errors = it.errors - FIELD_SHOP_NAME) }
        }
    }

    fun onAddressChange(value: String) {
        if (value.length <= 220) {
            _uiState.update { it.copy(address = value, errors = it.errors - FIELD_ADDRESS) }
        }
    }

    fun onMobileChange(value: String) {
        val filtered = value.filter { it.isDigit() || it == '+' || it == ' ' }.take(14)
        _uiState.update { it.copy(mobile = filtered, errors = it.errors - FIELD_MOBILE) }
    }

    fun onAltMobileChange(value: String) {
        val filtered = value.filter { it.isDigit() || it == '+' || it == ' ' }.take(14)
        _uiState.update { it.copy(altMobile = filtered, errors = it.errors - FIELD_ALT_MOBILE) }
    }

    fun onPrefixChange(value: String) {
        val filtered = value.uppercase().filter { it.isLetterOrDigit() || it == '/' || it == '-' || it == '_' }.take(10)
        _uiState.update { it.copy(invoicePrefix = filtered, errors = it.errors - FIELD_PREFIX) }
        refreshNextInvoiceNumber(filtered)
    }

    fun onSignatureNameChange(value: String) {
        if (value.length <= 60) {
            _uiState.update { it.copy(signatureName = value) }
        }
    }

    fun onUpiIdChange(value: String) {
        if (value.length <= 120) {
            _uiState.update { it.copy(upiId = value, errors = it.errors - FIELD_UPI) }
        }
    }

    /** Applies a QR scan result. Returns true when a valid UPI ID was set. */
    fun onUpiQrScanned(raw: String): Boolean {
        val upiId = UpiPayment.extractUpiId(raw)
        if (upiId == null) {
            _uiState.update {
                it.copy(
                    errors = it.errors + (FIELD_UPI to "This QR code does not contain a UPI ID. Scan a UPI payment QR or enter the ID manually."),
                    message = null
                )
            }
            return false
        }
        _uiState.update {
            it.copy(
                upiId = upiId,
                errors = it.errors - FIELD_UPI,
                message = "UPI ID set from QR code: $upiId. Tap Save shop settings to keep it.",
                messageIsError = false,
                messageId = System.currentTimeMillis()
            )
        }
        return true
    }

    fun onUpiQrScanFailed(reason: String? = null) {
        _uiState.update {
            it.copy(
                errors = it.errors + (
                    FIELD_UPI to (reason ?: "Could not read a QR code. Keep the QR clearly in frame and try again.")
                ),
                message = null
            )
        }
    }

    fun onTermsChange(value: String) {
        if (value.length <= 700) {
            _uiState.update { it.copy(terms = value, errors = it.errors - FIELD_TERMS) }
        }
    }

    fun setDefaultLayout(layout: InvoiceLayout) {
        _uiState.update { it.copy(defaultLayout = layout) }
        viewModelScope.launch {
            preferencesRepository.setDefaultLayout(layout)
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.saving) return
        val errors = buildMap {
            if (state.shopName.isBlank()) put(FIELD_SHOP_NAME, "Shop name is required")
            else if (state.shopName.trim().length < 2) put(FIELD_SHOP_NAME, "Enter the shop name")
            if (state.mobile.isNotBlank() && !Validators.isValidMobile(state.mobile)) {
                put(FIELD_MOBILE, "Enter a valid 10-digit mobile number")
            }
            if (state.altMobile.isNotBlank() && !Validators.isValidMobile(state.altMobile)) {
                put(FIELD_ALT_MOBILE, "Enter a valid 10-digit mobile number")
            }
            Validators.prefixError(state.invoicePrefix)?.let { put(FIELD_PREFIX, it) }
            UpiPayment.error(state.upiId)?.let { put(FIELD_UPI, it) }
        }
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(errors = errors) }
            return
        }
        _uiState.update { it.copy(saving = true, errors = emptyMap()) }
        viewModelScope.launch {
            try {
                val saved = shopRepository.saveProfile(
                    ShopProfile(
                        shopName = state.shopName,
                        address = state.address,
                        mobile = state.mobile,
                        altMobile = state.altMobile,
                        invoicePrefix = state.invoicePrefix,
                        signatureName = state.signatureName,
                        terms = state.terms,
                        upiId = UpiPayment.normalize(state.upiId)
                    )
                )
                val next = invoiceRepository.peekNextInvoiceNumber(saved.invoicePrefix)
                _uiState.update {
                    it.copy(
                        saving = false,
                        isExistingShop = true,
                        invoicePrefix = saved.invoicePrefix,
                        mobile = saved.mobile,
                        altMobile = saved.altMobile,
                        upiId = saved.upiId,
                        nextInvoiceNumber = next,
                        message = "Shop settings saved. New invoices will use these details.",
                        messageIsError = false,
                        messageId = System.currentTimeMillis()
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        saving = false,
                        message = e.message ?: "Could not save shop settings",
                        messageIsError = true,
                        messageId = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    fun exportBackup(uri: Uri) {
        if (_uiState.value.backupBusy) return
        _uiState.update { it.copy(backupBusy = true) }
        viewModelScope.launch {
            val result = backupRepository.exportTo(uri)
            if (result.isSuccess) {
                val now = System.currentTimeMillis()
                preferencesRepository.setLastBackupAt(now)
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        lastBackupAtMillis = now,
                        message = "Backup saved. Keep the file somewhere safe.",
                        messageIsError = false,
                        messageId = System.currentTimeMillis()
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        message = result.exceptionOrNull()?.message ?: "Could not create backup",
                        messageIsError = true,
                        messageId = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    fun previewRestore(uri: Uri) {
        if (_uiState.value.backupBusy) return
        _uiState.update { it.copy(backupBusy = true) }
        viewModelScope.launch {
            val result = backupRepository.readBackup(uri)
            result.onSuccess { payload ->
                pendingRestore = payload
                val preview = backupRepository.preview(payload)
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        restorePreview = preview,
                        showRestoreDialog = true,
                        restoreMode = RestoreMode.MERGE
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        message = error.message ?: "This backup could not be read",
                        messageIsError = true,
                        messageId = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    fun setRestoreMode(mode: RestoreMode) {
        _uiState.update { it.copy(restoreMode = mode) }
    }

    fun dismissRestore() {
        pendingRestore = null
        _uiState.update { it.copy(showRestoreDialog = false, restorePreview = null) }
    }

    fun confirmRestore() {
        val payload = pendingRestore ?: return
        val mode = _uiState.value.restoreMode
        if (_uiState.value.backupBusy) return
        _uiState.update { it.copy(backupBusy = true) }
        viewModelScope.launch {
            try {
                val result = backupRepository.restore(payload, mode)
                pendingRestore = null
                val profile = shopRepository.getProfile()
                applyProfile(profile)
                refreshNextInvoiceNumber(profile?.invoicePrefix ?: ShopProfile.DEFAULT_PREFIX)
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        showRestoreDialog = false,
                        restorePreview = null,
                        isExistingShop = profile != null,
                        message = if (result.mode == RestoreMode.REPLACE) {
                            "Backup restored. ${result.addedInvoices} invoice${if (result.addedInvoices == 1) "" else "s"} replaced your local data."
                        } else {
                            "Restore complete. ${result.addedInvoices} added, ${result.skippedInvoices} already existed."
                        },
                        messageIsError = false,
                        messageId = System.currentTimeMillis()
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        backupBusy = false,
                        message = e.message ?: "Restore failed. Your existing data was not replaced.",
                        messageIsError = true,
                        messageId = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun refreshNextInvoiceNumber(prefix: String) {
        previewJob?.cancel()
        if (Validators.prefixError(prefix) != null) {
            _uiState.update { it.copy(nextInvoiceNumber = null) }
            return
        }
        previewJob = viewModelScope.launch {
            delay(220)
            try {
                val next = invoiceRepository.peekNextInvoiceNumber(prefix)
                _uiState.update { it.copy(nextInvoiceNumber = next) }
            } catch (_: Exception) {
                _uiState.update { it.copy(nextInvoiceNumber = null) }
            }
        }
    }

    companion object {
        const val FIELD_SHOP_NAME = "shopName"
        const val FIELD_ADDRESS = "address"
        const val FIELD_MOBILE = "mobile"
        const val FIELD_ALT_MOBILE = "altMobile"
        const val FIELD_PREFIX = "prefix"
        const val FIELD_TERMS = "terms"
        const val FIELD_UPI = "upiId"

        fun factory(app: InvoiceApplication): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    shopRepository = app.container.shopRepository,
                    invoiceRepository = app.container.invoiceRepository,
                    preferencesRepository = app.container.preferencesRepository,
                    backupRepository = app.container.backupRepository
                )
            }
        }
    }
}
