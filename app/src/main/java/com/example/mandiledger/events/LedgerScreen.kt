package com.example.mandiledger.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.example.mandiledger.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.PartyType
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

@Composable
fun LedgerScreen(
    onPartyClick: (Long) -> Unit,
    viewModel: LedgerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedType by remember { mutableStateOf(PartyType.CUSTOMER) }
    val parties = state.rows.filter { it.party.type == selectedType }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.ledger), style = MaterialTheme.typography.headlineMedium)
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
                    if (selectedType == PartyType.CUSTOMER) {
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
}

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
                Text(row.party.name, style = MaterialTheme.typography.titleLarge)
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
                Text(
                    when {
                        row.party.outstandingPaise < 0 -> stringResource(R.string.advance)
                        isCustomer -> stringResource(R.string.receivable)
                        else -> stringResource(R.string.payable)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal fun formatLedgerPaise(paise: Long): String =
    NumberFormat.getCurrencyInstance(
        Locale.Builder().setLanguage("en").setRegion("IN").build()
    ).format(BigDecimal.valueOf(paise, 2))

private fun formatPaise(paise: Long): String = formatLedgerPaise(paise)
