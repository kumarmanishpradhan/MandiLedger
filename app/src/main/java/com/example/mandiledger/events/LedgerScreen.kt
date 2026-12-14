package com.example.mandiledger.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.example.mandiledger.R
import com.example.mandiledger.core.ui.PartyAvatar
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.ui.formatPaise
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    onPartyClick: (Long) -> Unit,
    viewModel: LedgerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedType by remember { mutableStateOf(PartyType.CUSTOMER) }
    var datePickerTarget by remember { mutableStateOf<LedgerDatePickerTarget?>(null) }
    val parties = state.filteredRows.filter { it.party.type == selectedType }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.ledger), style = MaterialTheme.typography.headlineMedium)
        LedgerTotalsDashboard(state)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedType == PartyType.CUSTOMER,
                onClick = { selectedType = PartyType.CUSTOMER },
                label = { Text(stringResource(R.string.customer_account)) }
            )
            FilterChip(
                selected = selectedType == PartyType.SUPPLIER,
                onClick = { selectedType = PartyType.SUPPLIER },
                label = { Text(stringResource(R.string.supplier_account)) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.search_ledger_parties)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
            )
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                datePickerTarget = LedgerDatePickerTarget.START
            }) {
                Text(
                    state.startEpochDay?.let {
                        LocalDate.ofEpochDay(it.toLong()).toString()
                    } ?: stringResource(R.string.start_date)
                )
            }
            Button(onClick = {
                datePickerTarget = LedgerDatePickerTarget.END
            }) {
                Text(
                    state.endEpochDay?.let {
                        LocalDate.ofEpochDay(it.toLong()).toString()
                    } ?: stringResource(R.string.end_date)
                )
            }
            if (state.startEpochDay != null || state.endEpochDay != null) {
                TextButton(onClick = viewModel::clearDateRange) {
                    Text(stringResource(R.string.clear))
                }
            }
        }
        Text(
            stringResource(R.string.ledger_date_filter_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        when {
            state.isLoading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            state.error != null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    state.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            parties.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopStart
            ) {
                Text(
                    if (state.searchQuery.isNotBlank() ||
                        state.minimumAmountRupees.isNotBlank() ||
                        state.maximumAmountRupees.isNotBlank() ||
                        state.startEpochDay != null
                    ) {
                        stringResource(R.string.no_ledger_filter_matches)
                    } else if (selectedType == PartyType.CUSTOMER) {
                        stringResource(R.string.no_customers_ledger)
                    } else {
                        stringResource(R.string.no_suppliers_ledger)
                    },
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(parties, key = { it.party.partyId }) { row ->
                    PartyBalanceCard(row, onClick = { onPartyClick(row.party.partyId) })
                }
            }
        }
    }

    datePickerTarget?.let { target ->
        key(target, state.startEpochDay, state.endEpochDay) {
            val initialEpochDay = if (target == LedgerDatePickerTarget.START) {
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
                    TextButton(onClick = {
                        val selected = pickerState.selectedDateMillis
                            ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                            ?.toEpochDay()?.toInt()
                        if (selected != null) {
                            val start = if (target == LedgerDatePickerTarget.START) {
                                selected
                            } else {
                                state.startEpochDay ?: selected
                            }
                            val end = if (target == LedgerDatePickerTarget.END) {
                                selected
                            } else {
                                state.endEpochDay ?: selected
                            }
                            viewModel.setCustomDateRange(start, end)
                        }
                        datePickerTarget = null
                    }) {
                        Text(stringResource(R.string.apply))
                    }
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

@Composable
private fun LedgerTotalsDashboard(state: LedgerListUiState) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LedgerTotalCard(
            label = stringResource(R.string.ledger_credit_to_collect),
            amount = formatPaise(state.outstandingTotals.receivablePaise),
            modifier = Modifier.weight(1f)
        )
        LedgerTotalCard(
            label = stringResource(R.string.ledger_debit_to_pay),
            amount = formatPaise(state.outstandingTotals.payablePaise),
            modifier = Modifier.weight(1f)
        )
    }
    state.outstandingError?.let { error ->
        Text(error, color = MaterialTheme.colorScheme.error)
    }
    Text(
        stringResource(R.string.ledger_totals_current_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun LedgerTotalCard(label: String, amount: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                amount,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private enum class LedgerDatePickerTarget { START, END }

private fun Int.toUtcMillis(): Long =
    LocalDate.ofEpochDay(toLong()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@Composable
private fun PartyBalanceCard(row: PartyLedgerRow, onClick: () -> Unit) {
    val isCustomer = row.party.type == PartyType.CUSTOMER
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PartyAvatar(
                        name = row.party.name,
                        photoUri = row.party.photoUri,
                        size = 48.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(row.party.name, style = MaterialTheme.typography.titleLarge)
                        row.party.phone?.takeIf(String::isNotBlank)?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    if (row.daysSinceActivity != null) {
                        stringResource(R.string.days_ago, row.daysSinceActivity)
                    } else {
                        stringResource(R.string.no_activity_yet)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    when {
                        row.daysOverdue != null && isCustomer ->
                            stringResource(R.string.days_overdue, row.daysOverdue)
                        row.daysOverdue != null ->
                            stringResource(R.string.oldest_payable_days, row.daysOverdue)
                        isCustomer -> stringResource(R.string.customer)
                        else -> stringResource(R.string.supplier)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatPaise(row.party.outstandingPaise),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = if (row.party.outstandingPaise > 0) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        when {
                            row.party.outstandingPaise > 0 -> stringResource(R.string.due)
                            row.party.outstandingPaise < 0 -> stringResource(R.string.advance)
                            else -> stringResource(R.string.settled)
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (row.party.outstandingPaise > 0) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
            }
        }
    }
}

internal fun formatLedgerPaise(paise: Long): String =
    NumberFormat.getCurrencyInstance(
        Locale.Builder().setLanguage("en").setRegion("IN").build()
    ).format(BigDecimal.valueOf(paise, 2))

private fun formatPaise(paise: Long): String = formatLedgerPaise(paise)
