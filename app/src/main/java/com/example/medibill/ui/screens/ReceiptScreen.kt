package com.example.medibill.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.medibill.R
import com.example.medibill.data.local.BillWithItems
import com.example.medibill.data.local.ShopSettingsEntity
import com.example.medibill.data.model.PaymentMethod
import com.example.medibill.domain.MoneyCalculator
import com.example.medibill.print.PairedPrinter
import com.example.medibill.print.PdfReceiptGenerator
import com.example.medibill.print.PosPrintResult
import com.example.medibill.print.PosPrinterManager
import com.example.medibill.print.ReceiptTextFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScreen(
    billWithItems: BillWithItems?,
    settings: ShopSettingsEntity,
    onBack: () -> Unit,
    onVoidBill: (Long, String) -> Unit,
    onSelectPrinter: (name: String, mac: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var statusDialogMessage by remember { mutableStateOf<String?>(null) }
    var showBtExplanation by remember { mutableStateOf(false) }
    var showPrinterPicker by remember { mutableStateOf(false) }
    var pairedPrinters by remember { mutableStateOf<List<PairedPrinter>>(emptyList()) }
    var showVoidDialog by remember { mutableStateOf(false) }
    var isPrintingPos by remember { mutableStateOf(false) }

    fun executePosPrint(overrideSettings: ShopSettingsEntity = settings) {
        val current = billWithItems ?: return
        isPrintingPos = true
        scope.launch {
            val result = PosPrinterManager.printReceipt(context, current, overrideSettings)
            isPrintingPos = false
            when (result) {
                PosPrintResult.Success -> {
                    statusDialogMessage = context.getString(R.string.pos_print_success)
                }
                is PosPrintResult.Error -> {
                    statusDialogMessage = result.message
                }
            }
        }
    }

    fun startPosPrintFlow() {
        if (settings.savedPrinterMac.isNotBlank()) {
            executePosPrint()
        } else {
            PosPrinterManager.getPairedPrinters(context)
                .onSuccess { list ->
                    pairedPrinters = list
                    showPrinterPicker = true
                }
                .onFailure { err ->
                    statusDialogMessage = err.message ?: "Bluetooth error"
                }
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            startPosPrintFlow()
        } else {
            statusDialogMessage = context.getString(R.string.bt_permission_denied_msg)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(billWithItems?.bill?.receiptNo ?: stringResource(R.string.receipt))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (billWithItems == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.receipt_not_found))
            }
            return@Scaffold
        }

        val bill = billWithItems.bill
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (PosPrinterManager.hasBluetoothPermissions(context)) {
                                    startPosPrintFlow()
                                } else {
                                    showBtExplanation = true
                                }
                            },
                            enabled = !isPrintingPos,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                Icons.Default.Print,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPrintingPos) {
                                    stringResource(R.string.printing)
                                } else if (settings.savedPrinterName.isNotBlank()) {
                                    "${stringResource(R.string.print_pos)} (${settings.savedPrinterName})"
                                } else {
                                    stringResource(R.string.print_pos)
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    PdfReceiptGenerator.printA4(context, billWithItems, settings)
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Icon(
                                    Icons.Default.Print,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.print_a4),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    try {
                                        val pdfFile = PdfReceiptGenerator.createPdfFile(
                                            context,
                                            billWithItems,
                                            settings
                                        )
                                        val uri = PdfReceiptGenerator.getShareUri(context, pdfFile)
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(Intent.EXTRA_SUBJECT, "Receipt ${bill.receiptNo}")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(intent, context.getString(R.string.share_pdf))
                                        )
                                    } catch (e: Exception) {
                                        statusDialogMessage = e.message ?: "Failed to create PDF"
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Icon(
                                    Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.share_pdf),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val text = ReceiptTextFormatter.formatForShare(billWithItems, settings)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(intent, context.getString(R.string.share_text))
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.share_text),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!bill.voided) {
                                OutlinedButton(
                                    onClick = { showVoidDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Block,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.void_bill),
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = settings.shopName.ifBlank { "Medicine Shop" },
                                style = MaterialTheme.typography.headlineSmall
                            )
                            if (settings.shopAddress.isNotBlank()) {
                                Text(
                                    text = settings.shopAddress,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (settings.shopPhone.isNotBlank()) {
                                Text(
                                    text = settings.shopPhone,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider()

                            if (bill.voided) {
                                Text(
                                    text = "${stringResource(R.string.voided_label)}: ${bill.voidReason}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${stringResource(R.string.receipt_no)}: ${bill.receiptNo}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = ReceiptTextFormatter.formatDateTime(bill.createdAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (bill.customerName.isNotBlank() || bill.customerPhone.isNotBlank()) {
                                val customer = listOf(bill.customerName, bill.customerPhone)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                Text(
                                    text = "${stringResource(R.string.customer)}: $customer",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            HorizontalDivider()

                            billWithItems.items.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        val title = listOf(item.name, item.strength)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" ")
                                        Text(
                                            text = "${idx + 1}. $title",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "${item.quantity} ${item.unit} x ${MoneyCalculator.formatPaisa(item.unitPricePaisa)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = MoneyCalculator.formatPaisa(item.lineTotalPaisa),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (idx < billWithItems.items.lastIndex) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                            }

                            HorizontalDivider()

                            ReceiptRow(stringResource(R.string.subtotal), MoneyCalculator.formatPaisa(bill.subtotalPaisa))
                            if (bill.discountPaisa > 0L) {
                                ReceiptRow(
                                    stringResource(R.string.discount_applied),
                                    "-${MoneyCalculator.formatPaisa(bill.discountPaisa)}"
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.total),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = MoneyCalculator.formatPaisa(bill.totalPaisa),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            val method = runCatching { PaymentMethod.valueOf(bill.paymentMethod).displayEn }
                                .getOrDefault(bill.paymentMethod)
                            ReceiptRow(
                                "${stringResource(R.string.paid)} ($method)",
                                MoneyCalculator.formatPaisa(bill.paidPaisa)
                            )
                            if (bill.duePaisa > 0L) {
                                ReceiptRow(
                                    stringResource(R.string.due),
                                    MoneyCalculator.formatPaisa(bill.duePaisa),
                                    highlightError = true
                                )
                            }
                            if (bill.changePaisa > 0L) {
                                ReceiptRow(
                                    stringResource(R.string.change),
                                    MoneyCalculator.formatPaisa(bill.changePaisa)
                                )
                            }
                            if (bill.note.isNotBlank()) {
                                Text(
                                    text = "${stringResource(R.string.note)}: ${bill.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (settings.footerNote.isNotBlank()) {
                                HorizontalDivider()
                                Text(
                                    text = settings.footerNote,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBtExplanation) {
        AlertDialog(
            onDismissRequest = { showBtExplanation = false },
            title = { Text(stringResource(R.string.bt_permission_title)) },
            text = { Text(stringResource(R.string.bt_permission_reason)) },
            confirmButton = {
                Button(
                    onClick = {
                        showBtExplanation = false
                        btPermissionLauncher.launch(PosPrinterManager.requiredPermissions())
                    }
                ) {
                    Text(stringResource(R.string.allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBtExplanation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Smooth Bluetooth printer picker: picking a printer saves it and prints automatically!
    if (showPrinterPicker) {
        AlertDialog(
            onDismissRequest = { showPrinterPicker = false },
            title = { Text(stringResource(R.string.select_printer_to_print)) },
            text = {
                if (pairedPrinters.isEmpty()) {
                    Text(stringResource(R.string.no_paired_printers_found))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pairedPrinters.forEach { printer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectPrinter(printer.name, printer.macAddress)
                                        showPrinterPicker = false
                                        executePosPrint(
                                            settings.copy(
                                                savedPrinterName = printer.name,
                                                savedPrinterMac = printer.macAddress
                                            )
                                        )
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Bluetooth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(printer.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        printer.macAddress,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrinterPicker = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showVoidDialog && billWithItems != null) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showVoidDialog = false },
            title = { Text(stringResource(R.string.void_bill_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.void_bill_confirm_body))
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(stringResource(R.string.void_reason)) },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVoidBill(billWithItems.bill.id, reason.ifBlank { "Cancelled" })
                        showVoidDialog = false
                    }
                ) {
                    Text(stringResource(R.string.void_bill))
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoidDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    statusDialogMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { statusDialogMessage = null },
            title = { Text(stringResource(R.string.print_status)) },
            text = { Text(msg) },
            confirmButton = {
                Button(onClick = { statusDialogMessage = null }) {
                    Text(stringResource(R.string.ok))
                }
            }
        )
    }
}

@Composable
private fun ReceiptRow(
    label: String,
    value: String,
    highlightError: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (highlightError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = if (highlightError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}
