package com.example.medibill.print

import com.example.medibill.data.local.BillWithItems
import com.example.medibill.data.local.ShopSettingsEntity
import com.example.medibill.data.model.PaymentMethod
import com.example.medibill.domain.MoneyCalculator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReceiptTextFormatter {

    fun formatDateTime(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
        return sdf.format(Date(timestampMillis))
    }

    fun formatForShare(
        billWithItems: BillWithItems,
        settings: ShopSettingsEntity,
        asciiTk: Boolean = false
    ): String {
        val bill = billWithItems.bill
        val sb = StringBuilder()

        sb.appendLine(settings.shopName.ifBlank { "Medicine Shop" })
        if (settings.shopAddress.isNotBlank()) sb.appendLine(settings.shopAddress)
        if (settings.shopPhone.isNotBlank()) sb.appendLine("Phone: ${settings.shopPhone}")
        sb.appendLine("--------------------------------")
        if (bill.voided) {
            sb.appendLine("*** VOIDED: ${bill.voidReason.ifBlank { "Cancelled" }} ***")
        }
        sb.appendLine("Receipt: ${bill.receiptNo}")
        sb.appendLine("Date: ${formatDateTime(bill.createdAt)}")
        if (bill.customerName.isNotBlank() || bill.customerPhone.isNotBlank()) {
            val customer = listOf(bill.customerName, bill.customerPhone)
                .filter { it.isNotBlank() }
                .joinToString(" | ")
            sb.appendLine("Customer: $customer")
        }
        sb.appendLine("--------------------------------")

        billWithItems.items.forEachIndexed { index, item ->
            val title = buildString {
                append("${index + 1}. ${item.name}")
                if (item.strength.isNotBlank()) append(" ${item.strength}")
            }
            sb.appendLine(title)
            val unitPrice = MoneyCalculator.formatPaisa(item.unitPricePaisa, asciiTk = asciiTk)
            val lineTotal = MoneyCalculator.formatPaisa(item.lineTotalPaisa, asciiTk = asciiTk)
            sb.appendLine("   ${item.quantity} ${item.unit} x $unitPrice = $lineTotal")
        }

        sb.appendLine("--------------------------------")
        sb.appendLine("Subtotal: ${MoneyCalculator.formatPaisa(bill.subtotalPaisa, asciiTk)}")
        if (bill.discountPaisa > 0L) {
            sb.appendLine("Discount: -${MoneyCalculator.formatPaisa(bill.discountPaisa, asciiTk)}")
        }
        sb.appendLine("TOTAL: ${MoneyCalculator.formatPaisa(bill.totalPaisa, asciiTk)}")
        sb.appendLine("Paid: ${MoneyCalculator.formatPaisa(bill.paidPaisa, asciiTk)}")
        val method = runCatching { PaymentMethod.valueOf(bill.paymentMethod).displayEn }
            .getOrDefault(bill.paymentMethod)
        sb.appendLine("Method: $method")
        if (bill.duePaisa > 0L) {
            sb.appendLine("DUE: ${MoneyCalculator.formatPaisa(bill.duePaisa, asciiTk)}")
        }
        if (bill.changePaisa > 0L) {
            sb.appendLine("Change: ${MoneyCalculator.formatPaisa(bill.changePaisa, asciiTk)}")
        }
        if (bill.note.isNotBlank()) {
            sb.appendLine("Note: ${bill.note}")
        }
        if (settings.footerNote.isNotBlank()) {
            sb.appendLine("--------------------------------")
            sb.appendLine(settings.footerNote)
        }
        return sb.toString()
    }
}
