package com.example.mandiledger.sales

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.example.mandiledger.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.SaleListItem
import com.example.mandiledger.core.db.ReceivedPaymentListItem
import com.example.mandiledger.core.db.PaymentMode
import com.example.mandiledger.core.ui.EventBadges
import com.example.mandiledger.core.ui.PartyAvatar
import com.example.mandiledger.core.ui.formatPaise
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.launch

@Composable
fun SalesHistoryScreen(
    onBack: () -> Unit,
    viewModel: SalesHistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }
    val operationFailedMessage = stringResource(R.string.backup_operation_failed)
    Scaffold(snackbarHost = { SnackbarHost(snackbarHost) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_to_sales)
                    )
                }
                Text(stringResource(R.string.sales_history), style = MaterialTheme.typography.headlineMedium)
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            stringResource(R.string.monthly_sales),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            formatPaise(state.currentMonthSalesPaise),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        stringResource(R.string.sales_history),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            FilterControls(viewModel = viewModel)
            when {
                state.isLoading -> CircularProgressIndicator()
                state.error != null -> Text(
                    state.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error
                )
                state.filteredSales.isEmpty() && state.filteredPayments.isEmpty() ->
                    Text(stringResource(R.string.no_sales_recorded))
                else -> {
                    state.filteredSales.forEach { sale ->
                        SaleHistoryCard(
                            sale = sale,
                            events = state.events,
                            onSettle = { saleId, amount, mode ->
                                scope.launch {
                                    try {
                                        viewModel.settleSale(saleId, amount, mode)
                                        snackbarHost.showSnackbar(
                                            context.getString(
                                                if (amount == sale.remainingPaise) {
                                                    R.string.sale_marked_paid
                                                } else R.string.sale_settled
                                            )
                                        )
                                    } catch (exception: Exception) {
                                        Log.e(TAG, "Failed to settle sale", exception)
                                        snackbarHost.showSnackbar(
                                            exception.message ?: operationFailedMessage
                                        )
                                    }
                                }
                            },
                            onSaveNotes = { notes ->
                                scope.launch {
                                    try {
                                        viewModel.updateSaleNotes(sale.id, notes)
                                    } catch (exception: Exception) {
                                        Log.e(TAG, "Failed to update sale notes", exception)
                                        snackbarHost.showSnackbar(
                                            exception.message ?: operationFailedMessage
                                        )
                                    }
                                }
                            }
                        )
                    }
                    if (state.filteredPayments.isNotEmpty()) {
                        Text(
                            stringResource(R.string.received_payments),
                            style = MaterialTheme.typography.titleLarge
                        )
                        state.filteredPayments.forEach { payment ->
                            ReceivedPaymentCard(payment)
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun FilterControls(viewModel: SalesHistoryViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var customerExpanded by remember { mutableStateOf(false) }
    var datePickerTarget by remember { mutableStateOf<DatePickerTarget?>(null) }
    val customerName = state.customers.firstOrNull { it.id == state.selectedCustomerId }?.name

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.search_sales)) },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null)
                }
            )
            TextButton(onClick = viewModel::toggleSortOrder) {
                Text(
                    stringResource(
                        if (state.sortNewestFirst) R.string.sort_newest else R.string.sort_oldest
                    )
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = customerName ?: "All customers",
                onValueChange = {},
                readOnly = true,
                label = { Text("Customer") },
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    IconButton(onClick = { customerExpanded = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Filter customer")
                    }
                }
            )
            DropdownMenu(expanded = customerExpanded, onDismissRequest = { customerExpanded = false }) {
                DropdownMenuItem(text = { Text("All customers") }, onClick = {
                    viewModel.selectCustomer(null)
                    customerExpanded = false
                })
                state.customers.filter { it.type == com.example.mandiledger.core.db.PartyType.CUSTOMER }.forEach { customer ->
                    DropdownMenuItem(text = { Text(customer.name) }, onClick = {
                        viewModel.selectCustomer(customer.id)
                        customerExpanded = false
                    })
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.datePreset == SalesDatePreset.THIS_MONTH,
                onClick = { viewModel.selectDatePreset(SalesDatePreset.THIS_MONTH) },
                label = { Text(stringResource(R.string.this_month)) }
            )
            FilterChip(
                selected = state.datePreset == SalesDatePreset.LAST_MONTH,
                onClick = { viewModel.selectDatePreset(SalesDatePreset.LAST_MONTH) },
                label = { Text(stringResource(R.string.last_month)) }
            )
            FilterChip(
                selected = state.datePreset == SalesDatePreset.LAST_WEEK,
                onClick = { viewModel.selectDatePreset(SalesDatePreset.LAST_WEEK) },
                label = { Text(stringResource(R.string.last_week)) }
            )
            FilterChip(
                selected = state.datePreset == SalesDatePreset.CUSTOM,
                onClick = {
                    viewModel.selectDatePreset(SalesDatePreset.CUSTOM)
                    datePickerTarget = DatePickerTarget.START
                },
                label = { Text(stringResource(R.string.custom_range)) }
            )
            FilterChip(
                selected = state.datePreset == null,
                onClick = viewModel::clearDateRange,
                label = { Text(stringResource(R.string.all_dates)) }
            )
        }
        if (state.datePreset == SalesDatePreset.CUSTOM) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { datePickerTarget = DatePickerTarget.START }) {
                    Text(
                        state.startEpochDay?.let { LocalDate.ofEpochDay(it.toLong()).toString() }
                            ?: stringResource(R.string.start_date)
                    )
                }
                Button(onClick = { datePickerTarget = DatePickerTarget.END }) {
                    Text(
                        state.endEpochDay?.let { LocalDate.ofEpochDay(it.toLong()).toString() }
                            ?: stringResource(R.string.end_date)
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.minimumAmountRupees,
                onValueChange = viewModel::updateMinimumAmount,
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.minimum_amount)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            OutlinedTextField(
                value = state.maximumAmountRupees,
                onValueChange = viewModel::updateMaximumAmount,
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.maximum_amount)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        }
    }

    datePickerTarget?.let { target ->
        key(target) {
            val initialEpochDay = if (target == DatePickerTarget.START) {
                state.startEpochDay
            } else {
                state.endEpochDay
            }
            val pickerState = androidx.compose.material3.rememberDatePickerState(
                initialSelectedDateMillis = initialEpochDay?.toUtcMillis()
            )
            DatePickerDialog(
                onDismissRequest = { datePickerTarget = null },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val selected = pickerState.selectedDateMillis
                                ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                                ?.toEpochDay()?.toInt()
                            if (selected != null) {
                                if (target == DatePickerTarget.START) {
                                    viewModel.setCustomStartDate(selected)
                                } else {
                                    viewModel.setCustomEndDate(selected)
                                }
                            } else {
                                viewModel.selectDatePreset(SalesDatePreset.CUSTOM)
                            }
                            datePickerTarget = null
                        }
                    ) { Text(stringResource(R.string.apply)) }
                },
                dismissButton = {
                    TextButton(onClick = { datePickerTarget = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            ) {
                DatePicker(state = pickerState)
            }
        }
    }
}

private enum class DatePickerTarget { START, END }

private fun Int.toUtcMillis(): Long =
    LocalDate.ofEpochDay(toLong()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@Composable
private fun SaleHistoryCard(
    sale: SaleListItem,
    events: List<com.example.mandiledger.core.db.EventEntity>,
    onSettle: (Long, Long, PaymentMode) -> Unit,
    onSaveNotes: (String?) -> Unit
) {
    var editing by remember(sale.id) { mutableStateOf(false) }
    var notes by remember(sale.id, sale.notes) { mutableStateOf(sale.notes.orEmpty()) }
    var details by remember(sale.id) { mutableStateOf(false) }
    var paymentRupees by remember(sale.id) { mutableStateOf("") }
    var paymentMode by remember(sale.id) { mutableStateOf(PaymentMode.CASH) }
    val paymentPaise = parseOptionalRupeesToPaise(paymentRupees)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { details = true }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                PartyAvatar(
                    name = sale.partyName,
                    photoUri = sale.partyPhotoUri,
                    size = 48.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(sale.partyName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${stringResource(R.string.sale)} · ${LocalDate.ofEpochDay(sale.date.toLong())}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                    Text(formatPaise(sale.totalPaise), fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(
                            when {
                                sale.remainingPaise > 0 -> R.string.due
                                sale.discountPaise > 0 -> R.string.settled
                                else -> R.string.paid
                            }
                        ),
                        color = when {
                            sale.remainingPaise > 0 -> MaterialTheme.colorScheme.error
                            sale.discountPaise > 0 -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Text(
                "${LocalDate.ofEpochDay(sale.date.toLong())} · " +
                    "${sale.variantName ?: sale.productName.name.lowercase().replaceFirstChar(Char::uppercase)} · " +
                    if (sale.soldInKg) "${sale.qtyKg} kg" else "${sale.qtyBags} bags"
            )
            Text(if (sale.soldInKg) "Rate per kg: ${formatPaise(sale.ratePerBagPaise)}" else stringResource(R.string.rate_per_bag, formatPaise(sale.ratePerBagPaise)))
            sale.notes?.takeIf(String::isNotBlank)?.let { Text(it) }
            sale.editHistoryNote?.takeIf(String::isNotBlank)?.let {
                Text(
                    "${stringResource(R.string.edit_history)}:\n$it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            EventBadges(events = events, epochDay = sale.date)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { editing = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit_notes))
                }
            }
        }
    }
    if (details) {
        AlertDialog(
            onDismissRequest = { details = false },
            title = { Text(stringResource(R.string.sale_transaction_details)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(sale.partyName, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.sale_total_amount, formatPaise(sale.totalPaise)))
                    Text(stringResource(R.string.amount_paid, formatPaise(sale.paidPaise + sale.allocatedPaise)))
                    Text(stringResource(R.string.less_discount_amount, formatPaise(sale.discountPaise)))
                    Text(
                        stringResource(R.string.remaining_due, formatPaise(sale.remainingPaise)),
                        color = if (sale.remainingPaise > 0) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (sale.remainingPaise > 0) {
                        OutlinedTextField(
                            value = paymentRupees,
                            onValueChange = { paymentRupees = it.filter { char -> char.isDigit() || char == '.' } },
                            label = { Text(stringResource(R.string.amount_received_now)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true
                        )
                        Text(
                            stringResource(R.string.discount_writeoff_explainer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(PaymentMode.CASH, PaymentMode.UPI).forEach { mode ->
                                FilterChip(
                                    selected = paymentMode == mode,
                                    onClick = { paymentMode = mode },
                                    label = {
                                        Text(
                                            stringResource(
                                                if (mode == PaymentMode.CASH) R.string.cash else R.string.upi
                                            )
                                        )
                                    }
                                )
                            }
                        }
                        if (paymentPaise != null && paymentPaise > sale.remainingPaise) {
                            Text(
                                stringResource(R.string.payment_exceeds_due),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    sale.notes?.takeIf(String::isNotBlank)?.let { Text(it) }
                    sale.editHistoryNote?.takeIf(String::isNotBlank)?.let {
                        Text(
                            "${stringResource(R.string.edit_history)}:\n$it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (sale.remainingPaise > 0 && paymentPaise != null) {
                    TextButton(
                        onClick = {
                            onSettle(sale.id, paymentPaise, paymentMode)
                        },
                        enabled = paymentPaise?.let { it in 0..sale.remainingPaise } == true
                    ) {
                        Text(
                            stringResource(
                                if (paymentPaise == sale.remainingPaise) {
                                    R.string.mark_paid
                                } else R.string.all_settled
                            )
                        )
                    }
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { details = false }) {
                        Text(stringResource(R.string.close))
                    }
                }
            }
        )
    }
    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.edit_notes)) },
            text = {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.notes)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveNotes(notes.trim().ifEmpty { null })
                        editing = false
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ReceivedPaymentCard(payment: ReceivedPaymentListItem) {
    val modeLabel = when (payment.mode) {
        PaymentMode.CASH -> stringResource(R.string.cash)
        PaymentMode.UPI -> stringResource(R.string.upi)
        PaymentMode.CREDIT -> stringResource(R.string.credit)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(payment.partyName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "+${formatPaise(payment.amountPaise)}",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                "${LocalDate.ofEpochDay(payment.date.toLong())} · " +
                    stringResource(R.string.payment_received_history, modeLabel)
            )
            payment.notes?.takeIf(String::isNotBlank)?.let { Text(it) }
        }
    }
}

private const val TAG = "SalesHistory"