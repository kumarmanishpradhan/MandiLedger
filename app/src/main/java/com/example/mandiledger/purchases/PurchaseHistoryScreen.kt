package com.example.mandiledger.purchases

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.R
import com.example.mandiledger.core.db.PurchaseListItem
import com.example.mandiledger.core.ui.PartyAvatar
import com.example.mandiledger.core.ui.formatPaise
import com.example.mandiledger.core.ui.formatStockGrams
import java.time.LocalDate

@Composable
fun PurchaseHistoryScreen(
    onBack: () -> Unit,
    viewModel: PurchaseHistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_to_purchases)
                    )
                }
                Text(
                    stringResource(R.string.purchase_history),
                    style = MaterialTheme.typography.headlineMedium
                )
            }
            when {
                state.isLoading -> CircularProgressIndicator()
                state.error != null -> Text(
                    state.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error
                )
                state.purchases.isEmpty() -> Text(stringResource(R.string.no_purchases_recorded))
                else -> state.purchases.forEach { purchase ->
                    PurchaseHistoryCard(
                        purchase = purchase,
                        bagWeightsGrams = state.bagWeights
                            .filter { it.purchaseId == purchase.id }
                            .sortedBy { it.bagNumber }
                            .map { it.weightGrams }
                    )
                }
            }
        }
    }
}

@Composable
private fun PurchaseHistoryCard(
    purchase: PurchaseListItem,
    bagWeightsGrams: List<Long>
) {
    var showDetails by remember(purchase.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showDetails = true }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PartyAvatar(
                    name = purchase.supplierName,
                    photoUri = purchase.supplierPhotoUri,
                    size = 48.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(purchase.supplierName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        LocalDate.ofEpochDay(purchase.date.toLong()).toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatPaise(purchase.totalPaise), fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(
                            if (purchase.remainingPaise > 0) R.string.due else R.string.paid
                        ),
                        color = if (purchase.remainingPaise > 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Text(
                stringResource(
                    R.string.purchase_card_summary,
                    purchase.variantName ?: purchase.productName.name.lowercase()
                        .replaceFirstChar(Char::uppercase),
                    purchase.qtyBags,
                    formatStockGrams(purchase.totalWeightGrams)
                )
            )
        }
    }
    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(stringResource(R.string.purchase_transaction_details)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(purchase.supplierName, style = MaterialTheme.typography.titleMedium)
                    Text(LocalDate.ofEpochDay(purchase.date.toLong()).toString())
                    Text(
                        stringResource(
                            R.string.purchase_card_summary,
                            purchase.variantName ?: purchase.productName.name.lowercase()
                                .replaceFirstChar(Char::uppercase),
                            purchase.qtyBags,
                            formatStockGrams(purchase.totalWeightGrams)
                        )
                    )
                    Text(
                        stringResource(
                            R.string.purchase_bag_weights,
                            bagWeightsGrams.joinToString { formatStockGrams(it) }
                                .ifEmpty { "—" }
                        )
                    )
                    Text(stringResource(R.string.purchase_total_amount, formatPaise(purchase.totalPaise)))
                    Text(stringResource(R.string.amount_paid, formatPaise(purchase.paidPaise)))
                    Text(
                        stringResource(R.string.remaining_due, formatPaise(purchase.remainingPaise)),
                        color = if (purchase.remainingPaise > 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                    purchase.notes?.takeIf(String::isNotBlank)?.let { Text(it) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetails = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}
