package com.example.mandiledger.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.PartyDao
import com.example.mandiledger.core.db.PartyOutstandingBalance
import com.example.mandiledger.core.db.ReportDao
import com.example.mandiledger.core.db.ReportOutstandingTotals
import com.example.mandiledger.sales.normalizeMoneyFilterInput
import com.example.mandiledger.sales.parseOptionalRupeesToPaise
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PartyLedgerRow(
    val party: PartyOutstandingBalance,
    val daysOverdue: Long?,
    val daysSinceActivity: Long? = null
)

data class LedgerListUiState(
    val rows: List<PartyLedgerRow> = emptyList(),
    val searchQuery: String = "",
    val minimumAmountRupees: String = "",
    val maximumAmountRupees: String = "",
    val startEpochDay: Int? = null,
    val endEpochDay: Int? = null,
    val outstandingTotals: ReportOutstandingTotals = ReportOutstandingTotals(0, 0),
    val outstandingError: String? = null,
    val isLoading: Boolean = true,
    val error: String? = null
) {
    val filteredRows: List<PartyLedgerRow>
        get() {
            val minimum = parseOptionalRupeesToPaise(minimumAmountRupees)
            val maximum = parseOptionalRupeesToPaise(maximumAmountRupees)
            return rows.filter { row ->
                val balance = row.party.outstandingPaise
                row.party.name.contains(searchQuery.trim(), ignoreCase = true) &&
                    (minimum == null || balance >= minimum) &&
                    (maximum == null || balance <= maximum)
            }
        }
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel @Inject constructor(
    partyDao: PartyDao,
    reportDao: ReportDao
) : ViewModel() {
    private val _uiState = MutableStateFlow(LedgerListUiState())
    val uiState: StateFlow<LedgerListUiState> = _uiState.asStateFlow()
    private val dateRange = MutableStateFlow<Pair<Int, Int>?>(null)

    fun updateSearchQuery(value: String) = _uiState.update { it.copy(searchQuery = value) }

    fun updateMinimumAmount(value: String) = _uiState.update {
        it.copy(minimumAmountRupees = normalizeMoneyFilterInput(value))
    }

    fun updateMaximumAmount(value: String) = _uiState.update {
        it.copy(maximumAmountRupees = normalizeMoneyFilterInput(value))
    }

    fun setCustomDateRange(startEpochDay: Int, endEpochDay: Int) {
        val start = minOf(startEpochDay, endEpochDay)
        val end = maxOf(startEpochDay, endEpochDay)
        _uiState.update {
            it.copy(startEpochDay = start, endEpochDay = end)
        }
        dateRange.value = start to end
    }

    fun clearDateRange() {
        _uiState.update { it.copy(startEpochDay = null, endEpochDay = null) }
        dateRange.value = null
    }

    init {
        viewModelScope.launch {
            try {
                reportDao.observeOutstandingTotals().collect { totals ->
                    _uiState.update {
                        it.copy(outstandingTotals = totals, outstandingError = null)
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                android.util.Log.e(TAG, "Failed to observe ledger credit and debit totals", exception)
                _uiState.update {
                    it.copy(
                        outstandingError = exception.message
                            ?: "Could not load credit and debit totals."
                    )
                }
            }
        }
        viewModelScope.launch {
            try {
                combine(
                    partyDao.observeOutstandingBalances(),
                    dateRange.flatMapLatest { range ->
                        if (range == null) {
                            flowOf(null)
                        } else {
                            partyDao.observePartyIdsWithActivityBetween(range.first, range.second)
                                .map { it.toSet() }
                        }
                    }
                ) { parties, activePartyIds ->
                    val today = LocalDate.now().toEpochDay()
                    parties
                        .asSequence()
                        .filter { activePartyIds == null || it.partyId in activePartyIds }
                        .sortedByDescending { it.outstandingPaise }
                        .map { party ->
                            PartyLedgerRow(
                                party = party,
                                daysOverdue = party.oldestUnpaidDate?.let { date ->
                                    (today - date.toLong()).coerceAtLeast(0)
                                },
                                daysSinceActivity = party.lastActivityDate?.let { date ->
                                    (today - date.toLong()).coerceAtLeast(0)
                                }
                            )
                        }
                        .toList()
                }.collect { rows ->
                    _uiState.update {
                        it.copy(
                            rows = rows,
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
