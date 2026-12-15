package com.example.medibill

import com.example.medibill.data.model.DiscountType
import com.example.medibill.domain.MoneyCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyCalculatorTest {

    @Test
    fun parseTakaToPaisa_parsesWholeAndDecimalsWithoutFloat() {
        assertEquals(12500L, MoneyCalculator.parseTakaToPaisa("125"))
        assertEquals(12550L, MoneyCalculator.parseTakaToPaisa("125.5"))
        assertEquals(12505L, MoneyCalculator.parseTakaToPaisa("125.05"))
        assertEquals(125075L, MoneyCalculator.parseTakaToPaisa("1,250.75"))
        assertNull(MoneyCalculator.parseTakaToPaisa("-10"))
        assertNull(MoneyCalculator.parseTakaToPaisa("10.123"))
        assertNull(MoneyCalculator.parseTakaToPaisa("abc"))
    }

    @Test
    fun calculateTotals_percentDiscountRoundsToNearestPaisa() {
        // 105 paisa * 5% (500 bps) = 5.25 paisa -> rounds to 5 paisa -> total 100 paisa
        val lowRound = MoneyCalculator.calculateTotals(
            lineTotalsPaisa = listOf(105L),
            discountType = DiscountType.PERCENT,
            discountValue = 500L,
            paidInputPaisa = null
        )
        assertEquals(5L, lowRound.discountPaisa)
        assertEquals(100L, lowRound.totalPaisa)

        // 110 paisa * 5% (500 bps) = 5.50 paisa -> rounds half-up to 6 paisa -> total 104 paisa
        val halfUpRound = MoneyCalculator.calculateTotals(
            lineTotalsPaisa = listOf(110L),
            discountType = DiscountType.PERCENT,
            discountValue = 500L,
            paidInputPaisa = null
        )
        assertEquals(6L, halfUpRound.discountPaisa)
        assertEquals(104L, halfUpRound.totalPaisa)
    }

    @Test
    fun calculateTotals_clampsDiscountAndComputesDueAndChange() {
        // Amount discount greater than subtotal must clamp total to 0, never negative
        val clamped = MoneyCalculator.calculateTotals(
            lineTotalsPaisa = listOf(5000L),
            discountType = DiscountType.AMOUNT,
            discountValue = 9000L,
            paidInputPaisa = null
        )
        assertEquals(5000L, clamped.discountPaisa)
        assertEquals(0L, clamped.totalPaisa)
        assertEquals(0L, clamped.duePaisa)
        assertEquals(0L, clamped.changePaisa)

        // Partial payment -> due
        val partial = MoneyCalculator.calculateTotals(
            lineTotalsPaisa = listOf(10000L, 5000L),
            discountType = DiscountType.AMOUNT,
            discountValue = 1000L,
            paidInputPaisa = 10000L
        )
        assertEquals(14000L, partial.totalPaisa)
        assertEquals(4000L, partial.duePaisa)
        assertEquals(0L, partial.changePaisa)

        // Overpayment -> change
        val overpaid = MoneyCalculator.calculateTotals(
            lineTotalsPaisa = listOf(10000L),
            discountType = DiscountType.AMOUNT,
            discountValue = 0L,
            paidInputPaisa = 15000L
        )
        assertEquals(0L, overpaid.duePaisa)
        assertEquals(5000L, overpaid.changePaisa)
    }
}
