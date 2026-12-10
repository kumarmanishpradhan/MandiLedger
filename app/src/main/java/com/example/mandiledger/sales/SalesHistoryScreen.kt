package com.example.mandiledger.sales

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mandiledger.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.SaleListItem
import com.example.mandiledger.core.ui.EventBadges
import com.example.mandiledger.core.ui.formatPaise
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun SalesHistoryScreen(viewModel: SalesHistoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }
    Scaffold(snackbarHost = { SnackbarHost(snackbarHost) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.sales_history), style = MaterialTheme.typography.headlineMedium)
            when {
                state.isLoading -> CircularProgressIndicator()
                state.error != null -> Text(
                    state.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error
                )
                state.sales.isEmpty() -> Text(stringResource(R.string.no_sales_recorded))
                else -> state.sales.forEach { sale ->
                    SaleHistoryCard(
                        sale = sale,
                        events = state.events,
                        onDelete = {
                            scope.launch {
                                try {
                                    viewModel.softDeleteSale(sale.id)
                                    val result = snackbarHost.showSnackbar(
                                        context.getString(R.string.sale_deleted),
                                        context.getString(R.string.undo)
                                    )
                                    if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                        viewModel.undoDeleteSale(sale.id)
                                    }
                                } catch (exception: Exception) {
                                    Log.e(TAG, "Failed to delete or restore sale", exception)
                                    snackbarHost.showSnackbar(
                                        exception.message ?: context.getString(R.string.backup_operation_failed)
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
                                        exception.message ?: context.getString(R.string.backup_operation_failed)
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SaleHistoryCard(
    sale: SaleListItem,
    events: List<com.example.mandiledger.core.db.EventEntity>,
    onDelete: () -> Unit,
    onSaveNotes: (String?) -> Unit
) {
    var editing by remember(sale.id) { mutableStateOf(false) }
    var notes by remember(sale.id, sale.notes) { mutableStateOf(sale.notes.orEmpty()) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(sale.partyName, style = MaterialTheme.typography.titleMedium)
                Text(formatPaise(sale.totalPaise), fontWeight = FontWeight.SemiBold)
            }
            Text(
                "${LocalDate.ofEpochDay(sale.date.toLong())} · " +
                    "${sale.productName.name.lowercase().replaceFirstChar(Char::uppercase)} · " +
                    stringResource(R.string.bags_count, sale.qtyBags)
            )
            Text(stringResource(R.string.rate_per_bag, formatPaise(sale.ratePerBagPaise)))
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
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                }
            }
        }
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

private const val TAG = "SalesHistory"
