package com.example.medibill.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ReceiptNumberGenerator {

    fun formatDatePrefix(
        timestampMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val sdf = SimpleDateFormat("yyMMdd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(timestampMillis))
    }

    fun nextReceiptNumber(
        datePrefix: String,
        existingReceiptNumbers: List<String>
    ): String {
        val prefixWithDash = "$datePrefix-"
        val maxSeq = existingReceiptNumbers
            .asSequence()
            .filter { it.startsWith(prefixWithDash) }
            .mapNotNull { it.removePrefix(prefixWithDash).toIntOrNull() }
            .maxOrNull() ?: 0
        val nextSeq = (maxSeq + 1).coerceAtLeast(1)
        val padded = nextSeq.toString().padStart(3, '0')
        return "$datePrefix-$padded"
    }
}
