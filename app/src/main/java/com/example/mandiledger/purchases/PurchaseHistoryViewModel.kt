package com.example.mandiledger.purchases

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.PurchaseBagWeightEntity
import com.example.mandiledger.core.db.PurchaseDao
import com.example.mandiledger.core.db.PurchaseListItem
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

data class PurchaseHistoryUiState(
    val purchases: List<PurchaseListItem> = emptyList(),
    val bagWeights: List<PurchaseBagWeightEntity> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class PurchaseHistoryViewModel @Inject constructor(
    purchaseDao: PurchaseDao
) : ViewModel() {
    private val _uiState = MutableStateFlow(PurchaseHistoryUiState())
    val uiState: StateFlow<PurchaseHistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                purchaseDao.observePurchaseList(),
                purchaseDao.observeBagWeights()
            ) { purchases, weights -> purchases to weights }
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    Log.e(TAG, "Failed to load purchase history", exception)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = exception.message ?: "Could not load purchase history."
                        )
                    }
                }
                .collect { (purchases, weights) ->
                    _uiState.update {
                        it.copy(
                            purchases = purchases,
                            bagWeights = weights,
                            isLoading = false,
                            error = null
                        )
                    }
                }
        }
    }

    private companion object {
        const val TAG = "PurchaseHistoryViewModel"
    }
}
