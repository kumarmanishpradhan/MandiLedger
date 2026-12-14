package com.example.mandiledger.sales

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.EventDao
import com.example.mandiledger.core.db.EventEntity
import com.example.mandiledger.core.db.SaleDao
import com.example.mandiledger.core.db.SaleListItem
import com.example.mandiledger.core.db.PartyDao
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PaymentDao
import com.example.mandiledger.core.db.ReceivedPaymentListItem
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
import java.time.LocalDate

enum class SalesDatePreset {
    THIS_MONTH,
    LAST_MONTH,
    LAST_WEEK,
    CUSTOM
}

data class SalesHistoryUiState(
    val sales: List<SaleListItem> = emptyList(),
    val payments: List<ReceivedPaymentListItem> = emptyList(),
    val events: List<EventEntity> = emptyList(),
    val customers: List<PartyEntity> = emptyList(),
    val selectedCustomerId: Long? = null,
    val searchQuery: String = "",
    val sortNewestFirst: Boolean = true,
    val startEpochDay: Int? = null,
    val endEpochDay: Int? = null,
    val datePreset: SalesDatePreset? = null,
    val minimumAmountRupees: String = "",
    val maximumAmountRupees: String = "",
    val isLoading: Boolean = true,
    val error: String? = null
) {
    val filteredSales: List<SaleListItem>
        get() = sales.filter { sale ->
            val minimum = parseOptionalRupeesToPaise(minimumAmountRupees)
            val maximum = parseOptionalRupeesToPaise(maximumAmountRupees)
            (selectedCustomerId == null || sale.partyId == selectedCustomerId) &&
                (searchQuery.isBlank() ||
                    sale.partyName.contains(searchQuery.trim(), ignoreCase = true) ||
                    (sale.variantName ?: sale.productName.name)
                        .contains(searchQuery.trim(), ignoreCase = true)) &&
                (startEpochDay == null || sale.date >= startEpochDay) &&
                (endEpochDay == null || sale.date <= endEpochDay) &&
                (minimum == null || sale.totalPaise >= minimum) &&
                (maximum == null || sale.totalPaise <= maximum)
        }.let { matching ->
            if (sortNewestFirst) matching else matching.reversed()
        }

    val filteredPayments: List<ReceivedPaymentListItem>
        get() {
            val minimum = parseOptionalRupeesToPaise(minimumAmountRupees)
            val maximum = parseOptionalRupeesToPaise(maximumAmountRupees)
            return payments.filter { payment ->
                (selectedCustomerId == null || payment.partyId == selectedCustomerId) &&
                    (searchQuery.isBlank() ||
                        payment.partyName.contains(searchQuery.trim(), ignoreCase = true)) &&
                    (startEpochDay == null || payment.date >= startEpochDay) &&
                    (endEpochDay == null || payment.date <= endEpochDay) &&
                    (minimum == null || payment.amountPaise >= minimum) &&
                    (maximum == null || payment.amountPaise <= maximum)
            }.let { matching -> if (sortNewestFirst) matching else matching.reversed() }
        }

    val currentMonthSalesPaise: Long
        get() {
            val now = LocalDate.now()
            val firstDay = now.withDayOfMonth(1).toEpochDay().toInt()
            val today = now.toEpochDay().toInt()
            return sales.filter { it.date in firstDay..today }.sumOf { it.totalPaise }
        }
}

@HiltViewModel
class SalesHistoryViewModel @Inject constructor(
    private val saleDao: SaleDao,
    eventDao: EventDao,
    private val partyDao: PartyDao,
    private val paymentDao: PaymentDao
) : ViewModel() {
    private val _uiState = MutableStateFlow(SalesHistoryUiState())
    val uiState: StateFlow<SalesHistoryUiState> = _uiState.asStateFlow()

    suspend fun updateSaleNotes(saleId: Long, notes: String?) {
        saleDao.updateNotesWithHistory(saleId, notes, LocalDateTime.now().toString())
    }

    suspend fun settleSale(
        saleId: Long,
        paymentPaise: Long,
        mode: com.example.mandiledger.core.db.PaymentMode
    ) {
        paymentDao.settleSale(
            saleId,
            paymentPaise,
            mode,
            LocalDate.now().toEpochDay().toInt(),
            LocalDateTime.now().toString()
        )
    }

    init {
        viewModelScope.launch {
            combine(
                saleDao.observeSaleList(),
                eventDao.observeAll(),
                partyDao.observeAll(),
                paymentDao.observeReceivedPaymentList()
            ) { sales, events, customers, payments ->
                SalesHistoryData(sales, events, customers, payments)
            }.catch { exception ->
                if (exception is CancellationException) throw exception
                Log.e(TAG, "Failed to load sales history", exception)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = exception.message ?: "Could not load sales history."
                    )
                }
            }.collect { data ->
                _uiState.update {
                    it.copy(
                        sales = data.sales,
                        events = data.events,
                        customers = data.customers,
                        payments = data.payments,
                        isLoading = false,
                        error = null
                    )
                }
            }
        }
    }

    fun selectCustomer(customerId: Long?) = _uiState.update { it.copy(selectedCustomerId = customerId) }
    fun updateSearchQuery(query: String) = _uiState.update { it.copy(searchQuery = query) }
    fun toggleSortOrder() = _uiState.update { it.copy(sortNewestFirst = !it.sortNewestFirst) }

    fun selectDatePreset(preset: SalesDatePreset, today: LocalDate = LocalDate.now()) {
        val (start, end) = when (preset) {
            SalesDatePreset.THIS_MONTH -> today.withDayOfMonth(1) to today
            SalesDatePreset.LAST_MONTH -> today.withDayOfMonth(1).minusMonths(1) to today.withDayOfMonth(1).minusDays(1)
            SalesDatePreset.LAST_WEEK -> today.minusDays(6) to today
            SalesDatePreset.CUSTOM -> return _uiState.update { it.copy(datePreset = preset) }
        }
        _uiState.update {
            it.copy(
                startEpochDay = start.toEpochDay().toInt(),
                endEpochDay = end.toEpochDay().toInt(),
                datePreset = preset
            )
        }
    }

    fun setCustomStartDate(startEpochDay: Int) {
        _uiState.update {
            it.copy(
                startEpochDay = startEpochDay,
                endEpochDay = maxOf(startEpochDay, it.endEpochDay ?: startEpochDay),
                datePreset = SalesDatePreset.CUSTOM
            )
        }
    }

    fun setCustomEndDate(endEpochDay: Int) {
        _uiState.update {
            it.copy(
                startEpochDay = minOf(endEpochDay, it.startEpochDay ?: endEpochDay),
                endEpochDay = endEpochDay,
                datePreset = SalesDatePreset.CUSTOM
            )
        }
    }

    fun clearDateRange() = _uiState.update {
        it.copy(startEpochDay = null, endEpochDay = null, datePreset = null)
    }

    fun updateMinimumAmount(value: String) = _uiState.update {
        it.copy(minimumAmountRupees = normalizeMoneyFilterInput(value))
    }

    fun updateMaximumAmount(value: String) = _uiState.update {
        it.copy(maximumAmountRupees = normalizeMoneyFilterInput(value))
    }

    private companion object {
        const val TAG = "SalesHistoryViewModel"
    }

    private data class SalesHistoryData(
        val sales: List<SaleListItem>,
        val events: List<EventEntity>,
        val customers: List<PartyEntity>,
        val payments: List<ReceivedPaymentListItem>
    )
}
