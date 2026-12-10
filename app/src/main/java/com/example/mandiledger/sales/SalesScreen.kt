package com.example.mandiledger.sales

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PaymentMode
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.R
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

@Composable
fun SalesScreen(
    onHistoryClick: () -> Unit,
    viewModel: SalesEntryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var partyPickerExpanded by remember { mutableStateOf(false) }
    var quickAddVisible by remember { mutableStateOf(false) }
    var newPartyName by remember { mutableStateOf("") }
    var newPartyPhone by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.saved) {
        if (state.saved) {
            snackbarHostState.showSnackbar(context.getString(R.string.sale_saved))
            viewModel.dismissSavedMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                RunningTotalsCard(state)
                OutlinedButton(
                    onClick = onHistoryClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.view_sales_history))
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.customer))
                    PartyPicker(
                        state = state,
                        expanded = partyPickerExpanded,
                        enabled = !state.isSaving,
                        onExpandedChange = { partyPickerExpanded = it },
                        onSearch = viewModel::updatePartySearch,
                        onSelect = {
                            viewModel.selectParty(it.id)
                            partyPickerExpanded = false
                        },
                        onQuickAdd = {
                            partyPickerExpanded = false
                            quickAddVisible = true
                        }
                    )
                    state.partyError?.let { ErrorText(it) }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.product))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.products.forEach { product ->
                            FilterChip(
                                selected = product.id == state.selectedProductId,
                                onClick = { viewModel.selectProduct(product.id) },
                                label = { Text(product.name.displayName()) },
                                enabled = !state.isSaving
                            )
                        }
                    }
                    state.productError?.let { ErrorText(it) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = state.quantityBags,
                        onValueChange = viewModel::updateQuantity,
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.bags)) },
                        singleLine = true,
                        enabled = !state.isSaving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = state.quantityError != null,
                        supportingText = state.quantityError?.let { message -> { Text(message) } }
                    )
                    OutlinedTextField(
                        value = state.ratePerBagRupees,
                        onValueChange = viewModel::updateRate,
                        modifier = Modifier.weight(1.4f),
                        label = { Text(stringResource(R.string.rate_per_bag_rupees)) },
                        singleLine = true,
                        enabled = !state.isSaving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = state.rateError != null,
                        supportingText = state.rateError?.let { message -> { Text(message) } }
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.total), style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = state.totalPaise?.let(::formatPaise) ?: "—",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedTextField(
                    value = state.paidRupees,
                    onValueChange = viewModel::updatePaid,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.paid_now)) },
                    singleLine = true,
                    enabled = !state.isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = state.paidError != null,
                    supportingText = state.paidError?.let { message -> { Text(message) } }
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.credit_given),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        state.totalPaise?.let { formatPaise(state.creditPaise) } ?: "—",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                state.creditAssessment?.takeIf { it.exceedsLimit }?.let { assessment ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Text(
                            text = stringResource(
                                R.string.credit_limit_warning,
                                formatPaise(assessment.projectedOutstandingPaise),
                                formatPaise(assessment.creditLimitPaise)
                            ),
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.payment_method))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaymentMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.paymentMode == mode,
                                onClick = { viewModel.updatePaymentMode(mode) },
                                label = { Text(mode.displayName()) },
                                enabled = !state.isSaving
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.notes,
                    onValueChange = viewModel::updateNotes,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.notes_optional)) },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !state.isSaving
                )

                state.saveError?.let { ErrorText(it) }
            }

            Button(
                onClick = viewModel::save,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(56.dp),
                enabled = !state.isSaving
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    stringResource(if (state.isSaving) R.string.saving_sale else R.string.save_sale)
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 76.dp)
        )
    }

    if (quickAddVisible) {
        AlertDialog(
            onDismissRequest = {
                quickAddVisible = false
                newPartyName = ""
                newPartyPhone = ""
            },
            title = { Text(stringResource(R.string.add_customer)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newPartyName,
                        onValueChange = { newPartyName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.name)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPartyPhone,
                        onValueChange = { newPartyPhone = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.phone_optional)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.addCustomer(newPartyName, newPartyPhone)
                        quickAddVisible = false
                        newPartyName = ""
                        newPartyPhone = ""
                    },
                    enabled = newPartyName.isNotBlank()
                ) {
                    Text(stringResource(R.string.add_customer))
                }
            },
            dismissButton = {
                TextButton(onClick = { quickAddVisible = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun RunningTotalsCard(state: SalesEntryUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.today), style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TodayMetric(stringResource(R.string.bags), state.todayBags.toString())
                TodayMetric(stringResource(R.string.revenue), formatPaise(state.todayRevenuePaise))
                TodayMetric(stringResource(R.string.credit), formatPaise(state.todayCreditPaise))
            }
        }
    }
}

@Composable
private fun TodayMetric(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PartyPicker(
    state: SalesEntryUiState,
    expanded: Boolean,
    enabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onSelect: (PartyEntity) -> Unit,
    onQuickAdd: () -> Unit
) {
    val selectedParty = state.parties.firstOrNull { it.id == state.selectedPartyId }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = if (expanded) state.partySearch else selectedParty?.name.orEmpty(),
            onValueChange = {
                onSearch(it)
                onExpandedChange(true)
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onExpandedChange(true) },
            label = { Text(stringResource(R.string.search_customer)) },
            placeholder = { Text(stringResource(R.string.tap_to_find_customer)) },
            singleLine = true,
            readOnly = false,
            enabled = enabled,
            trailingIcon = {
                TextButton(onClick = onQuickAdd, enabled = enabled) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(R.string.add_customer)
                    )
                }
            }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.fillMaxWidth(0.94f)
        ) {
            state.filteredParties.take(8).forEach { party ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(party.name)
                            party.phone?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    onClick = { onSelect(party) },
                    modifier = Modifier.height(56.dp)
                )
            }
            if (state.filteredParties.isEmpty()) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.no_customers_found)) },
                    onClick = onQuickAdd,
                    modifier = Modifier.height(56.dp)
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_a_customer)) },
                onClick = onQuickAdd,
                modifier = Modifier.height(56.dp)
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun ErrorText(message: String) {
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun ProductName.displayName(): String = when (this) {
    ProductName.POTATO -> stringResource(R.string.potato)
    ProductName.ONION -> stringResource(R.string.onion)
}

@Composable
private fun PaymentMode.displayName(): String = when (this) {
    PaymentMode.CASH -> stringResource(R.string.cash)
    PaymentMode.UPI -> stringResource(R.string.upi)
    PaymentMode.CREDIT -> stringResource(R.string.credit)
}

private fun formatPaise(paise: Long): String =
    NumberFormat.getCurrencyInstance(
        Locale.Builder().setLanguage("en").setRegion("IN").build()
    )
        .format(BigDecimal.valueOf(paise, 2))
