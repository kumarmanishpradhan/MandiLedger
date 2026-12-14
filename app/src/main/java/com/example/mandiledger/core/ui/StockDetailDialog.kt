package com.example.mandiledger.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.mandiledger.R
import com.example.mandiledger.core.db.ProductStock

@Composable
fun StockDetailDialog(
    stock: ProductStock,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stock.productLabel) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StockDetailRow(
                    stringResource(R.string.purchased_bags),
                    stock.purchasedBags.toString()
                )
                StockDetailRow(
                    stringResource(R.string.total_weight_kg),
                    formatStockGrams(stock.purchasedWeightGrams)
                )
                StockDetailRow(
                    stringResource(R.string.sold_weight_kg),
                    formatStockGrams(stock.soldWeightGrams)
                )
                StockDetailRow(
                    stringResource(R.string.available_weight_kg),
                    formatStockGrams(stock.availableWeightGrams)
                )
                StockDetailRow(
                    stringResource(R.string.available_bag_equivalent),
                    formatQuantityMilli(stock.availableBagEquivalentMilli)
                )
                Text(
                    stringResource(R.string.individual_bag_weights),
                    style = MaterialTheme.typography.titleSmall
                )
                if (stock.recordedBagWeightsGrams.isEmpty()) {
                    Text(stringResource(R.string.no_bag_weight_details))
                } else {
                    stock.recordedBagWeightsGrams.forEachIndexed { index, weight ->
                        StockDetailRow(
                            stringResource(R.string.bag_weight_number, index + 1),
                            "${formatStockGrams(weight)} ${stringResource(R.string.kilogram_unit)}"
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun StockDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}
