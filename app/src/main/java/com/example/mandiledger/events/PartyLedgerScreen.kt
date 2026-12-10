package com.example.mandiledger.events

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.mandiledger.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.PaymentMode
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun PartyLedgerScreen(
    onBack: () -> Unit,
    viewModel: PartyLedgerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var paymentSheetVisible by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.paymentSaved) {
        if (state.paymentSaved) {
            snackbarHostState.showSnackbar(context.getString(R.string.payment_recorded_fifo))
            viewModel.clearPaymentMessage()
            paymentSheetVisible = false
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!state.isLoading && state.party != null) {
                Button(
                    onClick = {
                        viewModel.clearPaymentMessage()
                        paymentSheetVisible = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .height(56.dp),
                    enabled = state.balancePaise > 0
                ) {
                    Text(
                        if (state.party?.type == PartyType.CUSTOMER) {
                            context.getString(R.string.receive_payment)
                        } else {
                            context.getString(R.string.record_payment_to_supplier)
                        }
                    )
                }
            }
        }
    ) { padding ->
        when {
            state.isLoading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            state.party == null -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.back_to_ledger))
                }
                Text(stringResource(R.string.party_not_found), style = MaterialTheme.typography.bodyLarge)
            }
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp)
            ) {
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.back_to_ledger))
                }
                Text(state.party!!.name, style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (state.party!!.type == PartyType.CUSTOMER) {
                        stringResource(R.string.customer_account)
                    } else {
                        stringResource(R.string.supplier_account)
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (state.party!!.type == PartyType.CUSTOMER) {
                                stringResource(R.string.outstanding_receivable)
                            } else {
                                stringResource(R.string.outstanding_payable)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            formatLedgerPaise(state.balancePaise),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.activity), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.oldest_first), style = MaterialTheme.typography.labelLarge)
                }
                if (state.entries.isEmpty()) {
                    Text(
                        stringResource(R.string.no_transactions_recorded),
                        modifier = Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(state.entries) { _, entry ->
                            LedgerEntryCard(
                                entry = entry,
                                onDeletePayment = {
                                    scope.launch {
                                        try {
                                            viewModel.softDeletePayment(entry.recordId)
                                            val result = snackbarHostState.showSnackbar(
                                                context.getString(R.string.payment_deleted),
                                                context.getString(R.string.undo)
                                            )
                                            if (result ==
                                                androidx.compose.material3.SnackbarResult.ActionPerformed
                                            ) {
                                                viewModel.undoDeletePayment(entry.recordId)
                                            }
                                        } catch (exception: Exception) {
                                            Log.e(PARTY_LEDGER_SCREEN_TAG, "Failed to delete or restore payment", exception)
                                            snackbarHostState.showSnackbar(
                                                exception.message
                                                    ?: context.getString(R.string.backup_operation_failed)
                                            )
                                        }
                                    }
                                },
                                onSaveNotes = { notes ->
                                    scope.launch {
                                        try {
                                            if (entry.isPayment) {
                                                viewModel.updatePaymentNotes(entry.recordId, notes)
                                            } else {
                                                viewModel.updateSaleNotes(entry.recordId, notes)
                                            }
                                        } catch (exception: Exception) {
                                            Log.e(PARTY_LEDGER_SCREEN_TAG, "Failed to update ledger entry notes", exception)
                                            snackbarHostState.showSnackbar(
                                                exception.message
                                                    ?: context.getString(R.string.backup_operation_failed)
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
    }

    if (paymentSheetVisible && state.party != null) {
        ReceivePaymentSheet(
            isCustomer = state.party!!.type == PartyType.CUSTOMER,
            outstandingPaise = state.balancePaise,
            isSaving = state.isSavingPayment,
            error = state.paymentError,
            onDismiss = {
                paymentSheetVisible = false
                viewModel.clearPaymentMessage()
            },
            onSave = viewModel::receivePayment
        )
    }
}

private const val PARTY_LEDGER_SCREEN_TAG = "PartyLedgerScreen"

@Composable
private fun LedgerEntryCard(
    entry: PartyLedgerEntry,
    onDeletePayment: () -> Unit,
    onSaveNotes: (String?) -> Unit
) {
    var editing by remember(entry.recordId) { mutableStateOf(false) }
    var notes by remember(entry.recordId, entry.notes) { mutableStateOf(entry.notes.orEmpty()) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        LocalDate.ofEpochDay(entry.date.toLong()).toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (entry.debitPaise > 0) {
                        Text(
                            stringResource(R.string.debit_amount, formatLedgerPaise(entry.debitPaise)),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (entry.creditPaise > 0) {
                        Text(
                            stringResource(R.string.credit_amount, formatLedgerPaise(entry.creditPaise)),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            entry.notes?.takeIf(String::isNotBlank)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            entry.editHistoryNote?.takeIf(String::isNotBlank)?.let {
                Text(
                    "${stringResource(R.string.edit_history)}:\n$it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (entry.canEditNotes) {
                    IconButton(onClick = { editing = true }) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.edit_notes)
                        )
                    }
                }
                if (entry.isPayment) {
                    IconButton(onClick = onDeletePayment) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.delete)
                        )
                    }
                }
                Text(
                    stringResource(R.string.balance_amount, formatLedgerPaise(entry.balancePaise)),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge
                )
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
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ReceivePaymentSheet(
    isCustomer: Boolean,
    outstandingPaise: Long,
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (Long, PaymentMode, String?) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(PaymentMode.CASH) }
    var notes by remember { mutableStateOf("") }
    val amountPaise = parseLedgerRupees(amountText)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                if (isCustomer) {
                    stringResource(R.string.receive_payment)
                } else {
                    stringResource(R.string.pay_supplier)
                },
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                stringResource(R.string.outstanding_amount, formatLedgerPaise(outstandingPaise)),
                style = MaterialTheme.typography.bodyLarge
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { char -> char.isDigit() || char == '.' }
                    .let { input ->
                        val decimal = input.indexOf('.')
                        if (decimal < 0) input else {
                            input.take(decimal + 1) +
                                input.drop(decimal + 1).replace(".", "").take(2)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.amount_rupees)) },
                singleLine = true,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(PaymentMode.CASH, PaymentMode.UPI).forEach { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                        label = { Text(mode.name) },
                        enabled = !isSaving
                    )
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.notes_optional)) },
                enabled = !isSaving,
                singleLine = true
            )
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = {
                    amountPaise?.let { onSave(it, selectedMode, notes) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = !isSaving &&
                    amountPaise != null &&
                    amountPaise > 0 &&
                    amountPaise <= outstandingPaise
            ) {
                if (isSaving) {
                    CircularProgressIndicator()
                } else {
                    Text(
                        stringResource(
                            if (isCustomer) R.string.save_payment else R.string.record_payment
                        )
                    )
                }
            }
        }
    }
}

private fun parseLedgerRupees(value: String): Long? {
    if (value.isBlank()) return null
    return try {
        java.math.BigDecimal(value)
            .movePointRight(2)
            .setScale(0, java.math.RoundingMode.UNNECESSARY)
            .longValueExact()
            .takeIf { it >= 0 }
    } catch (_: NumberFormatException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}
