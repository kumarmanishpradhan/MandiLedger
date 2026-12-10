package com.example.mandiledger.reports

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.ReportDao
import com.example.mandiledger.core.db.ReportEventComparison
import com.example.mandiledger.core.db.ReportGrouping
import com.example.mandiledger.core.db.ReportOutstandingTotals
import com.example.mandiledger.core.db.ReportPeriod
import com.example.mandiledger.core.db.ReportProductRate
import com.example.mandiledger.core.db.ReportSegmentTotal
import com.example.mandiledger.core.db.ReportTopCustomer
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportsUiState(
    val startEpochDay: Int = LocalDate.now().minusDays(29).toEpochDay().toInt(),
    val endEpochDay: Int = LocalDate.now().toEpochDay().toInt(),
    val grouping: ReportGrouping = ReportGrouping.DAY,
    val periods: List<ReportPeriod> = emptyList(),
    val rateTrend: List<ReportProductRate> = emptyList(),
    val segmentTotals: List<ReportSegmentTotal> = emptyList(),
    val topCustomers: List<ReportTopCustomer> = emptyList(),
    val eventComparison: ReportEventComparison = ReportEventComparison.Empty,
    val outstandingTotals: ReportOutstandingTotals = ReportOutstandingTotals(0, 0),
    val isLoading: Boolean = true,
    val error: String? = null
)

private data class ReportRange(
    val start: Int,
    val end: Int,
    val grouping: ReportGrouping
)

private data class RangeReportData(
    val periods: List<ReportPeriod>,
    val rateTrend: List<ReportProductRate>,
    val segmentTotals: List<ReportSegmentTotal>,
    val topCustomers: List<ReportTopCustomer>,
    val eventComparison: ReportEventComparison
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel @Inject constructor(
    private val reportDao: ReportDao
) : ViewModel() {
    private val selectedRange = MutableStateFlow(
        ReportRange(
            start = LocalDate.now().minusDays(29).toEpochDay().toInt(),
            end = LocalDate.now().toEpochDay().toInt(),
            grouping = ReportGrouping.DAY
        )
    )
    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val rangeReports = selectedRange.flatMapLatest { range ->
                combine(
                    reportDao.observePeriods(range.start, range.end, range.grouping.queryValue),
                    reportDao.observeProductRateTrend(
                        range.start,
                        range.end,
                        range.grouping.queryValue
                    ),
                    reportDao.observeCustomerSegmentTotals(range.start, range.end),
                    reportDao.observeTopCustomers(range.start, range.end),
                    reportDao.observeEventDayComparison(range.start, range.end)
                ) { periods, rateTrend, segments, customers, comparison ->
                    range to RangeReportData(
                        periods,
                        rateTrend,
                        segments,
                        customers,
                        comparison
                    )
                }
            }
            combine(rangeReports, reportDao.observeOutstandingTotals()) { (range, data), totals ->
                ReportsUiState(
                    startEpochDay = range.start,
                    endEpochDay = range.end,
                    grouping = range.grouping,
                    periods = data.periods,
                    rateTrend = data.rateTrend,
                    segmentTotals = data.segmentTotals,
                    topCustomers = data.topCustomers,
                    eventComparison = data.eventComparison,
                    outstandingTotals = totals,
                    isLoading = false
                )
            }.catch { exception ->
                if (exception is CancellationException) throw exception
                Log.e(TAG, "Failed to load reports", exception)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = exception.message ?: "Could not load reports."
                    )
                }
            }.collect { report ->
                _uiState.value = report
            }
        }
    }

    fun selectDateRange(startEpochDay: Int, endEpochDay: Int) {
        if (startEpochDay > endEpochDay) {
            _uiState.update { it.copy(error = "Start date must be on or before end date.") }
            return
        }
        selectedRange.update { it.copy(start = startEpochDay, end = endEpochDay) }
        _uiState.update {
            it.copy(
                startEpochDay = startEpochDay,
                endEpochDay = endEpochDay,
                isLoading = true,
                error = null
            )
        }
    }

    fun selectGrouping(grouping: ReportGrouping) {
        selectedRange.update { it.copy(grouping = grouping) }
        _uiState.update { it.copy(grouping = grouping, isLoading = true, error = null) }
    }

    private companion object {
        const val TAG = "ReportsViewModel"
    }
}
