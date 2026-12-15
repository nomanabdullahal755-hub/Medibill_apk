package com.example.medibill.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.medibill.R
import com.example.medibill.data.local.DraftLineEntity
import com.example.medibill.data.local.ProductEntity
import com.example.medibill.data.local.ShopSettingsEntity
import com.example.medibill.data.model.DiscountType
import com.example.medibill.data.model.PaymentMethod
import com.example.medibill.domain.MoneyCalculator
import com.example.medibill.ui.NewBillUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewBillScreen(
    uiState: NewBillUiState,
    activeProducts: List<ProductEntity>,
    settings: ShopSettingsEntity,
    availableUnits: List<String>,
    onAddProduct: (ProductEntity) -> Unit,
    onQuickAdd: (
        name: String,
        strength: String,
        manufacturer: String,
        unit: String,
        priceInput: String,
        saveToProducts: Boolean
    ) -> Unit,
    onUpdateLineQty: (DraftLineEntity, Int) -> Unit,
    onUpdateLineUnit: (DraftLineEntity, String) -> Unit,
    onUpdateLinePrice: (DraftLineEntity, String) -> Unit,
    onRemoveLine: (Long) -> Unit,
    onUpdateCustomerName: (String) -> Unit,
    onUpdateCustomerPhone: (String) -> Unit,
    onUpdateNote: (String) -> Unit,
    onSetDiscountType: (DiscountType) -> Unit,
    onUpdateDiscountInput: (String) -> Unit,
    onSetPaymentMethod: (PaymentMethod) -> Unit,
    onUpdatePaidInput: (String) -> Unit,
    onClearDraft: () -> Unit,
    onSaveBill: () -> Unit,
    onOpenSettingsForBackup: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showQuickAdd by rememberSaveable { mutableStateOf(false) }

    // Local text state prevents async Room emissions from resetting the cursor while typing
    var customerNameText by rememberSaveable { mutableStateOf("") }
    var customerPhoneText by rememberSaveable { mutableStateOf("") }
    var noteText by rememberSaveable { mutableStateOf("") }
    var discountText by rememberSaveable { mutableStateOf("") }
    var paidText by rememberSaveable { mutableStateOf("") }
    var syncedFromLoadedDraft by rememberSaveable { mutableStateOf(false) }
    var lastResetToken by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(uiState.isDraftLoaded, uiState.draftResetToken) {
        if (uiState.isDraftLoaded && (!syncedFromLoadedDraft || lastResetToken != uiState.draftResetToken)) {
            customerNameText = uiState.header.customerName
            customerPhoneText = uiState.header.customerPhone
            noteText = uiState.header.note
            discountText = uiState.header.discountInput
            paidText = uiState.header.paidInput
            syncedFromLoadedDraft = true
            lastResetToken = uiState.draftResetToken
        }
    }

    val matchingProducts = remember(searchQuery, activeProducts) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            emptyList()
        } else {
            activeProducts.filter { p ->
                p.name.lowercase().contains(q) ||
                    p.genericName.lowercase().contains(q) ||
                    p.manufacturer.lowercase().contains(q) ||
                    p.strength.lowercase().contains(q)
            }.take(10)
        }
    }

    val needsBackupWarning = remember(settings.lastBackupAt) {
        val last = settings.lastBackupAt
        last == null || (System.currentTimeMillis() - last) > SEVEN_DAYS_MS
    }

    Scaffold(
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.items_count, uiState.itemCount),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = MoneyCalculator.formatPaisa(uiState.totals.totalPaisa),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (uiState.hasMissingPrices) {
                                Text(
                                    text = stringResource(R.string.enter_missing_prices),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Button(
                            onClick = onSaveBill,
                            enabled = uiState.canSave,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.save_bill),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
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
                // Modern Top Counter Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.LocalPharmacy,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.shopName.ifBlank { stringResource(R.string.app_name) },
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.counter_billing_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { showQuickAdd = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.quick_add),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Full-width Search Bar (prevents multi-line wrapping)
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_medicine_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear))
                                }
                            }
                        },
                        singleLine = true
                    )
                }

                item {
                    BackupStatusBanner(
                        lastBackupAt = settings.lastBackupAt,
                        needsWarning = needsBackupWarning,
                        onBackupNow = onOpenSettingsForBackup
                    )
                }

                if (searchQuery.isNotBlank()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            if (matchingProducts.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.no_matching_products),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    TextButton(onClick = { showQuickAdd = true }) {
                                        Text(stringResource(R.string.quick_add_this_medicine))
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    matchingProducts.forEachIndexed { idx, product ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onAddProduct(product)
                                                    searchQuery = ""
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                val title = listOf(product.name, product.strength)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" ")
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                val meta = listOf(product.genericName, product.manufacturer)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · ")
                                                if (meta.isNotBlank()) {
                                                    Text(
                                                        text = meta,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = product.defaultPricePaisa?.let {
                                                        MoneyCalculator.formatPaisa(it)
                                                    } ?: stringResource(R.string.no_price),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = product.defaultUnit,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (idx < matchingProducts.lastIndex) {
                                            HorizontalDivider()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (uiState.lines.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.empty_bill_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.empty_bill_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.bill_items_header),
                                style = MaterialTheme.typography.titleMedium
                            )
                            TextButton(onClick = onClearDraft) {
                                Text(stringResource(R.string.clear_bill))
                            }
                        }
                    }

                    items(uiState.lines, key = { it.id }) { line ->
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                    onRemoveLine(line.id)
                                    true
                                } else {
                                    false
                                }
                            }
                        )
                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            backgroundContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = stringResource(R.string.remove_item),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        ) {
                            BillLineCard(
                                line = line,
                                availableUnits = availableUnits,
                                onUpdateQty = { qty -> onUpdateLineQty(line, qty) },
                                onUpdateUnit = { unit -> onUpdateLineUnit(line, unit) },
                                onUpdatePrice = { price -> onUpdateLinePrice(line, price) },
                                onRemove = { onRemoveLine(line.id) }
                            )
                        }
                    }

                    item {
                        BillTotalsAndPaymentCard(
                            uiState = uiState,
                            discountText = discountText,
                            onDiscountTextChange = {
                                discountText = it
                                onUpdateDiscountInput(it)
                            },
                            paidText = paidText,
                            onPaidTextChange = {
                                paidText = it
                                onUpdatePaidInput(it)
                            },
                            customerNameText = customerNameText,
                            onCustomerNameChange = {
                                customerNameText = it
                                onUpdateCustomerName(it)
                            },
                            customerPhoneText = customerPhoneText,
                            onCustomerPhoneChange = {
                                customerPhoneText = it
                                onUpdateCustomerPhone(it)
                            },
                            noteText = noteText,
                            onNoteChange = {
                                noteText = it
                                onUpdateNote(it)
                            },
                            onSetDiscountType = onSetDiscountType,
                            onSetPaymentMethod = onSetPaymentMethod
                        )
                    }
                }

                // Developer credit footer
                item {
                    DeveloperCreditFooter()
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickAddDialog(
            initialName = searchQuery.trim(),
            availableUnits = availableUnits,
            onDismiss = { showQuickAdd = false },
            onConfirm = { name, strength, manufacturer, unit, price, saveToList ->
                onQuickAdd(name, strength, manufacturer, unit, price, saveToList)
                searchQuery = ""
                showQuickAdd = false
            }
        )
    }
}

@Composable
fun DeveloperCreditFooter() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.developer_credit_line),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BackupStatusBanner(
    lastBackupAt: Long?,
    needsWarning: Boolean,
    onBackupNow: () -> Unit
) {
    val dateLabel = remember(lastBackupAt) {
        if (lastBackupAt == null) {
            null
        } else {
            SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(lastBackupAt))
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (needsWarning) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (needsWarning) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (dateLabel == null) {
                        stringResource(R.string.last_backup_never)
                    } else if (needsWarning) {
                        stringResource(R.string.last_backup_warning, dateLabel)
                    } else {
                        stringResource(R.string.last_backup_ok, dateLabel)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (needsWarning) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            if (needsWarning) {
                TextButton(onClick = onBackupNow) {
                    Text(
                        text = stringResource(R.string.backup_now),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun BillLineCard(
    line: DraftLineEntity,
    availableUnits: List<String>,
    onUpdateQty: (Int) -> Unit,
    onUpdateUnit: (String) -> Unit,
    onUpdatePrice: (String) -> Unit,
    onRemove: () -> Unit
) {
    val missingPrice = line.unitPricePaisa == null || line.unitPricePaisa <= 0L
    val lineTotal = MoneyCalculator.computeLineTotalPaisa(line.quantity, line.unitPricePaisa ?: 0L)

    var qtyText by remember(line.id) { mutableStateOf(line.quantity.toString()) }
    LaunchedEffect(line.quantity) {
        val currentInt = qtyText.toIntOrNull()
        if (currentInt != line.quantity) {
            qtyText = line.quantity.toString()
        }
    }

    var priceText by remember(line.id) {
        mutableStateOf(MoneyCalculator.formatPaisaForInput(line.unitPricePaisa))
    }

    var unitExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (missingPrice) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (missingPrice) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val title = listOf(line.name, line.strength)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (line.manufacturer.isNotBlank()) {
                        Text(
                            text = line.manufacturer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (line.unit != line.defaultUnit && line.defaultUnit.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.unit_price_warning, line.defaultUnit),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.remove_item)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { onUpdateQty((line.quantity - 1).coerceAtLeast(1)) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.decrease))
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }
                            qtyText = digits
                            digits.toIntOrNull()?.let { q ->
                                if (q > 0) onUpdateQty(q)
                            }
                        },
                        modifier = Modifier.width(60.dp),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(stringResource(R.string.qty_short)) }
                    )
                    IconButton(
                        onClick = { onUpdateQty(line.quantity + 1) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.increase))
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { unitExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text(
                            text = line.unit,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = unitExpanded,
                        onDismissRequest = { unitExpanded = false }
                    ) {
                        availableUnits.forEach { u ->
                            DropdownMenuItem(
                                text = { Text(u) },
                                onClick = {
                                    onUpdateUnit(u)
                                    unitExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = priceText,
                    onValueChange = { input ->
                        priceText = input
                        onUpdatePrice(input)
                    },
                    modifier = Modifier.width(98.dp),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    isError = missingPrice,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text(stringResource(R.string.price_taka)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (missingPrice) stringResource(R.string.price_required) else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "${stringResource(R.string.line_total)}: ${MoneyCalculator.formatPaisa(lineTotal)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BillTotalsAndPaymentCard(
    uiState: NewBillUiState,
    discountText: String,
    onDiscountTextChange: (String) -> Unit,
    paidText: String,
    onPaidTextChange: (String) -> Unit,
    customerNameText: String,
    onCustomerNameChange: (String) -> Unit,
    customerPhoneText: String,
    onCustomerPhoneChange: (String) -> Unit,
    noteText: String,
    onNoteChange: (String) -> Unit,
    onSetDiscountType: (DiscountType) -> Unit,
    onSetPaymentMethod: (PaymentMethod) -> Unit
) {
    val discountType = runCatching { DiscountType.valueOf(uiState.header.discountType) }
        .getOrDefault(DiscountType.AMOUNT)
    val selectedMethod = runCatching { PaymentMethod.valueOf(uiState.header.paymentMethod) }
        .getOrDefault(PaymentMethod.CASH)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.subtotal), style = MaterialTheme.typography.bodyLarge)
                Text(
                    MoneyCalculator.formatPaisa(uiState.totals.subtotalPaisa),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    SegmentedButton(
                        selected = discountType == DiscountType.AMOUNT,
                        onClick = { onSetDiscountType(DiscountType.AMOUNT) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) {
                        Text(
                            text = stringResource(R.string.discount_amount),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    SegmentedButton(
                        selected = discountType == DiscountType.PERCENT,
                        onClick = { onSetDiscountType(DiscountType.PERCENT) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) {
                        Text(
                            text = stringResource(R.string.discount_percent),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                OutlinedTextField(
                    value = discountText,
                    onValueChange = onDiscountTextChange,
                    modifier = Modifier.width(104.dp),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = {
                        Text(if (discountType == DiscountType.AMOUNT) "৳" else "%")
                    }
                )
            }

            if (uiState.totals.discountPaisa > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.discount_applied), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "-${MoneyCalculator.formatPaisa(uiState.totals.discountPaisa)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            HorizontalDivider()

            Text(
                text = stringResource(R.string.payment_method),
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = selectedMethod == method,
                        onClick = { onSetPaymentMethod(method) },
                        label = {
                            Text(
                                text = method.displayEn,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            OutlinedTextField(
                value = paidText,
                onValueChange = onPaidTextChange,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text(stringResource(R.string.amount_paid_label)) },
                placeholder = { Text(stringResource(R.string.amount_paid_placeholder)) }
            )

            if (uiState.totals.duePaisa > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        stringResource(R.string.due),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        MoneyCalculator.formatPaisa(uiState.totals.duePaisa),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (uiState.totals.changePaisa > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        stringResource(R.string.change),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        MoneyCalculator.formatPaisa(uiState.totals.changePaisa),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            HorizontalDivider()

            OutlinedTextField(
                value = customerNameText,
                onValueChange = onCustomerNameChange,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                label = { Text(stringResource(R.string.customer_name_optional)) }
            )

            OutlinedTextField(
                value = customerPhoneText,
                onValueChange = onCustomerPhoneChange,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                label = { Text(stringResource(R.string.customer_phone_optional)) }
            )

            OutlinedTextField(
                value = noteText,
                onValueChange = onNoteChange,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                label = { Text(stringResource(R.string.bill_note_optional)) }
            )
        }
    }
}

@Composable
private fun QuickAddDialog(
    initialName: String,
    availableUnits: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        strength: String,
        manufacturer: String,
        unit: String,
        price: String,
        saveToList: Boolean
    ) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var strength by remember { mutableStateOf("") }
    var manufacturer by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(availableUnits.firstOrNull() ?: "Strip") }
    var price by remember { mutableStateOf("") }
    var saveToList by remember { mutableStateOf(true) }
    var unitExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.quick_add_medicine)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.product_name)) },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = strength,
                    onValueChange = { strength = it },
                    label = { Text(stringResource(R.string.strength_optional)) },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = manufacturer,
                    onValueChange = { manufacturer = it },
                    label = { Text(stringResource(R.string.manufacturer_optional)) },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { unitExpanded = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Text(
                                text = unit,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = unitExpanded,
                            onDismissRequest = { unitExpanded = false }
                        ) {
                            availableUnits.forEach { u ->
                                DropdownMenuItem(
                                    text = { Text(u) },
                                    onClick = {
                                        unit = u
                                        unitExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it },
                        label = { Text(stringResource(R.string.price_taka)) },
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { saveToList = !saveToList }
                ) {
                    Checkbox(
                        checked = saveToList,
                        onCheckedChange = { saveToList = it }
                    )
                    Text(
                        text = stringResource(R.string.save_to_product_list),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, strength, manufacturer, unit, price, saveToList) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.add_to_bill))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
