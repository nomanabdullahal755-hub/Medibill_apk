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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.medibill.R
import com.example.medibill.data.local.BillWithItems
import com.example.medibill.domain.MoneyCalculator
import com.example.medibill.print.ReceiptTextFormatter
import java.util.Calendar

private enum class DateFilterMode {
    ALL,
    TODAY,
    LAST_7_DAYS,
    CUSTOM
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SavedBillsScreen(
    bills: List<BillWithItems>,
    onOpenBill: (Long) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filterMode by rememberSaveable { mutableStateOf(DateFilterMode.ALL) }
    var customStartMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var customEndMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val filteredBills = remember(bills, query, filterMode, customStartMs, customEndMs) {
        val q = query.trim().lowercase()
        val now = System.currentTimeMillis()
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        bills.filter { entry ->
            val b = entry.bill
            val matchesQuery = q.isEmpty() ||
                b.receiptNo.lowercase().contains(q) ||
                b.customerName.lowercase().contains(q) ||
                b.customerPhone.lowercase().contains(q)

            val matchesDate = when (filterMode) {
                DateFilterMode.ALL -> true
                DateFilterMode.TODAY -> b.createdAt >= startOfToday
                DateFilterMode.LAST_7_DAYS -> b.createdAt >= (now - 7L * 24L * 60L * 60L * 1000L)
                DateFilterMode.CUSTOM -> {
                    val s = customStartMs ?: Long.MIN_VALUE
                    val e = customEndMs?.let { it + 24L * 60L * 60L * 1000L - 1L } ?: Long.MAX_VALUE
                    b.createdAt in s..e
                }
            }

            matchesQuery && matchesDate
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.search_bills_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear))
                            }
                        }
                    },
                    singleLine = true
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = filterMode == DateFilterMode.ALL,
                        onClick = { filterMode = DateFilterMode.ALL },
                        label = { Text(stringResource(R.string.filter_all)) }
                    )
                    FilterChip(
                        selected = filterMode == DateFilterMode.TODAY,
                        onClick = { filterMode = DateFilterMode.TODAY },
                        label = { Text(stringResource(R.string.filter_today)) }
                    )
                    FilterChip(
                        selected = filterMode == DateFilterMode.LAST_7_DAYS,
                        onClick = { filterMode = DateFilterMode.LAST_7_DAYS },
                        label = { Text(stringResource(R.string.filter_7_days)) }
                    )
                    FilterChip(
                        selected = filterMode == DateFilterMode.CUSTOM,
                        onClick = { showDatePicker = true },
                        label = { Text(stringResource(R.string.filter_date_range)) }
                    )
                }
            }

            if (filteredBills.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.empty_bills_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.empty_bills_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredBills, key = { it.bill.id }) { entry ->
                    val b = entry.bill
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenBill(b.id) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (b.voided) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = b.receiptNo,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    if (b.voided) {
                                        Text(
                                            text = stringResource(R.string.voided_label),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    text = ReceiptTextFormatter.formatDateTime(b.createdAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val cust = listOf(b.customerName, b.customerPhone)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (cust.isNotBlank()) {
                                    Text(
                                        text = cust,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = MoneyCalculator.formatPaisa(b.totalPaisa),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (b.duePaisa > 0L) {
                                    Text(
                                        text = "${stringResource(R.string.due)}: ${MoneyCalculator.formatPaisa(b.duePaisa)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.items_count, entry.items.sumOf { it.quantity }),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = customStartMs,
            initialSelectedEndDateMillis = customEndMs
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        customStartMs = pickerState.selectedStartDateMillis
                        customEndMs = pickerState.selectedEndDateMillis
                        filterMode = DateFilterMode.CUSTOM
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.weight(1f))
        }
    }
}
