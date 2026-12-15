package com.example.medibill.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.medibill.data.model.DiscountType
import com.example.medibill.data.model.PaymentMethod

@Entity(
    tableName = "products",
    indices = [Index("name"), Index("genericName"), Index("active")]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val strength: String = "",
    val genericName: String = "",
    val manufacturer: String = "",
    val defaultUnit: String = "Strip",
    val defaultPricePaisa: Long? = null,
    val notes: String = "",
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bills",
    indices = [Index(value = ["receiptNo"], unique = true), Index("createdAt")]
)
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val receiptNo: String,
    val createdAt: Long,
    val customerName: String = "",
    val customerPhone: String = "",
    val paymentMethod: String = PaymentMethod.CASH.name,
    val subtotalPaisa: Long,
    val discountType: String = DiscountType.AMOUNT.name,
    val discountValue: Long = 0L,
    val discountPaisa: Long = 0L,
    val totalPaisa: Long,
    val paidPaisa: Long,
    val duePaisa: Long,
    val changePaisa: Long,
    val note: String = "",
    val voided: Boolean = false,
    val voidReason: String = ""
)

@Entity(
    tableName = "bill_items",
    foreignKeys = [
        ForeignKey(
            entity = BillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("billId"), Index("productId")]
)
data class BillItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val billId: Long,
    val productId: Long? = null,
    val name: String,
    val strength: String = "",
    val genericName: String = "",
    val manufacturer: String = "",
    val unit: String,
    val quantity: Int,
    val unitPricePaisa: Long,
    val lineTotalPaisa: Long
)

data class BillWithItems(
    @Embedded val bill: BillEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "billId"
    )
    val items: List<BillItemEntity>
)

@Entity(tableName = "shop_settings")
data class ShopSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val shopName: String = "Amar Pharmacy",
    val shopAddress: String = "",
    val shopPhone: String = "",
    val footerNote: String = "Thank you for your visit",
    val language: String = "en",
    val posPaperWidthMm: Int = 58,
    val posTextMode: Boolean = false,
    val savedPrinterName: String = "",
    val savedPrinterMac: String = "",
    val appLockEnabled: Boolean = false,
    val customUnitsPipe: String = "",
    val lastBackupAt: Long? = null
)

@Entity(tableName = "draft_header")
data class DraftHeaderEntity(
    @PrimaryKey val id: Int = 1,
    val customerName: String = "",
    val customerPhone: String = "",
    val paymentMethod: String = PaymentMethod.CASH.name,
    val discountType: String = DiscountType.AMOUNT.name,
    val discountInput: String = "",
    val paidInput: String = "",
    val note: String = ""
)

@Entity(tableName = "draft_lines")
data class DraftLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val productId: Long? = null,
    val name: String,
    val strength: String = "",
    val genericName: String = "",
    val manufacturer: String = "",
    val defaultUnit: String = "Strip",
    val unit: String,
    val quantity: Int = 1,
    val unitPricePaisa: Long? = null
)
