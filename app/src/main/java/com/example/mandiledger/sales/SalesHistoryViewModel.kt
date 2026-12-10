package com.example.mandiledger.sales

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.EventDao
import com.example.mandiledger.core.db.EventEntity
import com.example.mandiledger.core.db.SaleDao
import com.example.mandiledger.core.db.SaleListItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

data class SalesHistoryUiState(
    val sales: List<SaleListItem> = emptyList(),
    val events: List<EventEntity> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class SalesHistoryViewModel @Inject constructor(
    private val saleDao: SaleDao,
    eventDao: EventDao
) : ViewModel() {
    private val _uiState = MutableStateFlow(SalesHistoryUiState())
    val uiState: StateFlow<SalesHistoryUiState> = _uiState.asStateFlow()

    suspend fun softDeleteSale(saleId: Long) {
        check(saleDao.softDelete(saleId) == 1) { "This sale is no longer available." }
    }

    suspend fun undoDeleteSale(saleId: Long) {
        check(saleDao.undoSoftDelete(saleId) == 1) { "This sale can no longer be restored." }
    }

    suspend fun updateSaleNotes(saleId: Long, notes: String?) {
        saleDao.updateNotesWithHistory(saleId, notes, LocalDateTime.now().toString())
    }

    init {
        viewModelScope.launch {
            combine(saleDao.observeSaleList(), eventDao.observeAll()) { sales, events ->
                sales to events
            }.catch { exception ->
                if (exception is CancellationException) throw exception
                Log.e(TAG, "Failed to load sales history", exception)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = exception.message ?: "Could not load sales history."
                    )
                }
            }.collect { (sales, events) ->
                _uiState.update {
                    it.copy(sales = sales, events = events, isLoading = false, error = null)
                }
            }
        }
    }

    private companion object {
        const val TAG = "SalesHistoryViewModel"
    }
}
