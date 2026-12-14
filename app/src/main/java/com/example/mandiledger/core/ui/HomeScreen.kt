package com.example.mandiledger.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import com.example.mandiledger.R
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.DailyShopSummary
import com.example.mandiledger.core.db.ProductStock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import com.example.mandiledger.core.ui.formatQuantityMilli
import com.example.mandiledger.core.ui.formatStockGrams
import com.example.mandiledger.core.ui.StockDetailDialog

@Composable
fun HomeScreen(
    onPurchasesClick: () -> Unit,
    onExpensesClick: () -> Unit,
    onEventsClick: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedStock by remember { mutableStateOf<ProductStock?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        DaySwitcher(
            epochDay = state.selectedEpochDay,
            events = state.events,
            onPrevious = viewModel::previousDay,
            onNext = viewModel::nextDay,
            onPickDate = { showDatePicker = true }
        )

        when {
            state.isLoading -> CircularProgressIndicator()
            state.error != null -> Text(
                state.error.orEmpty(),
                color = MaterialTheme.colorScheme.error
            )
            else -> SummaryContent(state.summary)
        }

        StockDashboardCard(state.stock, onStockSelected = { selectedStock = it })

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onPurchasesClick,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 2.dp)
            ) {
                Icon(Icons.Filled.ShoppingCart, contentDescription = null)
                Text(stringResource(R.string.add_purchase))
            }
            OutlinedButton(
                onClick = onExpensesClick,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 2.dp)
            ) {
                Icon(Icons.Filled.Receipt, contentDescription = null)
                Text(stringResource(R.string.add_expense))
            }
        }

        OutlinedButton(
            onClick = onEventsClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.manage_events))
        }
    }

    if (showDatePicker) {
        PastDatePicker(
            selectedEpochDay = state.selectedEpochDay,
            onDismiss = { showDatePicker = false },
            onSelect = {
                viewModel.selectDate(it)
                showDatePicker = false
            }
        )
    }
    selectedStock?.let { stock ->
        StockDetailDialog(stock = stock, onDismiss = { selectedStock = null })
    }
}

@Composable
private fun StockDashboardCard(
    stock: List<ProductStock>,
    onStockSelected: (ProductStock) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.stock_on_hand), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.tap_stock_for_details),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (stock.isEmpty()) {
                Text(stringResource(R.string.no_stock_available))
            } else {
                stock.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onStockSelected(item) },
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.variantName ?: item.name.name.lowercase().replaceFirstChar(Char::uppercase))
                        Text(
                            stringResource(
                                R.string.stock_quantity_line,
                                formatStockGrams(item.availableWeightGrams),
                                formatQuantityMilli(item.availableBagEquivalentMilli)
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DaySwitcher(
    epochDay: Int,
    events: List<com.example.mandiledger.core.db.EventEntity>,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPickDate: () -> Unit
) {
    val date = LocalDate.ofEpochDay(epochDay.toLong())
    val today = LocalDate.now()
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.previous_day)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = onPickDate) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                    Text(
                        if (date == today) stringResource(R.string.today) else date.toString(),
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                EventBadges(events = events, epochDay = epochDay)
            }
            IconButton(onClick = onNext, enabled = date < today) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.next_day)
                )
            }
        }
    }
}

@Composable
private fun SummaryContent(summary: DailyShopSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryCard(stringResource(R.string.bags), summary.bagsSold.toString(), Modifier.weight(1f))
            SummaryCard(stringResource(R.string.revenue), formatPaise(summary.revenuePaise), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryCard(stringResource(R.string.cash_received), formatPaise(summary.cashReceivedPaise), Modifier.weight(1f))
            SummaryCard(stringResource(R.string.credit_given), formatPaise(summary.creditGivenPaise), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryCard(
                stringResource(R.string.credit_collected),
                formatPaise(summary.creditCollectedPaise),
                Modifier.weight(1f)
            )
            SummaryCard(stringResource(R.string.purchases), formatPaise(summary.purchasesPaise), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryCard(stringResource(R.string.expenses), formatPaise(summary.expensesPaise), Modifier.weight(1f))
            SummaryCard(
                stringResource(R.string.estimated_net_profit),
                formatPaise(summary.estimatedNetProfitPaise),
                Modifier.weight(1f),
                emphasize = true
            )
        }
        Text(
            stringResource(R.string.profit_formula_day),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SummaryCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    emphasize: Boolean = false
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (emphasize) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDatePicker(
    selectedEpochDay: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val selectedMillis = LocalDate.ofEpochDay(selectedEpochDay.toLong())
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onSelect(
                            Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                                .toInt()
                        )
                    }
                },
                enabled = pickerState.selectedDateMillis != null
            ) {
                Text(stringResource(R.string.select))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    ) {
        DatePicker(state = pickerState)
    }
}
