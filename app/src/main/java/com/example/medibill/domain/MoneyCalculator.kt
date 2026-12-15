package com.example.medibill.domain

import com.example.medibill.data.model.DiscountType
import java.math.BigInteger
import java.text.NumberFormat
import java.util.Locale

data class BillTotals(
    val subtotalPaisa: Long,
    val discountPaisa: Long,
    val totalPaisa: Long,
    val paidPaisa: Long,
    val duePaisa: Long,
    val changePaisa: Long
)

object MoneyCalculator {

    fun parseTakaToPaisa(raw: String): Long? {
        val cleaned = raw.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        if (cleaned.startsWith("-")) return null

        val dotIndex = cleaned.indexOf('.')
        if (dotIndex < 0) {
            val taka = cleaned.toLongOrNull() ?: return null
            return taka * 100L
        }

        if (cleaned.indexOf('.', dotIndex + 1) >= 0) return null
        val wholePart = cleaned.substring(0, dotIndex)
        val fracPart = cleaned.substring(dotIndex + 1)

        val whole = if (wholePart.isEmpty()) 0L else wholePart.toLongOrNull() ?: return null
        if (fracPart.length > 2) return null
        if (fracPart.isNotEmpty() && !fracPart.all { it.isDigit() }) return null

        val paisaPart = when (fracPart.length) {
            0 -> 0L
            1 -> fracPart.toLong() * 10L
            else -> fracPart.toLong()
        }
        return whole * 100L + paisaPart
    }

    fun parsePercentToBasisPoints(raw: String): Long? {
        val cleaned = raw.trim().replace("%", "").replace(",", "")
        if (cleaned.isEmpty()) return null
        val bps = parseTakaToPaisa(cleaned) ?: return null
        if (bps < 0L || bps > 10_000L) return null
        return bps
    }

    fun computeLineTotalPaisa(quantity: Int, unitPricePaisa: Long): Long {
        if (quantity <= 0 || unitPricePaisa <= 0L) return 0L
        return quantity.toLong() * unitPricePaisa
    }

    fun calculateTotals(
        lineTotalsPaisa: List<Long>,
        discountType: DiscountType,
        discountValue: Long,
        paidInputPaisa: Long?
    ): BillTotals {
        val subtotal = lineTotalsPaisa.fold(0L) { acc, item -> acc + item.coerceAtLeast(0L) }
        val safeDiscountVal = discountValue.coerceAtLeast(0L)

        val rawDiscount = when (discountType) {
            DiscountType.AMOUNT -> safeDiscountVal
            DiscountType.PERCENT -> {
                val bps = safeDiscountVal.coerceIn(0L, 10_000L)
                // Exact half-up rounding to nearest paisa without floating point
                val numerator = BigInteger.valueOf(subtotal)
                    .multiply(BigInteger.valueOf(bps))
                    .add(BigInteger.valueOf(5_000L))
                numerator.divide(BigInteger.valueOf(10_000L)).toLong()
            }
        }

        val discountPaisa = rawDiscount.coerceIn(0L, subtotal)
        val totalPaisa = (subtotal - discountPaisa).coerceAtLeast(0L)
        val paidPaisa = (paidInputPaisa ?: totalPaisa).coerceAtLeast(0L)

        val duePaisa = if (paidPaisa < totalPaisa) totalPaisa - paidPaisa else 0L
        val changePaisa = if (paidPaisa > totalPaisa) paidPaisa - totalPaisa else 0L

        return BillTotals(
            subtotalPaisa = subtotal,
            discountPaisa = discountPaisa,
            totalPaisa = totalPaisa,
            paidPaisa = paidPaisa,
            duePaisa = duePaisa,
            changePaisa = changePaisa
        )
    }

    fun formatPaisa(paisa: Long, asciiTk: Boolean = false): String {
        val sign = if (paisa < 0L) "-" else ""
        val absPaisa = kotlin.math.abs(paisa)
        val taka = absPaisa / 100L
        val rem = absPaisa % 100L
        val intFormatter = NumberFormat.getIntegerInstance(Locale.US)
        val formattedTaka = intFormatter.format(taka)
        val formattedRem = rem.toString().padStart(2, '0')
        val prefix = if (asciiTk) "Tk " else "৳"
        return "$sign$prefix$formattedTaka.$formattedRem"
    }

    fun formatPaisaForInput(paisa: Long?): String {
        if (paisa == null) return ""
        val taka = paisa / 100L
        val rem = paisa % 100L
        return if (rem == 0L) {
            taka.toString()
        } else {
            val frac = rem.toString().padStart(2, '0').trimEnd('0')
            "$taka.$frac"
        }
    }

    fun formatBasisPointsForInput(basisPoints: Long): String {
        if (basisPoints <= 0L) return ""
        return formatPaisaForInput(basisPoints)
    }
}
