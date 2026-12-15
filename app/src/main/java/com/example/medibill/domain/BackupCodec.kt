package com.example.medibill.domain

import com.example.medibill.data.local.BillEntity
import com.example.medibill.data.local.BillItemEntity
import com.example.medibill.data.local.ProductEntity
import com.example.medibill.data.local.ShopSettingsEntity
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val settings: ShopSettingsEntity,
    val products: List<ProductEntity>,
    val bills: List<BillEntity>,
    val billItems: List<BillItemEntity>
)

object BackupCodec {
    private const val SCHEMA_VERSION = 1

    fun encode(
        settings: ShopSettingsEntity,
        products: List<ProductEntity>,
        bills: List<BillEntity>,
        billItems: List<BillItemEntity>,
        exportedAt: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("exportedAt", exportedAt)

        root.put(
            "settings",
            JSONObject().apply {
                put("shopName", settings.shopName)
                put("shopAddress", settings.shopAddress)
                put("shopPhone", settings.shopPhone)
                put("footerNote", settings.footerNote)
                put("language", settings.language)
                put("posPaperWidthMm", settings.posPaperWidthMm)
                put("posTextMode", settings.posTextMode)
                put("savedPrinterName", settings.savedPrinterName)
                put("savedPrinterMac", settings.savedPrinterMac)
                put("appLockEnabled", settings.appLockEnabled)
                put("customUnitsPipe", settings.customUnitsPipe)
                put("lastBackupAt", settings.lastBackupAt ?: JSONObject.NULL)
            }
        )

        val productsArr = JSONArray()
        for (p in products) {
            productsArr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("strength", p.strength)
                    put("genericName", p.genericName)
                    put("manufacturer", p.manufacturer)
                    put("defaultUnit", p.defaultUnit)
                    put("defaultPricePaisa", p.defaultPricePaisa ?: JSONObject.NULL)
                    put("notes", p.notes)
                    put("active", p.active)
                    put("createdAt", p.createdAt)
                }
            )
        }
        root.put("products", productsArr)

        val billsArr = JSONArray()
        for (b in bills) {
            billsArr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("receiptNo", b.receiptNo)
                    put("createdAt", b.createdAt)
                    put("customerName", b.customerName)
                    put("customerPhone", b.customerPhone)
                    put("paymentMethod", b.paymentMethod)
                    put("subtotalPaisa", b.subtotalPaisa)
                    put("discountType", b.discountType)
                    put("discountValue", b.discountValue)
                    put("discountPaisa", b.discountPaisa)
                    put("totalPaisa", b.totalPaisa)
                    put("paidPaisa", b.paidPaisa)
                    put("duePaisa", b.duePaisa)
                    put("changePaisa", b.changePaisa)
                    put("note", b.note)
                    put("voided", b.voided)
                    put("voidReason", b.voidReason)
                }
            )
        }
        root.put("bills", billsArr)

        val itemsArr = JSONArray()
        for (item in billItems) {
            itemsArr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("billId", item.billId)
                    put("productId", item.productId ?: JSONObject.NULL)
                    put("name", item.name)
                    put("strength", item.strength)
                    put("genericName", item.genericName)
                    put("manufacturer", item.manufacturer)
                    put("unit", item.unit)
                    put("quantity", item.quantity)
                    put("unitPricePaisa", item.unitPricePaisa)
                    put("lineTotalPaisa", item.lineTotalPaisa)
                }
            )
        }
        root.put("billItems", itemsArr)

        return root.toString(2)
    }

    fun decode(jsonText: String): BackupPayload {
        val root = JSONObject(jsonText)
        val version = root.optInt("schemaVersion", 0)
        if (version != SCHEMA_VERSION) {
            throw IllegalArgumentException("Unsupported backup version: $version")
        }

        val s = root.getJSONObject("settings")
        val settings = ShopSettingsEntity(
            id = 1,
            shopName = s.optString("shopName", "Amar Pharmacy"),
            shopAddress = s.optString("shopAddress", ""),
            shopPhone = s.optString("shopPhone", ""),
            footerNote = s.optString("footerNote", ""),
            language = s.optString("language", "en"),
            posPaperWidthMm = s.optInt("posPaperWidthMm", 58),
            posTextMode = s.optBoolean("posTextMode", false),
            savedPrinterName = s.optString("savedPrinterName", ""),
            savedPrinterMac = s.optString("savedPrinterMac", ""),
            appLockEnabled = s.optBoolean("appLockEnabled", false),
            customUnitsPipe = s.optString("customUnitsPipe", ""),
            lastBackupAt = if (s.isNull("lastBackupAt")) null else s.getLong("lastBackupAt")
        )

        val products = mutableListOf<ProductEntity>()
        val productsArr = root.getJSONArray("products")
        for (i in 0 until productsArr.length()) {
            val p = productsArr.getJSONObject(i)
            products.add(
                ProductEntity(
                    id = p.getLong("id"),
                    name = p.getString("name"),
                    strength = p.optString("strength", ""),
                    genericName = p.optString("genericName", ""),
                    manufacturer = p.optString("manufacturer", ""),
                    defaultUnit = p.optString("defaultUnit", "Strip"),
                    defaultPricePaisa = if (p.isNull("defaultPricePaisa")) null else p.getLong("defaultPricePaisa"),
                    notes = p.optString("notes", ""),
                    active = p.optBoolean("active", true),
                    createdAt = p.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val bills = mutableListOf<BillEntity>()
        val billsArr = root.getJSONArray("bills")
        for (i in 0 until billsArr.length()) {
            val b = billsArr.getJSONObject(i)
            bills.add(
                BillEntity(
                    id = b.getLong("id"),
                    receiptNo = b.getString("receiptNo"),
                    createdAt = b.getLong("createdAt"),
                    customerName = b.optString("customerName", ""),
                    customerPhone = b.optString("customerPhone", ""),
                    paymentMethod = b.optString("paymentMethod", "CASH"),
                    subtotalPaisa = b.getLong("subtotalPaisa"),
                    discountType = b.optString("discountType", "AMOUNT"),
                    discountValue = b.optLong("discountValue", 0L),
                    discountPaisa = b.optLong("discountPaisa", 0L),
                    totalPaisa = b.getLong("totalPaisa"),
                    paidPaisa = b.getLong("paidPaisa"),
                    duePaisa = b.optLong("duePaisa"),
                    changePaisa = b.optLong("changePaisa"),
                    note = b.optString("note", ""),
                    voided = b.optBoolean("voided", false),
                    voidReason = b.optString("voidReason", "")
                )
            )
        }

        val billItems = mutableListOf<BillItemEntity>()
        val itemsArr = root.getJSONArray("billItems")
        for (i in 0 until itemsArr.length()) {
            val item = itemsArr.getJSONObject(i)
            billItems.add(
                BillItemEntity(
                    id = item.getLong("id"),
                    billId = item.getLong("billId"),
                    productId = if (item.isNull("productId")) null else item.getLong("productId"),
                    name = item.getString("name"),
                    strength = item.optString("strength", ""),
                    genericName = item.optString("genericName", ""),
                    manufacturer = item.optString("manufacturer", ""),
                    unit = item.getString("unit"),
                    quantity = item.getInt("quantity"),
                    unitPricePaisa = item.getLong("unitPricePaisa"),
                    lineTotalPaisa = item.getLong("lineTotalPaisa")
                )
            )
        }

        return BackupPayload(
            settings = settings,
            products = products,
            bills = bills,
            billItems = billItems
        )
    }
}
