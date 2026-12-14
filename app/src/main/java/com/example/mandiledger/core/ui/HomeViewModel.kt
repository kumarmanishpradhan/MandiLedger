package com.example.mandiledger.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.DailyShopSummary
import com.example.mandiledger.core.db.EventDao
import com.example.mandiledger.core.db.EventEntity
import com.example.mandiledger.core.db.LedgerTotalsDao
import com.example.mandiledger.core.db.ProductStock
import com.example.mandiledger.core.db.StockDao
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import android.util.Log
import kotlinx.coroutines.launch

data class HomeUiState(
    val selectedEpochDay: Int = LocalDate.now().toEpochDay().toInt(),
    val summary: DailyShopSummary = DailyShopSummary.Empty,
    val events: List<EventEntity> = emptyList(),
    val stock: List<ProductStock> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel @Inject constructor(
    ledgerTotalsDao: LedgerTotalsDao,
    eventDao: EventDao,
    stockDao: StockDao
) : ViewModel() {
    private val selectedEpochDay = MutableStateFlow(LocalDate.now().toEpochDay().toInt())
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            stockDao.observeAll()
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    Log.e(TAG, "Failed to load stock for Home", exception)
                    _uiState.update { it.copy(error = exception.message ?: "Could not load stock.") }
                }
                .collect { stock ->
                    _uiState.update { it.copy(stock = stock.filter { item ->
                        item.availableWeightGrams > 0
                    }) }
                }
        }
        viewModelScope.launch {
            selectedEpochDay.flatMapLatest { epochDay ->
                ledgerTotalsDao.observeDailySummary(epochDay).map { epochDay to it }
            }.catch { exception ->
                if (exception is CancellationException) throw exception
                Log.e(TAG, "Failed to load daily summary", exception)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = exception.message ?: "Could not load summary."
                    )
                }
            }.collect { (epochDay, summary) ->
                _uiState.update {
                    it.copy(
                        selectedEpochDay = epochDay,
                        summary = summary,
                        isLoading = false,
                        error = null
                    )
                }
            }
            viewModelScope.launch {
                eventDao.observeAll()
                    .catch { exception ->
                        if (exception is CancellationException) throw exception
                        Log.e(TAG, "Failed to load events for Home", exception)
                        _uiState.update {
                            it.copy(error = exception.message ?: "Could not load event tags.")
                        }
                    }
                    .collect { events ->
                        _uiState.update { it.copy(events = events) }
                    }
            }
        }
    }

    fun selectDate(epochDay: Int) {
        if (epochDay <= LocalDate.now().toEpochDay().toInt()) {
            selectedEpochDay.value = epochDay
        }
    }

    fun previousDay() = selectDate(selectedEpochDay.value - 1)

    fun nextDay() = selectDate(
        minOf(selectedEpochDay.value + 1, LocalDate.now().toEpochDay().toInt())
    )

    private companion object {
        const val TAG = "HomeViewModel"
    }
}
