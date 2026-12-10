package com.example.mandiledger.expenses

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.ExpenseCategory
import com.example.mandiledger.core.db.ExpenseDao
import com.example.mandiledger.core.db.ExpenseEntity
import com.example.mandiledger.core.ui.asMoneyInput
import com.example.mandiledger.core.ui.parseRupeesToPaise
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExpenseEntryUiState(
    val category: ExpenseCategory = ExpenseCategory.TRANSPORT,
    val amountRupees: String = "",
    val notes: String = "",
    val categoryError: String? = null,
    val amountError: String? = null,
    val saveError: String? = null,
    val isSaving: Boolean = false,
    val saved: Boolean = false
)

@HiltViewModel
class ExpenseEntryViewModel @Inject constructor(
    private val expenseDao: ExpenseDao
) : ViewModel() {
    private val _uiState = MutableStateFlow(ExpenseEntryUiState())
    val uiState: StateFlow<ExpenseEntryUiState> = _uiState.asStateFlow()

    fun updateCategory(category: ExpenseCategory) {
        _uiState.update { it.copy(category = category, categoryError = null) }
    }

    fun updateAmount(value: String) {
        _uiState.update {
            it.copy(amountRupees = value.asMoneyInput(), amountError = null, saveError = null)
        }
    }

    fun updateNotes(value: String) {
        _uiState.update { it.copy(notes = value) }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return
        val amount = parseRupeesToPaise(state.amountRupees)
        val error = when {
            amount == null -> "Enter a valid amount."
            amount <= 0 -> "Amount must be greater than zero."
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(amountError = error) }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                expenseDao.insertExpense(
                    ExpenseEntity(
                        date = LocalDate.now().toEpochDay().toInt(),
                        category = state.category,
                        amountPaise = checkNotNull(amount),
                        notes = state.notes.trim().ifEmpty { null }
                    )
                )
                _uiState.update { ExpenseEntryUiState(saved = true) }
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to save expense", exception)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveError = exception.message ?: "Could not save this expense."
                    )
                }
            }
        }
    }

    fun dismissSavedMessage() {
        _uiState.update { it.copy(saved = false) }
    }

    private companion object {
        const val TAG = "ExpenseEntryViewModel"
    }
}
