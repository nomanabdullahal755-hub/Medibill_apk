package com.example.medibill.data.repository

import androidx.room.withTransaction
import com.example.medibill.data.local.BillEntity
import com.example.medibill.data.local.BillItemEntity
import com.example.medibill.data.local.BillWithItems
import com.example.medibill.data.local.DraftHeaderEntity
import com.example.medibill.data.local.DraftLineEntity
import com.example.medibill.data.local.MediBillDatabase
import com.example.medibill.data.local.ProductEntity
import com.example.medibill.data.local.ShopSettingsEntity
import com.example.medibill.data.model.DiscountType
import com.example.medibill.data.model.PaymentMethod
import com.example.medibill.domain.BackupCodec
import com.example.medibill.domain.CsvImportResult
import com.example.medibill.domain.CsvProductCodec
import com.example.medibill.domain.MoneyCalculator
import com.example.medibill.domain.ReceiptNumberGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MediBillRepository(
    private val database: MediBillDatabase
) {
    private val productDao = database.productDao()
    private val billDao = database.billDao()
    private val draftDao = database.draftDao()
    private val settingsDao = database.settingsDao()

    fun observeActiveProducts(): Flow<List<ProductEntity>> = productDao.observeActiveProducts()

    fun observeAllProducts(): Flow<List<ProductEntity>> = productDao.observeAllProducts()

    fun observeAllBills(): Flow<List<BillWithItems>> = billDao.observeAllBillsWithItems()

    fun observeBill(billId: Long): Flow<BillWithItems?> = billDao.observeBillWithItems(billId)

    fun observeDraftHeader(): Flow<DraftHeaderEntity> =
        draftDao.observeDraftHeader().map { it ?: DraftHeaderEntity() }

    fun observeDraftLines(): Flow<List<DraftLineEntity>> = draftDao.observeDraftLines()

    fun observeSettings(): Flow<ShopSettingsEntity> =
        settingsDao.observeSettings().map { it ?: ShopSettingsEntity() }

    suspend fun ensureInitialized() {
        if (settingsDao.getSettingsOnce() == null) {
            settingsDao.upsertSettings(ShopSettingsEntity())
        }
        if (draftDao.getDraftHeaderOnce() == null) {
            draftDao.upsertDraftHeader(DraftHeaderEntity())
        }
    }

    suspend fun saveProduct(product: ProductEntity): Long {
        return if (product.id == 0L) {
            productDao.insert(product)
        } else {
            productDao.update(product)
            product.id
        }
    }

    suspend fun setProductActive(productId: Long, active: Boolean) {
        productDao.setActive(productId, active)
    }

    suspend fun addProductToDraft(product: ProductEntity) {
        draftDao.insertDraftLine(
            DraftLineEntity(
                productId = product.id,
                name = product.name,
                strength = product.strength,
                genericName = product.genericName,
                manufacturer = product.manufacturer,
                defaultUnit = product.defaultUnit,
                unit = product.defaultUnit,
                quantity = 1,
                unitPricePaisa = product.defaultPricePaisa
            )
        )
    }

    suspend fun quickAddToDraft(
        name: String,
        strength: String,
        manufacturer: String,
        unit: String,
        unitPricePaisa: Long?,
        saveToProducts: Boolean
    ) {
        database.withTransaction {
            val savedProductId = if (saveToProducts) {
                productDao.insert(
                    ProductEntity(
                        name = name.trim(),
                        strength = strength.trim(),
                        manufacturer = manufacturer.trim(),
                        defaultUnit = unit,
                        defaultPricePaisa = unitPricePaisa,
                        active = true
                    )
                )
            } else {
                null
            }
            draftDao.insertDraftLine(
                DraftLineEntity(
                    productId = savedProductId,
                    name = name.trim(),
                    strength = strength.trim(),
                    genericName = "",
                    manufacturer = manufacturer.trim(),
                    defaultUnit = unit,
                    unit = unit,
                    quantity = 1,
                    unitPricePaisa = unitPricePaisa
                )
            )
        }
    }

    suspend fun updateDraftLine(line: DraftLineEntity) {
        draftDao.updateDraftLine(line)
    }

    suspend fun deleteDraftLine(lineId: Long) {
        draftDao.deleteDraftLine(lineId)
    }

    suspend fun updateDraftHeader(header: DraftHeaderEntity) {
        draftDao.upsertDraftHeader(header)
    }

    suspend fun clearDraft() {
        database.withTransaction {
            draftDao.clearDraftLines()
            draftDao.upsertDraftHeader(DraftHeaderEntity())
        }
    }

    suspend fun saveDraftAsBill(): Long {
        return database.withTransaction {
            val header = draftDao.getDraftHeaderOnce() ?: DraftHeaderEntity()
            val lines = draftDao.getDraftLinesOnce()
            require(lines.isNotEmpty()) { "Bill has no items" }
            require(lines.none { it.unitPricePaisa == null || it.unitPricePaisa <= 0L }) {
                "All items must have a price"
            }

            val lineTotals = lines.map { line ->
                MoneyCalculator.computeLineTotalPaisa(
                    quantity = line.quantity,
                    unitPricePaisa = line.unitPricePaisa ?: 0L
                )
            }

            val discountType = runCatching { DiscountType.valueOf(header.discountType) }
                .getOrDefault(DiscountType.AMOUNT)
            val discountValue = when (discountType) {
                DiscountType.AMOUNT -> MoneyCalculator.parseTakaToPaisa(header.discountInput) ?: 0L
                DiscountType.PERCENT -> MoneyCalculator.parsePercentToBasisPoints(header.discountInput) ?: 0L
            }
            val paidInputPaisa = if (header.paidInput.isBlank()) {
                null
            } else {
                MoneyCalculator.parseTakaToPaisa(header.paidInput) ?: 0L
            }

            val totals = MoneyCalculator.calculateTotals(
                lineTotalsPaisa = lineTotals,
                discountType = discountType,
                discountValue = discountValue,
                paidInputPaisa = paidInputPaisa
            )

            val now = System.currentTimeMillis()
            val datePrefix = ReceiptNumberGenerator.formatDatePrefix(now)
            val existingToday = billDao.getReceiptNumbersForPrefix(datePrefix)
            val receiptNo = ReceiptNumberGenerator.nextReceiptNumber(datePrefix, existingToday)

            val paymentMethod = runCatching { PaymentMethod.valueOf(header.paymentMethod) }
                .getOrDefault(PaymentMethod.CASH)

            val billId = billDao.insertBill(
                BillEntity(
                    receiptNo = receiptNo,
                    createdAt = now,
                    customerName = header.customerName.trim(),
                    customerPhone = header.customerPhone.trim(),
                    paymentMethod = paymentMethod.name,
                    subtotalPaisa = totals.subtotalPaisa,
                    discountType = discountType.name,
                    discountValue = discountValue,
                    discountPaisa = totals.discountPaisa,
                    totalPaisa = totals.totalPaisa,
                    paidPaisa = totals.paidPaisa,
                    duePaisa = totals.duePaisa,
                    changePaisa = totals.changePaisa,
                    note = header.note.trim(),
                    voided = false,
                    voidReason = ""
                )
            )

            val billItems = lines.mapIndexed { idx, line ->
                val price = line.unitPricePaisa ?: 0L
                BillItemEntity(
                    billId = billId,
                    productId = line.productId,
                    name = line.name,
                    strength = line.strength,
                    genericName = line.genericName,
                    manufacturer = line.manufacturer,
                    unit = line.unit,
                    quantity = line.quantity,
                    unitPricePaisa = price,
                    lineTotalPaisa = lineTotals[idx]
                )
            }
            billDao.insertBillItems(billItems)

            draftDao.clearDraftLines()
            draftDao.upsertDraftHeader(DraftHeaderEntity())

            billId
        }
    }

    suspend fun voidBill(billId: Long, reason: String) {
        billDao.voidBill(billId, reason.trim())
    }

    suspend fun updateSettings(settings: ShopSettingsEntity) {
        settingsDao.upsertSettings(settings)
    }

    suspend fun exportProductsCsv(): String {
        val products = productDao.getAllProductsOnce().filter { it.active }
        return CsvProductCodec.exportProductsToCsv(products)
    }

    suspend fun importProductsCsv(csvText: String): CsvImportResult {
        val result = CsvProductCodec.parseProductsCsv(csvText)
        database.withTransaction {
            for (row in result.imported) {
                val existing = productDao.findByNameAndStrength(row.name, row.strength)
                if (existing != null) {
                    productDao.update(
                        existing.copy(
                            genericName = row.genericName.ifEmpty { existing.genericName },
                            manufacturer = row.manufacturer.ifEmpty { existing.manufacturer },
                            defaultUnit = row.defaultUnit,
                            defaultPricePaisa = row.defaultPricePaisa ?: existing.defaultPricePaisa,
                            active = true
                        )
                    )
                } else {
                    productDao.insert(
                        ProductEntity(
                            name = row.name,
                            strength = row.strength,
                            genericName = row.genericName,
                            manufacturer = row.manufacturer,
                            defaultUnit = row.defaultUnit,
                            defaultPricePaisa = row.defaultPricePaisa,
                            active = true
                        )
                    )
                }
            }
        }
        return result
    }

    suspend fun exportBackupJson(): String {
        val now = System.currentTimeMillis()
        val settings = (settingsDao.getSettingsOnce() ?: ShopSettingsEntity()).copy(lastBackupAt = now)
        settingsDao.upsertSettings(settings)
        val products = productDao.getAllProductsOnce()
        val bills = billDao.getAllBillsOnce()
        val items = billDao.getAllBillItemsOnce()
        return BackupCodec.encode(
            settings = settings,
            products = products,
            bills = bills,
            billItems = items,
            exportedAt = now
        )
    }

    suspend fun restoreBackupJson(jsonText: String) {
        val payload = BackupCodec.decode(jsonText)
        database.withTransaction {
            billDao.deleteAllBillItems()
            billDao.deleteAllBills()
            productDao.deleteAll()
            draftDao.clearDraftLines()
            draftDao.upsertDraftHeader(DraftHeaderEntity())

            settingsDao.upsertSettings(payload.settings)
            if (payload.products.isNotEmpty()) {
                productDao.insertAll(payload.products)
            }
            if (payload.bills.isNotEmpty()) {
                billDao.insertBillsBulk(payload.bills)
            }
            if (payload.billItems.isNotEmpty()) {
                billDao.insertBillItemsBulk(payload.billItems)
            }
        }
    }
}
