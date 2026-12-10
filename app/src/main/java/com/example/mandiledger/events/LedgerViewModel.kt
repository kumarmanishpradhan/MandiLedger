package com.example.mandiledger.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.PartyDao
import com.example.mandiledger.core.db.PartyOutstandingBalance
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PartyLedgerRow(
    val party: PartyOutstandingBalance,
    val daysOverdue: Long?
)

data class LedgerListUiState(
    val rows: List<PartyLedgerRow> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class LedgerViewModel @Inject constructor(
    partyDao: PartyDao
) : ViewModel() {
    private val _uiState = MutableStateFlow(LedgerListUiState())
    val uiState: StateFlow<LedgerListUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                partyDao.observeOutstandingBalances().collect { parties ->
                    val today = LocalDate.now().toEpochDay()
                    _uiState.update {
                        it.copy(
                            rows = parties
                                .sortedByDescending { party -> party.outstandingPaise }
                                .map { party ->
                                    PartyLedgerRow(
                                        party = party,
                                        daysOverdue = party.oldestUnpaidDate?.let { date ->
                                            (today - date.toLong()).coerceAtLeast(0)
                                        }
                                    )
                                },
                            isLoading = false,
                            error = null
                        )
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                android.util.Log.e(TAG, "Failed to observe party balances", exception)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = exception.message ?: "Could not load party balances."
                    )
                }
            }

        }
    }

    private companion object {
        const val TAG = "LedgerViewModel"
    }
}
