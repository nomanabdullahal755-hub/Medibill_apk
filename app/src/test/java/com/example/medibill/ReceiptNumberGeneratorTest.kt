package com.example.medibill

import com.example.medibill.domain.ReceiptNumberGenerator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReceiptNumberGeneratorTest {

    @Test
    fun nextReceiptNumber_startsAt001AndIncrementsSafely() {
        assertEquals("261215-001", ReceiptNumberGenerator.nextReceiptNumber("261215", emptyList()))
        assertEquals(
            "261215-002",
            ReceiptNumberGenerator.nextReceiptNumber("261215", listOf("261215-001"))
        )
        assertEquals(
            "261215-010",
            ReceiptNumberGenerator.nextReceiptNumber("261215", listOf("261215-001", "261215-009"))
        )
    }

    @Test
    fun nextReceiptNumber_resetsOnNewDay() {
        val existing = listOf("261214-001", "261214-015")
        assertEquals("261215-001", ReceiptNumberGenerator.nextReceiptNumber("261215", existing))
    }

    @Test
    fun formatDatePrefix_producesYyMmDd() {
        val tz = TimeZone.getTimeZone("Asia/Dhaka")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 15, 14, 30, 0)
        }
        assertEquals("261215", ReceiptNumberGenerator.formatDatePrefix(cal.timeInMillis, tz))
    }
}
