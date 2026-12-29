package com.mobileshop.invoice.ui.screens.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mobileshop.invoice.InvoiceApplication
import com.mobileshop.invoice.models.ImeiConflict
import com.mobileshop.invoice.models.Invoice
import com.mobileshop.invoice.models.InvoiceCalculator
import com.mobileshop.invoice.models.InvoiceDraft
import com.mobileshop.invoice.models.InvoiceItem
import com.mobileshop.invoice.models.Money
import com.mobileshop.invoice.models.Validators
import com.mobileshop.invoice.repository.InvoiceRepository
import com.mobileshop.invoice.repository.ShopRepository
import com.mobileshop.invoice.utils.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ItemFormState(
    val editingIndex: Int? = null,
    val brand: String = "",
    val model: String = "",
    val ram: String = "",
    val storage: String = "",
    val color: String = "",
    val imei1: String = "",
    val imei2: String = "",
    val quantity: Int = 1,
    val unitPrice: String = "",
    val discount: String = "",
    val errors: Map<String, String> = emptyMap()
) {
    val isEditing: Boolean get() = editingIndex != null
    val parsedUnitPaise: Long? get() = Money.parseToPaise(unitPrice)
    val parsedDiscountPaise: Long? get() =
        if (discount.isBlank()) 0L else Money.parseToPaise(discount)

    val lineTotalPaise: Long?
        get() {
            val price = parsedUnitPaise ?: return null
            val disc = parsedDiscountPaise ?: return null
            return price * quantity - disc
        }
}

data class InvoiceEditorUiState(
    val loading: Boolean = true,
    val isEdit: Boolean = false,
    val invoiceNumber: String? = null,
    val nextInvoiceNumber: String? = null,
    val shopName: String? = null,
    val shopPrefix: String? = null,
    val shopConfigured: Boolean = false,
    val customerName: String = "",
    val customerMobile: String = "",
    val customerAddress: String = "",
    val invoiceDateMillis: Long = DateUtils.todayMillis(),
    val items: List<InvoiceItem> = emptyList(),
    val paidInput: String = "0",
    val errors: Map<String, String> = emptyMap(),
    val itemForm: ItemFormState? = null,
    val saving: Boolean = false,
    val showImeiDialog: Boolean = false,
    val imeiConflicts: List<ImeiConflict> = emptyList(),
    val message: String? = null,
    val messageIsError: Boolean = false,
    val savedInvoiceId: Long? = null,
    val dirty: Boolean = false,
    val notFound: Boolean = false
) {
    val totals: com.mobileshop.invoice.models.InvoiceTotals
        get() = InvoiceCalculator.totals(items)

    val paidPaise: Long?
        get() = if (paidInput.isBlank()) 0L else Money.parseToPaise(paidInput)

    val balancePaise: Long
        get() = totals.grandTotalPaise - (paidPaise ?: 0L)

    val canSave: Boolean
        get() = !saving && (isEdit || shopConfigured)

    val dateLocked: Boolean get() = isEdit
}

class InvoiceEditorViewModel(
    private val invoiceId: Long,
    private val shopRepository: ShopRepository,
    private val invoiceRepository: InvoiceRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(InvoiceEditorUiState())
    val uiState: StateFlow<InvoiceEditorUiState> = _uiState.asStateFlow()

    private var editingInvoice: Invoice? = null
    private var autoPaid = true

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            try {
                val shop = shopRepository.getProfile()
                if (invoiceId > 0L) {
                    val invoice = invoiceRepository.getInvoice(invoiceId)
                    if (invoice == null) {
                        _uiState.update {
                            it.copy(loading = false, notFound = true, message = "This invoice no longer exists.")
                        }
                        return@launch
                    }
                    editingInvoice = invoice
                    autoPaid = false
                    _uiState.update {
                        it.copy(
                            loading = false,
                            isEdit = true,
                            invoiceNumber = invoice.invoiceNumber,
                            shopName = invoice.shop.name,
                            shopPrefix = invoice.invoicePrefix,
                            shopConfigured = true,
                            customerName = invoice.customerName,
                            customerMobile = invoice.customerMobile,
                            customerAddress = invoice.customerAddress,
                            invoiceDateMillis = invoice.invoiceDateMillis,
                            items = invoice.items,
                            paidInput = Money.toPlainInput(invoice.paidPaise),
                            dirty = false
                        )
                    }
                } else {
                    val next = shop?.let {
                        invoiceRepository.peekNextInvoiceNumber(it.invoicePrefix)
                    }
                    _uiState.update {
                        it.copy(
                            loading = false,
                            shopName = shop?.shopName,
                            shopPrefix = shop?.invoicePrefix,
                            shopConfigured = shop?.isConfigured == true,
                            nextInvoiceNumber = next,
                            invoiceDateMillis = DateUtils.todayMillis(),
                            paidInput = "0"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        message = e.message ?: "Could not load the invoice",
                        messageIsError = true
                    )
                }
            }
        }
    }

    fun onCustomerNameChange(value: String) {
        if (value.length > 80) return
        _uiState.update {
            it.copy(
                customerName = value,
                errors = it.errors - FIELD_CUSTOMER_NAME,
                dirty = true
            )
        }
    }

    fun onCustomerMobileChange(value: String) {
        val filtered = value.filter { it.isDigit() || it == '+' || it == ' ' }.take(14)
        _uiState.update {
            it.copy(
                customerMobile = filtered,
                errors = it.errors - FIELD_CUSTOMER_MOBILE,
                dirty = true
            )
        }
    }

    fun onCustomerAddressChange(value: String) {
        if (value.length > 220) return
        _uiState.update {
            it.copy(
                customerAddress = value,
                errors = it.errors - FIELD_CUSTOMER_ADDRESS,
                dirty = true
            )
        }
    }

    fun onDateChange(millis: Long) {
        if (_uiState.value.isEdit) return
        _uiState.update { it.copy(invoiceDateMillis = millis, dirty = true) }
    }

    fun onPaidChange(value: String) {
        if (!Money.isAcceptableMoneyInput(value)) return
        autoPaid = false
        _uiState.update {
            it.copy(paidInput = value, errors = it.errors - FIELD_PAID, dirty = true)
        }
    }

    fun markFullyPaid() {
        autoPaid = true
        val total = _uiState.value.totals.grandTotalPaise
        _uiState.update {
            it.copy(
                paidInput = Money.toPlainInput(total),
                errors = it.errors - FIELD_PAID,
                dirty = true
            )
        }
    }

    fun markUnpaid() {
        autoPaid = false
        _uiState.update {
            it.copy(paidInput = "0", errors = it.errors - FIELD_PAID, dirty = true)
        }
    }

    fun openAddItem() {
        _uiState.update { it.copy(itemForm = ItemFormState()) }
    }

    fun openEditItem(index: Int) {
        val item = _uiState.value.items.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                itemForm = ItemFormState(
                    editingIndex = index,
                    brand = item.brand,
                    model = item.model,
                    ram = item.ram,
                    storage = item.storage,
                    color = item.color,
                    imei1 = item.imei1,
                    imei2 = item.imei2,
                    quantity = item.quantity,
                    unitPrice = Money.toPlainInput(item.unitPricePaise),
                    discount = if (item.discountPaise > 0) Money.toPlainInput(item.discountPaise) else ""
                )
            )
        }
    }

    fun dismissItemForm() {
        _uiState.update { it.copy(itemForm = null) }
    }

    fun removeItem(index: Int) {
        val items = _uiState.value.items.toMutableList()
        if (index !in items.indices) return
        items.removeAt(index)
        applyItems(items)
    }

    private fun updateItemForm(transform: (ItemFormState) -> ItemFormState) {
        _uiState.update { current ->
            val form = current.itemForm ?: return@update current
            current.copy(itemForm = transform(form))
        }
    }

    fun onItemBrandChange(value: String) {
        if (value.length > 40) return
        updateItemForm { it.copy(brand = value, errors = it.errors - FIELD_BRAND) }
    }

    fun onItemModelChange(value: String) {
        if (value.length > 50) return
        updateItemForm { it.copy(model = value, errors = it.errors - FIELD_MODEL) }
    }

    fun onItemRamChange(value: String) {
        if (value.length > 16) return
        updateItemForm { it.copy(ram = value) }
    }

    fun onItemStorageChange(value: String) {
        if (value.length > 16) return
        updateItemForm { it.copy(storage = value) }
    }

    fun onItemColorChange(value: String) {
        if (value.length > 24) return
        updateItemForm { it.copy(color = value) }
    }

    fun onItemImei1Change(value: String) {
        updateItemForm {
            it.copy(
                imei1 = value.filter { c -> c.isDigit() }.take(15),
                errors = it.errors - FIELD_IMEI1
            )
        }
    }

    fun onItemImei2Change(value: String) {
        updateItemForm {
            it.copy(
                imei2 = value.filter { c -> c.isDigit() }.take(15),
                errors = it.errors - FIELD_IMEI2
            )
        }
    }

    fun onItemQuantityChange(quantity: Int) {
        updateItemForm { it.copy(quantity = quantity.coerceIn(1, Money.MAX_QUANTITY)) }
    }

    fun onItemUnitPriceChange(value: String) {
        if (!Money.isAcceptableMoneyInput(value)) return
        updateItemForm { it.copy(unitPrice = value, errors = it.errors - FIELD_UNIT_PRICE) }
    }

    fun onItemDiscountChange(value: String) {
        if (!Money.isAcceptableMoneyInput(value)) return
        updateItemForm { it.copy(discount = value, errors = it.errors - FIELD_DISCOUNT) }
    }

    fun saveItemForm() {
        val state = _uiState.value
        val form = state.itemForm ?: return
        val errors = mutableMapOf<String, String>()

        if (form.brand.isBlank()) errors[FIELD_BRAND] = "Brand is required"
        if (form.model.isBlank()) errors[FIELD_MODEL] = "Model is required"

        val imei1 = Validators.normalizeImei(form.imei1)
        when {
            imei1.isBlank() -> errors[FIELD_IMEI1] = "IMEI 1 is required"
            imei1.length != 15 -> errors[FIELD_IMEI1] = "IMEI must be exactly 15 digits"
        }
        // IMEI 2 may be typed as only its tail (last 4+ digits differ from IMEI 1).
        val imei2 = Validators.expandImei2(imei1, form.imei2)
        Validators.imei2Error(imei1, form.imei2)?.let { errors[FIELD_IMEI2] = it }
        if (errors[FIELD_IMEI2] == null && imei2.isNotBlank() && imei2.length != 15) {
            errors[FIELD_IMEI2] = "IMEI must be exactly 15 digits"
        }
        if (imei2.isNotBlank() && imei1 == imei2) {
            errors[FIELD_IMEI2] = "IMEI 2 must be different from IMEI 1"
        }

        val unitPaise = Money.parseToPaise(form.unitPrice)
        if (unitPaise == null) {
            errors[FIELD_UNIT_PRICE] = "Enter a valid price"
        } else if (unitPaise <= 0) {
            errors[FIELD_UNIT_PRICE] = "Price must be greater than zero"
        }
        val discountPaise = if (form.discount.isBlank()) 0L else Money.parseToPaise(form.discount)
        if (discountPaise == null) {
            errors[FIELD_DISCOUNT] = "Enter a valid discount"
        } else if (unitPaise != null && discountPaise > unitPaise * form.quantity) {
            errors[FIELD_DISCOUNT] = "Discount cannot exceed the item amount"
        }

        val others = state.items.filterIndexed { index, _ -> index != form.editingIndex }
        val otherImeis = others.flatMap { it.allImeis() }.toSet()
        if (imei1.isNotBlank() && imei1 in otherImeis) {
            errors[FIELD_IMEI1] = "This IMEI is already in this invoice"
        }
        if (imei2.isNotBlank() && imei2 in otherImeis) {
            errors[FIELD_IMEI2] = "This IMEI is already in this invoice"
        }

        if (errors.isNotEmpty()) {
            updateItemForm { it.copy(errors = errors) }
            return
        }

        val item = InvoiceItem(
            id = form.editingIndex?.let { state.items.getOrNull(it)?.id } ?: 0L,
            position = form.editingIndex ?: state.items.size,
            brand = form.brand.trim(),
            model = form.model.trim(),
            ram = form.ram.trim(),
            storage = form.storage.trim(),
            color = form.color.trim(),
            imei1 = imei1,
            imei2 = imei2,
            quantity = form.quantity,
            unitPricePaise = unitPaise!!,
            discountPaise = discountPaise ?: 0L
        )
        val items = state.items.toMutableList()
        if (form.editingIndex != null && form.editingIndex in items.indices) {
            items[form.editingIndex] = item
        } else {
            items.add(item)
        }
        applyItems(items)
        _uiState.update { it.copy(itemForm = null) }
    }

    private fun applyItems(items: List<InvoiceItem>) {
        _uiState.update { current ->
            val totals = InvoiceCalculator.totals(items)
            val paidInput = if (autoPaid) Money.toPlainInput(totals.grandTotalPaise) else current.paidInput
            current.copy(
                items = items,
                paidInput = paidInput,
                errors = current.errors - FIELD_ITEMS,
                dirty = true
            )
        }
    }

    fun dismissImeiDialog() {
        _uiState.update { it.copy(showImeiDialog = false, imeiConflicts = emptyList()) }
    }

    /** Re-reads shop settings when returning from setup so a new invoice can be saved. */
    fun refreshShopIfNeeded() {
        val state = _uiState.value
        if (state.isEdit || state.loading || state.shopConfigured) return
        viewModelScope.launch {
            try {
                val shop = shopRepository.getProfile() ?: return@launch
                if (!shop.isConfigured) return@launch
                val next = invoiceRepository.peekNextInvoiceNumber(shop.invoicePrefix)
                _uiState.update {
                    it.copy(
                        shopConfigured = true,
                        shopName = shop.shopName,
                        shopPrefix = shop.invoicePrefix,
                        nextInvoiceNumber = next
                    )
                }
            } catch (_: Exception) {
                // The save action will surface a clear error if setup is still incomplete.
            }
        }
    }

    fun save(confirmDuplicateImeis: Boolean = false) {
        val state = _uiState.value
        if (state.saving) return

        val errors = mutableMapOf<String, String>()
        if (state.customerName.isBlank()) errors[FIELD_CUSTOMER_NAME] = "Customer name is required"
        Validators.mobileError(state.customerMobile)?.let { errors[FIELD_CUSTOMER_MOBILE] = it }
        if (state.items.isEmpty()) errors[FIELD_ITEMS] = "Add at least one product"

        val paidPaise = if (state.paidInput.isBlank()) 0L else Money.parseToPaise(state.paidInput)
        when {
            paidPaise == null -> errors[FIELD_PAID] = "Enter a valid amount"
            paidPaise < 0 -> errors[FIELD_PAID] = "Amount cannot be negative"
            paidPaise > state.totals.grandTotalPaise ->
                errors[FIELD_PAID] = "Amount paid cannot exceed the grand total"
        }

        if (errors.isNotEmpty() || paidPaise == null) {
            _uiState.update {
                it.copy(
                    errors = errors,
                    message = "Check the highlighted fields and try again.",
                    messageIsError = true
                )
            }
            return
        }

        _uiState.update { it.copy(saving = true, errors = emptyMap(), message = null) }
        viewModelScope.launch {
            try {
                val allImeis = state.items.flatMap { it.allImeis() }
                val conflicts = withContext(Dispatchers.IO) {
                    invoiceRepository.findImeiConflicts(allImeis, editingInvoice?.id)
                }
                if (conflicts.isNotEmpty() && !confirmDuplicateImeis) {
                    _uiState.update {
                        it.copy(
                            saving = false,
                            showImeiDialog = true,
                            imeiConflicts = conflicts
                        )
                    }
                    return@launch
                }

                val draft = InvoiceDraft(
                    customerName = state.customerName.trim(),
                    customerMobile = Validators.normalizePhone(state.customerMobile),
                    customerAddress = state.customerAddress.trim(),
                    invoiceDateMillis = state.invoiceDateMillis,
                    items = state.items,
                    paidPaise = paidPaise
                )
                val saved = withContext(Dispatchers.IO) {
                    val existing = editingInvoice
                    if (existing != null) {
                        invoiceRepository.updateInvoice(existing.id, draft)
                    } else {
                        val shop = shopRepository.getProfile()
                            ?: error("Set up your shop details before creating an invoice.")
                        invoiceRepository.createInvoice(draft, shop)
                    }
                }
                _uiState.update {
                    it.copy(
                        saving = false,
                        showImeiDialog = false,
                        imeiConflicts = emptyList(),
                        savedInvoiceId = saved.id,
                        invoiceNumber = saved.invoiceNumber,
                        dirty = false,
                        message = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        saving = false,
                        message = e.message ?: "Could not save the invoice",
                        messageIsError = true
                    )
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    companion object {
        const val FIELD_CUSTOMER_NAME = "customerName"
        const val FIELD_CUSTOMER_MOBILE = "customerMobile"
        const val FIELD_CUSTOMER_ADDRESS = "customerAddress"
        const val FIELD_ITEMS = "items"
        const val FIELD_PAID = "paid"
        const val FIELD_BRAND = "brand"
        const val FIELD_MODEL = "model"
        const val FIELD_IMEI1 = "imei1"
        const val FIELD_IMEI2 = "imei2"
        const val FIELD_UNIT_PRICE = "unitPrice"
        const val FIELD_DISCOUNT = "discount"

        fun factory(app: InvoiceApplication, invoiceId: Long): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    InvoiceEditorViewModel(
                        invoiceId = invoiceId,
                        shopRepository = app.container.shopRepository,
                        invoiceRepository = app.container.invoiceRepository
                    )
                }
            }
    }
}
