package com.example.mandiledger.expenses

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.ExpenseCategory
import com.example.mandiledger.core.ui.formatPaise
import com.example.mandiledger.core.ui.parseRupeesToPaise
import com.example.mandiledger.R

@Composable
fun ExpensesScreen(viewModel: ExpenseEntryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.saved) {
        if (state.saved) {
            snackbarHostState.showSnackbar(context.getString(R.string.expense_saved))
            viewModel.dismissSavedMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text(stringResource(R.string.new_expense), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.category), style = MaterialTheme.typography.titleLarge)
                ExpenseCategory.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { category ->
                            FilterChip(
                                selected = state.category == category,
                                onClick = { viewModel.updateCategory(category) },
                                label = { Text(category.label()) },
                                enabled = !state.isSaving
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = state.amountRupees,
                    onValueChange = viewModel::updateAmount,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.amount_rupees)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    enabled = !state.isSaving,
                    singleLine = true,
                    isError = state.amountError != null,
                    supportingText = state.amountError?.let { { Text(it) } }
                )
                parseRupeesToPaise(state.amountRupees)?.let { amount ->
                    Text(
                        stringResource(R.string.expense_amount, formatPaise(amount)),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = viewModel::updateNotes,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.notes_optional)) },
                    enabled = !state.isSaving,
                    minLines = 2,
                    maxLines = 4
                )
                state.saveError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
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
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    stringResource(
                        if (state.isSaving) R.string.saving_expense else R.string.save_expense
                    )
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun ExpenseCategory.label(): String = when (this) {
    ExpenseCategory.TRANSPORT -> stringResource(R.string.transport)
    ExpenseCategory.LABOUR -> stringResource(R.string.labour)
    ExpenseCategory.RENT -> stringResource(R.string.rent)
    ExpenseCategory.ELECTRICITY -> stringResource(R.string.electricity)
    ExpenseCategory.OTHER -> stringResource(R.string.other)
}
