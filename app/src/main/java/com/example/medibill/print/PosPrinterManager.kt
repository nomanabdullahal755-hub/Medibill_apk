package com.example.medibill.print

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import com.example.medibill.data.local.BillWithItems
import com.example.medibill.data.local.ShopSettingsEntity
import com.example.medibill.data.model.PaymentMethod
import com.example.medibill.data.model.PosPaperWidth
import com.example.medibill.domain.MoneyCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

data class PairedPrinter(
    val name: String,
    val macAddress: String
)

sealed class PosPrintResult {
    data object Success : PosPrintResult()
    data class Error(val message: String) : PosPrintResult()
}

object PosPrinterManager {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }
    }

    fun hasBluetoothPermissions(context: Context): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(context: Context): Result<List<PairedPrinter>> {
        if (!hasBluetoothPermissions(context)) {
            return Result.failure(SecurityException("Bluetooth permission is required"))
        }
        val adapter = getAdapter(context)
            ?: return Result.failure(IllegalStateException("Bluetooth is not supported on this device"))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Bluetooth is turned off"))
        }
        val devices = adapter.bondedDevices.orEmpty()
            .map { device ->
                PairedPrinter(
                    name = device.name ?: "Unknown Device",
                    macAddress = device.address
                )
            }
            .sortedBy { it.name.lowercase() }
        return Result.success(devices)
    }

    @SuppressLint("MissingPermission")
    suspend fun printReceipt(
        context: Context,
        billWithItems: BillWithItems,
        settings: ShopSettingsEntity
    ): PosPrintResult = withContext(Dispatchers.IO) {
        if (!hasBluetoothPermissions(context)) {
            return@withContext PosPrintResult.Error("Bluetooth permission denied. Please grant permission in Settings.")
        }
        if (settings.savedPrinterMac.isBlank()) {
            return@withContext PosPrintResult.Error("No Bluetooth printer selected. Choose one in Settings.")
        }

        val adapter = getAdapter(context)
            ?: return@withContext PosPrintResult.Error("Bluetooth is not available on this device.")
        if (!adapter.isEnabled) {
            return@withContext PosPrintResult.Error("Bluetooth is off. Turn on Bluetooth and try again.")
        }

        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(settings.savedPrinterMac)
        } catch (e: IllegalArgumentException) {
            return@withContext PosPrintResult.Error("Invalid printer MAC address: ${settings.savedPrinterMac}")
        }

        val paperWidth = if (settings.posPaperWidthMm >= 80) PosPaperWidth.MM_80 else PosPaperWidth.MM_58

        return@withContext try {
            try {
                adapter.cancelDiscovery()
            } catch (_: SecurityException) {
            }

            val socket = connectRfcommSocket(device)
            socket.use { btSocket ->
                val out = btSocket.outputStream

                // Initialize printer (ESC @)
                out.write(byteArrayOf(0x1B, 0x40))

                if (settings.posTextMode) {
                    val plain = ReceiptTextFormatter.formatForShare(
                        billWithItems = billWithItems,
                        settings = settings,
                        asciiTk = true
                    )
                    out.write(plain.toByteArray(Charsets.US_ASCII))
                    out.write(byteArrayOf(0x0A, 0x0A))
                } else {
                    val bitmap = renderReceiptBitmap(
                        billWithItems = billWithItems,
                        settings = settings,
                        widthDots = paperWidth.dots
                    )
                    try {
                        writeBitmapAsEscPosRaster(out, bitmap)
                    } finally {
                        bitmap.recycle()
                    }
                }

                // Feed 4 lines and issue partial cut (GS V 66 0)
                out.write(byteArrayOf(0x1B, 0x64, 0x04))
                out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
                out.flush()
            }
            PosPrintResult.Success
        } catch (se: SecurityException) {
            PosPrintResult.Error("Bluetooth permission denied.")
        } catch (ioe: IOException) {
            PosPrintResult.Error(
                "Could not connect to ${settings.savedPrinterName.ifBlank { "printer" }}. Check that the printer is powered on and in range."
            )
        } catch (e: Exception) {
            PosPrintResult.Error(e.message ?: "Thermal print failed.")
        }
    }

    fun renderReceiptBitmap(
        billWithItems: BillWithItems,
        settings: ShopSettingsEntity,
        widthDots: Int
    ): Bitmap {
        val bill = billWithItems.bill
        val pad = 8f
        val contentWidth = (widthDots - pad * 2).toInt().coerceAtLeast(100)
        val scale = if (widthDots >= 576) 1.15f else 1.0f

        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 26f * scale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 20f * scale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 19f * scale
            typeface = Typeface.DEFAULT
        }
        val smallPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 17f * scale
            typeface = Typeface.DEFAULT
        }
        val rightBodyPaint = TextPaint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightBoldPaint = TextPaint(boldPaint).apply { textAlign = Paint.Align.RIGHT }

        // First measure total required height using StaticLayouts
        data class DrawOp(val draw: (Canvas, Float) -> Unit, val height: Float)

        val ops = mutableListOf<DrawOp>()

        fun addCenteredText(text: String, paint: TextPaint, extraBottom: Float = 4f) {
            if (text.isBlank()) return
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            ops.add(
                DrawOp(
                    height = layout.height + extraBottom,
                    draw = { canvas, y ->
                        canvas.save()
                        canvas.translate(pad, y)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                )
            )
        }

        fun addLeftText(text: String, paint: TextPaint, extraBottom: Float = 4f) {
            if (text.isBlank()) return
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            ops.add(
                DrawOp(
                    height = layout.height + extraBottom,
                    draw = { canvas, y ->
                        canvas.save()
                        canvas.translate(pad, y)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                )
            )
        }

        fun addKeyValue(left: String, right: String, leftPaint: TextPaint, rightPaint: TextPaint, extraBottom: Float = 5f) {
            val lineHeight = maxOf(leftPaint.fontSpacing, rightPaint.fontSpacing)
            ops.add(
                DrawOp(
                    height = lineHeight + extraBottom,
                    draw = { canvas, y ->
                        val baseline = y - leftPaint.ascent()
                        canvas.drawText(left, pad, baseline, leftPaint)
                        canvas.drawText(right, widthDots - pad, baseline, rightPaint)
                    }
                )
            )
        }

        fun addDivider(thickness: Float = 2f) {
            ops.add(
                DrawOp(
                    height = 10f,
                    draw = { canvas, y ->
                        val linePaint = Paint().apply {
                            color = Color.BLACK
                            strokeWidth = thickness
                        }
                        canvas.drawLine(pad, y + 4f, widthDots - pad, y + 4f, linePaint)
                    }
                )
            )
        }

        addCenteredText(settings.shopName.ifBlank { "Medicine Shop" }, headerPaint, 4f)
        if (settings.shopAddress.isNotBlank()) addCenteredText(settings.shopAddress, smallPaint, 2f)
        if (settings.shopPhone.isNotBlank()) addCenteredText("Tel: ${settings.shopPhone}", smallPaint, 4f)

        addDivider(2f)
        if (bill.voided) {
            addCenteredText("VOIDED: ${bill.voidReason.ifBlank { "Cancelled" }}", boldPaint, 6f)
        }
        addKeyValue("Receipt: ${bill.receiptNo}", "", boldPaint, rightBodyPaint, 2f)
        addLeftText(ReceiptTextFormatter.formatDateTime(bill.createdAt), smallPaint, 4f)
        if (bill.customerName.isNotBlank() || bill.customerPhone.isNotBlank()) {
            val cust = listOf(bill.customerName, bill.customerPhone)
                .filter { it.isNotBlank() }
                .joinToString(" | ")
            addLeftText("Customer: $cust", smallPaint, 4f)
        }
        addDivider(1.5f)

        billWithItems.items.forEachIndexed { idx, item ->
            val title = buildString {
                append("${idx + 1}. ${item.name}")
                if (item.strength.isNotBlank()) append(" ${item.strength}")
            }
            addLeftText(title, bodyPaint, 1f)
            val qtyPrice = "  ${item.quantity} ${item.unit} x ${MoneyCalculator.formatPaisa(item.unitPricePaisa)}"
            val lineTotal = MoneyCalculator.formatPaisa(item.lineTotalPaisa)
            addKeyValue(qtyPrice, lineTotal, smallPaint, rightBodyPaint, 5f)
        }

        addDivider(1.5f)
        addKeyValue("Subtotal", MoneyCalculator.formatPaisa(bill.subtotalPaisa), bodyPaint, rightBodyPaint)
        if (bill.discountPaisa > 0L) {
            addKeyValue("Discount", "-${MoneyCalculator.formatPaisa(bill.discountPaisa)}", bodyPaint, rightBodyPaint)
        }
        addDivider(2f)
        addKeyValue("TOTAL", MoneyCalculator.formatPaisa(bill.totalPaisa), boldPaint, rightBoldPaint, 6f)

        val method = runCatching { PaymentMethod.valueOf(bill.paymentMethod).displayEn }
            .getOrDefault(bill.paymentMethod)
        addKeyValue("Paid ($method)", MoneyCalculator.formatPaisa(bill.paidPaisa), bodyPaint, rightBodyPaint)
        if (bill.duePaisa > 0L) {
            addKeyValue("DUE", MoneyCalculator.formatPaisa(bill.duePaisa), boldPaint, rightBoldPaint)
        }
        if (bill.changePaisa > 0L) {
            addKeyValue("Change", MoneyCalculator.formatPaisa(bill.changePaisa), bodyPaint, rightBodyPaint)
        }
        if (bill.note.isNotBlank()) {
            addLeftText("Note: ${bill.note}", smallPaint, 4f)
        }
        if (settings.footerNote.isNotBlank()) {
            addDivider(1.5f)
            addCenteredText(settings.footerNote, smallPaint, 8f)
        }

        val totalHeight = (ops.sumOf { it.height.toDouble() }.toInt() + 24).coerceAtLeast(100)
        val bitmap = Bitmap.createBitmap(widthDots, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        var y = 10f
        for (op in ops) {
            op.draw(canvas, y)
            y += op.height
        }
        return bitmap
    }

    private fun writeBitmapAsEscPosRaster(out: OutputStream, bitmap: Bitmap) {
        val width = bitmap.width
        val height = bitmap.height
        val bytesPerRow = (width + 7) / 8
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        // Slice tall receipts into chunks of 200 rows so printer buffers do not overflow
        val sliceRows = 200
        var startY = 0
        while (startY < height) {
            val chunkHeight = minOf(sliceRows, height - startY)
            val xL = (bytesPerRow and 0xFF).toByte()
            val xH = ((bytesPerRow shr 8) and 0xFF).toByte()
            val yL = (chunkHeight and 0xFF).toByte()
            val yH = ((chunkHeight shr 8) and 0xFF).toByte()

            // GS v 0 m xL xH yL yH
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, xL, xH, yL, yH))

            val rasterData = ByteArray(bytesPerRow * chunkHeight)
            for (row in 0 until chunkHeight) {
                val py = startY + row
                val rowOffset = row * bytesPerRow
                val pixelRowOffset = py * width
                for (px in 0 until width) {
                    val c = pixels[pixelRowOffset + px]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    val luminance = (r * 299 + g * 587 + b * 114) / 1000
                    if (luminance < 165) {
                        val byteIdx = rowOffset + (px / 8)
                        val bit = 7 - (px % 8)
                        rasterData[byteIdx] = (rasterData[byteIdx].toInt() or (1 shl bit)).toByte()
                    }
                }
            }
            out.write(rasterData)
            out.flush()
            startY += chunkHeight
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectRfcommSocket(device: BluetoothDevice): BluetoothSocket {
        val primary = device.createRfcommSocketToServiceRecord(SPP_UUID)
        return try {
            primary.connect()
            primary
        } catch (primaryEx: IOException) {
            runCatching { primary.close() }
            try {
                val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                val fallback = method.invoke(device, 1) as BluetoothSocket
                fallback.connect()
                fallback
            } catch (fallbackEx: Exception) {
                throw IOException(primaryEx.message ?: "Bluetooth connection failed", primaryEx)
            }
        }
    }

    private fun getAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }
}
