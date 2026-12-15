package com.example.medibill.print

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.medibill.data.local.BillWithItems
import com.example.medibill.data.local.ShopSettingsEntity
import com.example.medibill.data.model.PaymentMethod
import com.example.medibill.domain.MoneyCalculator
import java.io.File
import java.io.FileOutputStream

object PdfReceiptGenerator {
    // A4 size at 72 DPI: 595 x 842 points
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 40f
    private const val MARGIN_TOP = 44f
    private const val MARGIN_BOTTOM = 44f

    fun createPdfFile(
        context: Context,
        billWithItems: BillWithItems,
        settings: ShopSettingsEntity
    ): File {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "Receipt_${billWithItems.bill.receiptNo}.pdf")
        val document = buildPdfDocument(billWithItems, settings)
        try {
            FileOutputStream(file).use { out ->
                document.writeTo(out)
            }
        } finally {
            document.close()
        }
        return file
    }

    fun getShareUri(context: Context, pdfFile: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
    }

    fun printA4(
        context: Context,
        billWithItems: BillWithItems,
        settings: ShopSettingsEntity
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "MediBill_${billWithItems.bill.receiptNo}"
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val doc = buildPdfDocument(billWithItems, settings)
                try {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    doc.close()
                }
            }
        }

        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
        printManager.print(jobName, adapter, attrs)
    }

    private fun buildPdfDocument(
        billWithItems: BillWithItems,
        settings: ShopSettingsEntity
    ): PdfDocument {
        val bill = billWithItems.bill
        val document = PdfDocument()

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10f
            typeface = Typeface.DEFAULT
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 8.5f
            typeface = Typeface.DEFAULT
        }
        val rightBodyPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightBoldPaint = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }
        val darkLinePaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 1.2f
        }

        var pageNumber = 1
        var page = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        )
        var canvas = page.canvas
        var y = MARGIN_TOP

        fun drawHeader(isContinuation: Boolean) {
            canvas.drawText(
                settings.shopName.ifBlank { "Medicine Shop" },
                MARGIN_H,
                y,
                titlePaint
            )
            val rightX = PAGE_WIDTH - MARGIN_H
            canvas.drawText("Receipt: ${bill.receiptNo}", rightX, y, rightBoldPaint)
            y += 16f

            if (!isContinuation) {
                if (settings.shopAddress.isNotBlank()) {
                    canvas.drawText(settings.shopAddress, MARGIN_H, y, mutedPaint)
                }
                canvas.drawText(
                    ReceiptTextFormatter.formatDateTime(bill.createdAt),
                    rightX,
                    y,
                    Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
                )
                y += 13f
                if (settings.shopPhone.isNotBlank()) {
                    canvas.drawText("Phone: ${settings.shopPhone}", MARGIN_H, y, mutedPaint)
                    y += 13f
                }
                if (bill.customerName.isNotBlank() || bill.customerPhone.isNotBlank()) {
                    val cust = listOf(bill.customerName, bill.customerPhone)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    canvas.drawText("Customer: $cust", MARGIN_H, y, bodyPaint)
                    y += 15f
                }
                if (bill.voided) {
                    val voidPaint = Paint(boldPaint).apply { color = Color.RED }
                    canvas.drawText(
                        "VOIDED BILL: ${bill.voidReason.ifBlank { "Cancelled" }}",
                        MARGIN_H,
                        y,
                        voidPaint
                    )
                    y += 16f
                }
            } else {
                canvas.drawText("Page $pageNumber (continued)", rightX, y, Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT })
                y += 14f
            }

            y += 4f
            canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, darkLinePaint)
            y += 14f

            // Table header
            canvas.drawText("#", MARGIN_H, y, boldPaint)
            canvas.drawText("Medicine / Generic / Manufacturer", MARGIN_H + 26f, y, boldPaint)
            canvas.drawText("Qty", 365f, y, rightBoldPaint)
            canvas.drawText("Price", 448f, y, rightBoldPaint)
            canvas.drawText("Total", PAGE_WIDTH - MARGIN_H, y, rightBoldPaint)
            y += 7f
            canvas.drawLine(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y, linePaint)
            y += 14f
        }

        fun startNextPage() {
            canvas.drawText(
                "Page $pageNumber",
                PAGE_WIDTH - MARGIN_H,
                PAGE_HEIGHT - 20f,
                Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
            )
            document.finishPage(page)
            pageNumber++
            page = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            )
            canvas = page.canvas
            y = MARGIN_TOP
            drawHeader(isContinuation = true)
        }

        drawHeader(isContinuation = false)

        billWithItems.items.forEachIndexed { idx, item ->
            val hasSubtitle = item.genericName.isNotBlank() || item.manufacturer.isNotBlank()
            val rowHeight = if (hasSubtitle) 30f else 18f
            if (y + rowHeight > PAGE_HEIGHT - MARGIN_BOTTOM - 20f) {
                startNextPage()
            }

            canvas.drawText("${idx + 1}", MARGIN_H, y, bodyPaint)
            val title = buildString {
                append(item.name)
                if (item.strength.isNotBlank()) append(" ${item.strength}")
            }
            canvas.drawText(truncateText(title, bodyPaint, 270f), MARGIN_H + 26f, y, bodyPaint)
            canvas.drawText("${item.quantity} ${item.unit}", 365f, y, rightBodyPaint)
            canvas.drawText(MoneyCalculator.formatPaisa(item.unitPricePaisa), 448f, y, rightBodyPaint)
            canvas.drawText(
                MoneyCalculator.formatPaisa(item.lineTotalPaisa),
                PAGE_WIDTH - MARGIN_H,
                y,
                rightBodyPaint
            )

            if (hasSubtitle) {
                y += 12f
                val sub = listOf(item.genericName, item.manufacturer)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                canvas.drawText(truncateText(sub, mutedPaint, 280f), MARGIN_H + 26f, y, mutedPaint)
            }
            y += 16f
            canvas.drawLine(MARGIN_H, y - 6f, PAGE_WIDTH - MARGIN_H, y - 6f, linePaint)
        }

        // Totals block
        val summaryNeeded = 150f
        if (y + summaryNeeded > PAGE_HEIGHT - MARGIN_BOTTOM) {
            startNextPage()
        }

        y += 8f
        val labelX = 370f
        val valX = PAGE_WIDTH - MARGIN_H

        canvas.drawText("Subtotal", labelX, y, bodyPaint)
        canvas.drawText(MoneyCalculator.formatPaisa(bill.subtotalPaisa), valX, y, rightBodyPaint)
        y += 16f

        if (bill.discountPaisa > 0L) {
            canvas.drawText("Discount", labelX, y, bodyPaint)
            canvas.drawText("-${MoneyCalculator.formatPaisa(bill.discountPaisa)}", valX, y, rightBodyPaint)
            y += 16f
        }

        canvas.drawLine(labelX, y - 4f, valX, y - 4f, darkLinePaint)
        y += 10f

        val grandPaint = Paint(boldPaint).apply { textSize = 12.5f }
        val rightGrandPaint = Paint(grandPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Total", labelX, y, grandPaint)
        canvas.drawText(MoneyCalculator.formatPaisa(bill.totalPaisa), valX, y, rightGrandPaint)
        y += 18f

        val method = runCatching { PaymentMethod.valueOf(bill.paymentMethod).displayEn }
            .getOrDefault(bill.paymentMethod)
        canvas.drawText("Paid ($method)", labelX, y, bodyPaint)
        canvas.drawText(MoneyCalculator.formatPaisa(bill.paidPaisa), valX, y, rightBodyPaint)
        y += 16f

        if (bill.duePaisa > 0L) {
            canvas.drawText("Due", labelX, y, boldPaint)
            canvas.drawText(MoneyCalculator.formatPaisa(bill.duePaisa), valX, y, rightBoldPaint)
            y += 16f
        }
        if (bill.changePaisa > 0L) {
            canvas.drawText("Change", labelX, y, bodyPaint)
            canvas.drawText(MoneyCalculator.formatPaisa(bill.changePaisa), valX, y, rightBodyPaint)
            y += 16f
        }

        if (bill.note.isNotBlank()) {
            y += 8f
            canvas.drawText("Note: ${bill.note}", MARGIN_H, y, mutedPaint)
            y += 14f
        }

        if (settings.footerNote.isNotBlank()) {
            y += 12f
            canvas.drawText(settings.footerNote, MARGIN_H, y, mutedPaint)
        }

        canvas.drawText(
            "Page $pageNumber",
            PAGE_WIDTH - MARGIN_H,
            PAGE_HEIGHT - 20f,
            Paint(mutedPaint).apply { textAlign = Paint.Align.RIGHT }
        )

        document.finishPage(page)
        return document
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
