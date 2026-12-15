package com.example.medibill.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.medibill.data.local.BillWithItems
import com.example.medibill.data.local.DraftHeaderEntity
import com.example.medibill.data.local.DraftLineEntity
import com.example.medibill.data.local.ProductEntity
import com.example.medibill.data.local.ShopSettingsEntity
import com.example.medibill.data.model.DefaultUnits
import com.example.medibill.data.model.DiscountType
import com.example.medibill.data.model.PaymentMethod
import com.example.medibill.data.repository.MediBillRepository
import com.example.medibill.domain.BillTotals
import com.example.medibill.domain.CsvImportResult
import com.example.medibill.domain.MoneyCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NewBillUiState(
    val header: DraftHeaderEntity = DraftHeaderEntity(),
    val lines: List<DraftLineEntity> = emptyList(),
    val totals: BillTotals = MoneyCalculator.calculateTotals(emptyList(), DiscountType.AMOUNT, 0L, null),
    val hasMissingPrices: Boolean = false,
    val canSave: Boolean = false,
    val itemCount: Int = 0,
    val isDraftLoaded: Boolean = false,
    val draftResetToken: Int = 0
)

class MediBillViewModel(
    private val repository: MediBillRepository
) : ViewModel() {

    private val _isSettingsLoaded = MutableStateFlow(false)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    private val _isDraftLoaded = MutableStateFlow(false)
    private val _draftResetToken = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
    }

    val activeProducts: StateFlow<List<ProductEntity>> =
        repository.observeActiveProducts()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allProducts: StateFlow<List<ProductEntity>> =
        repository.observeAllProducts()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBills: StateFlow<List<BillWithItems>> =
        repository.observeAllBills()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<ShopSettingsEntity> =
        repository.observeSettings()
            .onEach { _isSettingsLoaded.value = true }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ShopSettingsEntity())

    val newBillState: StateFlow<NewBillUiState> =
        combine(
            repository.observeDraftHeader().onEach { _isDraftLoaded.value = true },
            repository.observeDraftLines(),
            _isDraftLoaded,
            _draftResetToken
        ) { header, lines, loaded, resetToken ->
            val lineTotals = lines.map { line ->
                MoneyCalculator.computeLineTotalPaisa(
                    quantity = line.quantity,
                    unitPricePaisa = line.unitPricePaisa ?: 0L
                )
            }
            val discountType = runCatching { DiscountType.valueOf(header.discountType) }
                .getOrDefault(DiscountType.AMOUNT)
            val discountVal = when (discountType) {
                DiscountType.AMOUNT -> MoneyCalculator.parseTakaToPaisa(header.discountInput) ?: 0L
                DiscountType.PERCENT -> MoneyCalculator.parsePercentToBasisPoints(header.discountInput) ?: 0L
            }
            val paidInput = if (header.paidInput.isBlank()) {
                null
            } else {
                MoneyCalculator.parseTakaToPaisa(header.paidInput) ?: 0L
            }

            val totals = MoneyCalculator.calculateTotals(
                lineTotalsPaisa = lineTotals,
                discountType = discountType,
                discountValue = discountVal,
                paidInputPaisa = paidInput
            )

            val missingPrices = lines.any { it.unitPricePaisa == null || it.unitPricePaisa <= 0L }
            NewBillUiState(
                header = header,
                lines = lines,
                totals = totals,
                hasMissingPrices = missingPrices,
                canSave = lines.isNotEmpty() && !missingPrices,
                itemCount = lines.sumOf { it.quantity },
                isDraftLoaded = loaded,
                draftResetToken = resetToken
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NewBillUiState())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    fun availableUnits(settings: ShopSettingsEntity): List<String> {
        val custom = settings.customUnitsPipe
            .split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return (DefaultUnits.builtIn + custom).distinct()
    }

    fun observeBill(billId: Long): Flow<BillWithItems?> = repository.observeBill(billId)

    fun addProductToDraft(product: ProductEntity) {
        viewModelScope.launch {
            repository.addProductToDraft(product)
        }
    }

    fun quickAddToDraft(
        name: String,
        strength: String,
        manufacturer: String,
        unit: String,
        priceInput: String,
        saveToProducts: Boolean
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return
        val pricePaisa = MoneyCalculator.parseTakaToPaisa(priceInput)
        viewModelScope.launch {
            repository.quickAddToDraft(
                name = trimmedName,
                strength = strength.trim(),
                manufacturer = manufacturer.trim(),
                unit = unit,
                unitPricePaisa = pricePaisa,
                saveToProducts = saveToProducts
            )
        }
    }

    fun updateDraftLineQuantity(line: DraftLineEntity, newQuantity: Int) {
        val clamped = newQuantity.coerceIn(1, 9999)
        viewModelScope.launch {
            repository.updateDraftLine(line.copy(quantity = clamped))
        }
    }

    fun updateDraftLineUnit(line: DraftLineEntity, newUnit: String) {
        viewModelScope.launch {
            repository.updateDraftLine(line.copy(unit = newUnit))
        }
    }

    fun updateDraftLinePrice(line: DraftLineEntity, priceText: String) {
        val parsed = if (priceText.isBlank()) null else MoneyCalculator.parseTakaToPaisa(priceText)
        viewModelScope.launch {
            repository.updateDraftLine(line.copy(unitPricePaisa = parsed))
        }
    }

    fun removeDraftLine(lineId: Long) {
        viewModelScope.launch {
            repository.deleteDraftLine(lineId)
        }
    }

    fun updateDraftHeader(transform: (DraftHeaderEntity) -> DraftHeaderEntity) {
        val current = newBillState.value.header
        viewModelScope.launch {
            repository.updateDraftHeader(transform(current))
        }
    }

    fun setDiscountType(type: DiscountType) {
        updateDraftHeader { it.copy(discountType = type.name) }
    }

    fun setPaymentMethod(method: PaymentMethod) {
        updateDraftHeader { it.copy(paymentMethod = method.name) }
    }

    fun clearDraft() {
        viewModelScope.launch {
            repository.clearDraft()
            _draftResetToken.value += 1
        }
    }

    fun saveBill(onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            try {
                val billId = repository.saveDraftAsBill()
                _draftResetToken.value += 1
                onSaved(billId)
            } catch (e: Exception) {
                _message.value = e.message ?: "Could not save bill"
            }
        }
    }

    fun saveProduct(
        existing: ProductEntity?,
        name: String,
        strength: String,
        genericName: String,
        manufacturer: String,
        defaultUnit: String,
        priceInput: String,
        notes: String
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return
        val pricePaisa = MoneyCalculator.parseTakaToPaisa(priceInput)
        viewModelScope.launch {
            repository.saveProduct(
                ProductEntity(
                    id = existing?.id ?: 0L,
                    name = trimmedName,
                    strength = strength.trim(),
                    genericName = genericName.trim(),
                    manufacturer = manufacturer.trim(),
                    defaultUnit = defaultUnit,
                    defaultPricePaisa = pricePaisa,
                    notes = notes.trim(),
                    active = existing?.active ?: true,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
            )
        }
    }

    fun setProductActive(productId: Long, active: Boolean) {
        viewModelScope.launch {
            repository.setProductActive(productId, active)
        }
    }

    fun voidBill(billId: Long, reason: String) {
        viewModelScope.launch {
            repository.voidBill(billId, reason)
        }
    }

    fun updateSettings(transform: (ShopSettingsEntity) -> ShopSettingsEntity) {
        val current = settings.value
        viewModelScope.launch {
            repository.updateSettings(transform(current))
        }
    }

    fun addCustomUnit(unitName: String) {
        val clean = unitName.trim().replace("|", "")
        if (clean.isEmpty()) return
        val current = settings.value
        val existing = availableUnits(current)
        if (existing.any { it.equals(clean, ignoreCase = true) }) return
        val updatedPipe = (current.customUnitsPipe.split("|").filter { it.isNotBlank() } + clean)
            .joinToString("|")
        viewModelScope.launch {
            repository.updateSettings(current.copy(customUnitsPipe = updatedPipe))
        }
    }

    fun removeCustomUnit(unitName: String) {
        val current = settings.value
        val updatedPipe = current.customUnitsPipe
            .split("|")
            .filter { it.isNotBlank() && !it.equals(unitName, ignoreCase = true) }
            .joinToString("|")
        viewModelScope.launch {
            repository.updateSettings(current.copy(customUnitsPipe = updatedPipe))
        }
    }

    fun exportCsv(onReady: (String) -> Unit) {
        viewModelScope.launch {
            onReady(repository.exportProductsCsv())
        }
    }

    fun importCsv(csvText: String, onResult: (CsvImportResult) -> Unit) {
        viewModelScope.launch {
            val result = repository.importProductsCsv(csvText)
            onResult(result)
        }
    }

    fun exportBackupJson(onReady: (String) -> Unit) {
        viewModelScope.launch {
            onReady(repository.exportBackupJson())
        }
    }

    fun restoreBackupJson(jsonText: String, onComplete: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = runCatching { repository.restoreBackupJson(jsonText) }
            if (res.isSuccess) {
                _draftResetToken.value += 1
            }
            onComplete(res)
        }
    }

    class Factory(private val repository: MediBillRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MediBillViewModel(repository) as T
        }
    }
}
