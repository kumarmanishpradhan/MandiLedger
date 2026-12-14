package com.example.mandiledger.purchases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.core.ui.formatPaise
import com.example.mandiledger.core.ui.formatStockGrams
import com.example.mandiledger.R

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun PurchasesScreen(
    onHistoryClick: () -> Unit,
    viewModel: PurchaseEntryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pickerExpanded by remember { mutableStateOf(false) }
    var addSupplierVisible by remember { mutableStateOf(false) }
    var supplierName by remember { mutableStateOf("") }
    var supplierPhone by remember { mutableStateOf("") }
    var supplierAddress by remember { mutableStateOf("") }
    var supplierEmail by remember { mutableStateOf("") }
    var addProductVisible by remember { mutableStateOf(false) }
    var productTypeName by remember { mutableStateOf("") }
    var productCategory by remember { mutableStateOf(ProductName.POTATO) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.saved) {
        if (state.saved) {
            snackbarHostState.showSnackbar(context.getString(R.string.purchase_saved))
            viewModel.dismissSavedMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.new_purchase),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    TextButton(onClick = onHistoryClick) {
                        Text(stringResource(R.string.purchase_history))
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.supplier), style = MaterialTheme.typography.titleLarge)
                    SupplierPicker(
                        state = state,
                        expanded = pickerExpanded,
                        enabled = !state.isSaving,
                        onExpandedChange = { pickerExpanded = it },
                        onSearch = viewModel::updateSupplierSearch,
                        onSelect = {
                            viewModel.selectSupplier(it.id)
                            pickerExpanded = false
                        },
                        onAdd = {
                            pickerExpanded = false
                            addSupplierVisible = true
                        }
                    )
                    state.supplierError?.let { FormError(it) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.product), style = MaterialTheme.typography.titleLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.products.forEach { product ->
                            FilterChip(
                                selected = product.id == state.selectedProductId,
                                onClick = { viewModel.selectProduct(product.id) },
                                label = {
                                    Text(product.variantName ?: product.name.label())
                                },
                                enabled = !state.isSaving
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            productTypeName = ""
                            productCategory = ProductName.POTATO
                            addProductVisible = true
                        },
                        enabled = !state.isSaving
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text(stringResource(R.string.add_product_type))
                    }
                    state.productError?.let { FormError(it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = state.quantityBags,
                        onValueChange = viewModel::updateQuantity,
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.bags)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = !state.isSaving,
                        singleLine = true,
                        isError = state.quantityError != null,
                        supportingText = state.quantityError?.let { { Text(it) } }
                    )
                    OutlinedTextField(
                        value = state.ratePerBagRupees,
                        onValueChange = viewModel::updateRate,
                        modifier = Modifier.weight(1.4f),
                        label = {
                            Text(
                                stringResource(
                                    if (state.usesPerKgPricing) {
                                        R.string.rate_per_kg_rupees
                                    } else {
                                        R.string.rate_per_bag_rupees
                                    }
                                )
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        enabled = !state.isSaving,
                        singleLine = true,
                        isError = state.rateError != null,
                        supportingText = state.rateError?.let { { Text(it) } }
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.bag_weights_heading),
                        style = MaterialTheme.typography.titleLarge
                    )
                    state.bagWeightsKg.forEachIndexed { index, weight ->
                        OutlinedTextField(
                            value = weight,
                            onValueChange = { viewModel.updateBagWeight(index, it) },
                            modifier = Modifier.fillMaxWidth(),
                            label = {
                                Text(stringResource(R.string.bag_weight_number, index + 1))
                            },
                            suffix = { Text(stringResource(R.string.kilogram_unit)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            enabled = !state.isSaving,
                            singleLine = true,
                            isError = state.bagWeightsGrams == null
                        )
                    }
                    Text(
                        stringResource(
                            R.string.total_weight_summary,
                            state.totalWeightGrams?.let(::formatStockGrams) ?: "—"
                        ),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        stringResource(R.string.purchase_weight_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.purchase_total), style = MaterialTheme.typography.titleLarge)
                        Text(
                            state.totalPaise?.let(::formatPaise) ?: "—",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                OutlinedTextField(
                    value = state.paidRupees,
                    onValueChange = viewModel::updatePaid,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.paid_to_supplier)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    enabled = !state.isSaving,
                    singleLine = true,
                    isError = state.paidError != null,
                    supportingText = state.paidError?.let { { Text(it) } }
                )
                Text(
                    stringResource(
                        R.string.amount_owed,
                        state.totalPaise?.let {
                            formatPaise((it - (state.paidPaise ?: 0)).coerceAtLeast(0))
                        } ?: "—"
                    ),
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = viewModel::updateNotes,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.notes_optional)) },
                    enabled = !state.isSaving
                )
                state.saveError?.let { FormError(it) }
            }
            Button(
                onClick = viewModel::save,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(56.dp),
                enabled = !state.isSaving
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    stringResource(
                        if (state.isSaving) R.string.saving_purchase else R.string.save_purchase
                    )
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
        )
    }

    if (addSupplierVisible) {
        AlertDialog(
            onDismissRequest = { addSupplierVisible = false },
            title = { Text(stringResource(R.string.add_supplier)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = supplierName,
                        onValueChange = { supplierName = it },
                        label = { Text(stringResource(R.string.name)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = supplierPhone,
                        onValueChange = { supplierPhone = it },
                        label = { Text(stringResource(R.string.phone_optional)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = supplierAddress,
                        onValueChange = { supplierAddress = it },
                        label = { Text(stringResource(R.string.address_optional)) }
                    )
                    OutlinedTextField(
                        value = supplierEmail,
                        onValueChange = { supplierEmail = it },
                        label = { Text(stringResource(R.string.email_optional)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.addSupplier(supplierName, supplierPhone, supplierAddress, supplierEmail)
                        addSupplierVisible = false
                        supplierName = ""
                        supplierPhone = ""
                        supplierAddress = ""
                        supplierEmail = ""
                    },
                    enabled = supplierName.isNotBlank()
                ) { Text(stringResource(R.string.add_supplier)) }
            },
            dismissButton = {
                TextButton(onClick = { addSupplierVisible = false }) {
                    Text(stringResource(R.string.cancel))
                }

                if (addProductVisible) {
                    AlertDialog(
                        onDismissRequest = { addProductVisible = false },
                        title = { Text(stringResource(R.string.add_product_type)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = productTypeName,
                                    onValueChange = { productTypeName = it },
                                    label = { Text(stringResource(R.string.variant_name)) },
                                    singleLine = true
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ProductName.entries.forEach { product ->
                                        FilterChip(
                                            selected = productCategory == product,
                                            onClick = { productCategory = product },
                                            label = { Text(product.label()) }
                                        )
                                    }
                                }
                                state.newProductError?.let { FormError(it) }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    viewModel.addProductVariant(productTypeName, productCategory)
                                    addProductVisible = false
                                    productTypeName = ""
                                },
                                enabled = productTypeName.isNotBlank()
                            ) {
                                Text(stringResource(R.string.add_product_type))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { addProductVisible = false }) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    )
                }
            }
        )
    }
}

@Composable
private fun SupplierPicker(
    state: PurchaseEntryUiState,
    expanded: Boolean,
    enabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onSelect: (PartyEntity) -> Unit,
    onAdd: () -> Unit
) {
    val selected = state.suppliers.firstOrNull { it.id == state.selectedSupplierId }
    Box {
        OutlinedTextField(
            value = if (expanded) state.supplierSearch else selected?.name.orEmpty(),
            onValueChange = {
                onSearch(it)
                onExpandedChange(true)
            },
            modifier = Modifier.fillMaxWidth().onFocusChanged {
                if (it.isFocused) onExpandedChange(true)
            },
            label = { Text(stringResource(R.string.search_supplier)) },
            trailingIcon = {
                TextButton(onClick = onAdd, enabled = enabled) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(R.string.add_supplier)
                    )
                }
            },
            enabled = enabled,
            singleLine = true
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.fillMaxWidth(0.94f)
        ) {
            state.filteredSuppliers.take(8).forEach { supplier ->
                DropdownMenuItem(
                    text = { Text(supplier.name) },
                    onClick = { onSelect(supplier) },
                    modifier = Modifier.height(56.dp)
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_a_supplier)) },
                onClick = onAdd,
                modifier = Modifier.height(56.dp)
            )
        }
    }
}

@Composable
private fun FormError(message: String) {
    Text(message, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun ProductName.label(): String = when (this) {
    ProductName.POTATO -> stringResource(R.string.potato)
    ProductName.ONION -> stringResource(R.string.onion)
    ProductName.GINGER -> stringResource(R.string.ginger)
    ProductName.GARLIC -> stringResource(R.string.garlic)
}