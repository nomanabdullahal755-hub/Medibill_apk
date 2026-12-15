package com.example.medibill.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE active = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY active DESC, name COLLATE NOCASE ASC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY id ASC")
    suspend fun getAllProductsOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductEntity?

    @Query(
        "SELECT * FROM products WHERE LOWER(name) = LOWER(:name) " +
            "AND LOWER(strength) = LOWER(:strength) LIMIT 1"
    )
    suspend fun findByNameAndStrength(name: String, strength: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(product: ProductEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(products: List<ProductEntity>)

    @Update
    suspend fun update(product: ProductEntity)

    @Query("UPDATE products SET active = :active WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean)

    @Query("DELETE FROM products")
    suspend fun deleteAll()
}

@Dao
interface BillDao {
    @Transaction
    @Query("SELECT * FROM bills ORDER BY createdAt DESC, id DESC")
    fun observeAllBillsWithItems(): Flow<List<BillWithItems>>

    @Transaction
    @Query("SELECT * FROM bills WHERE id = :billId LIMIT 1")
    fun observeBillWithItems(billId: Long): Flow<BillWithItems?>

    @Transaction
    @Query("SELECT * FROM bills WHERE id = :billId LIMIT 1")
    suspend fun getBillWithItemsOnce(billId: Long): BillWithItems?

    @Query("SELECT * FROM bills ORDER BY id ASC")
    suspend fun getAllBillsOnce(): List<BillEntity>

    @Query("SELECT * FROM bill_items ORDER BY id ASC")
    suspend fun getAllBillItemsOnce(): List<BillItemEntity>

    @Query("SELECT receiptNo FROM bills WHERE receiptNo LIKE :prefix || '-%'")
    suspend fun getReceiptNumbersForPrefix(prefix: String): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBill(bill: BillEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBillItems(items: List<BillItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBillsBulk(bills: List<BillEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBillItemsBulk(items: List<BillItemEntity>)

    @Query("UPDATE bills SET voided = 1, voidReason = :reason WHERE id = :billId")
    suspend fun voidBill(billId: Long, reason: String)

    @Query("DELETE FROM bill_items")
    suspend fun deleteAllBillItems()

    @Query("DELETE FROM bills")
    suspend fun deleteAllBills()
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM draft_header WHERE id = 1 LIMIT 1")
    fun observeDraftHeader(): Flow<DraftHeaderEntity?>

    @Query("SELECT * FROM draft_lines ORDER BY id ASC")
    fun observeDraftLines(): Flow<List<DraftLineEntity>>

    @Query("SELECT * FROM draft_header WHERE id = 1 LIMIT 1")
    suspend fun getDraftHeaderOnce(): DraftHeaderEntity?

    @Query("SELECT * FROM draft_lines ORDER BY id ASC")
    suspend fun getDraftLinesOnce(): List<DraftLineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraftHeader(header: DraftHeaderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraftLine(line: DraftLineEntity): Long

    @Update
    suspend fun updateDraftLine(line: DraftLineEntity)

    @Query("DELETE FROM draft_lines WHERE id = :lineId")
    suspend fun deleteDraftLine(lineId: Long)

    @Query("DELETE FROM draft_lines")
    suspend fun clearDraftLines()

    @Query("DELETE FROM draft_header")
    suspend fun clearDraftHeader()
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM shop_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<ShopSettingsEntity?>

    @Query("SELECT * FROM shop_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettingsOnce(): ShopSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: ShopSettingsEntity)
}
