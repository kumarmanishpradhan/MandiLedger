package com.example.mandiledger.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.PartySegment
import com.example.mandiledger.core.db.ReportGrouping
import com.example.mandiledger.R
import com.example.mandiledger.core.db.ReportPeriod
import com.example.mandiledger.core.db.ReportProductRate
import com.example.mandiledger.core.db.ReportSegmentTotal
import com.example.mandiledger.core.db.ReportTopCustomer
import com.example.mandiledger.core.ui.formatPaise
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(viewModel: ReportsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDateRangePicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.reports), style = MaterialTheme.typography.headlineMedium)
        OutlinedButton(
            onClick = { showDateRangePicker = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "${formatDate(state.startEpochDay)} – ${formatDate(state.endEpochDay)}"
            )
        }
        GroupingSelector(state.grouping, viewModel::selectGrouping)

        when {
            state.isLoading -> CircularProgressIndicator()
            state.error != null -> Text(
                state.error.orEmpty(),
                color = MaterialTheme.colorScheme.error
            )
            else -> {
                OutstandingCards(
                    receivablePaise = state.outstandingTotals.receivablePaise,
                    payablePaise = state.outstandingTotals.payablePaise
                )
                ReportCard(
                    stringResource(R.string.bags_sold_grouping, state.grouping.label().lowercase())
                ) {
                    if (state.periods.isEmpty()) {
                        EmptyChartMessage()
                    } else {
                        BagsChart(state.periods)
                    }
                }
                ReportCard(stringResource(R.string.revenue_purchases_expenses_profit)) {
                    if (state.periods.isEmpty()) {
                        EmptyChartMessage()
                    } else {
                        MoneyTrendChart(state.periods)
                    }
                    ChartLegend(
                        listOf(
                            stringResource(R.string.revenue),
                            stringResource(R.string.new_purchase),
                            stringResource(R.string.operating_expenses),
                            stringResource(R.string.estimated_profit)
                        )
                    )
                    Text(
                        stringResource(R.string.profit_formula),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ReportCard(stringResource(R.string.customer_sales_split)) {
                    SegmentChart(state.segmentTotals)
                }
                ReportCard(stringResource(R.string.top_ten_customers)) {
                    if (state.topCustomers.isEmpty()) {
                        EmptyChartMessage()
                    } else {
                        CustomerChart(state.topCustomers)
                        state.topCustomers.forEachIndexed { index, customer ->
                            Text(
                                stringResource(
                                    R.string.top_customer_row,
                                    index + 1,
                                    customer.customerName,
                                    customer.segment.label(),
                                    formatPaise(customer.revenuePaise)
                                )
                            )
                        }
                    }
                }
                ReportCard(stringResource(R.string.rate_trend_product)) {
                    if (state.rateTrend.isEmpty()) {
                        EmptyChartMessage()
                    } else {
                        RateTrendChart(state.rateTrend)
                        ChartLegend(
                            listOf(
                                stringResource(R.string.potato),
                                stringResource(R.string.onion)
                            )
                        )
                    }
                }
                ReportCard(stringResource(R.string.event_days_normal_days)) {
                    val comparison = state.eventComparison
                    Text(
                        stringResource(
                            R.string.event_days_with_sales,
                            comparison.eventDaysWithSales,
                            comparison.eventAverageBagsPerDay?.format2() ?: "—",
                            comparison.eventAverageRatePaise?.let(::formatPaise) ?: "—"
                        )
                    )
                    Text(
                        stringResource(
                            R.string.normal_days_with_sales,
                            comparison.normalDaysWithSales,
                            comparison.normalAverageBagsPerDay?.format2() ?: "—",
                            comparison.normalAverageRatePaise?.let(::formatPaise) ?: "—"
                        )
                    )
                    Text(
                        stringResource(R.string.event_compare_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showDateRangePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = epochDayToMillis(state.startEpochDay),
            initialSelectedEndDateMillis = epochDayToMillis(state.endEpochDay)
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = pickerState.selectedStartDateMillis?.let(::millisToEpochDay)
                        val end = pickerState.selectedEndDateMillis?.let(::millisToEpochDay)
                        if (start != null && end != null) {
                            viewModel.selectDateRange(start, end)
                            showDateRangePicker = false
                        }
                    },
                    enabled = pickerState.selectedStartDateMillis != null &&
                        pickerState.selectedEndDateMillis != null
                ) {
                    Text(stringResource(R.string.apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DateRangePicker(state = pickerState)
        }
    }
}

@Composable
private fun GroupingSelector(
    selected: ReportGrouping,
    onSelected: (ReportGrouping) -> Unit
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        ReportGrouping.entries.forEachIndexed { index, grouping ->
            SegmentedButton(
                selected = selected == grouping,
                onClick = { onSelected(grouping) },
                shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = ReportGrouping.entries.size
                )
            ) {
                Text(grouping.label())
            }
        }
    }
}

@Composable
private fun OutstandingCards(receivablePaise: Long, payablePaise: Long) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard(
            title = stringResource(R.string.receivable),
            value = formatPaise(receivablePaise),
            modifier = Modifier.weight(1f)
        )
        MetricCard(
            title = stringResource(R.string.payable),
            value = formatPaise(payablePaise),
            modifier = Modifier.weight(1f)
        )
    }
    Text(
        stringResource(R.string.outstanding_current_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ReportCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BagsChart(periods: List<ReportPeriod>) {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(periods) {
        producer.runTransaction {
            columnSeries {
                series(
                    x = periods.map { it.periodStartEpochDay.toLong() },
                    y = periods.map { it.bagsSold }
                )
            }
        }
    }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = reportDateFormatter())
        ),
        modelProducer = producer,
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
    )
    Text(
        periodAxisLabel(periods),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun MoneyTrendChart(periods: List<ReportPeriod>) {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(periods) {
        producer.runTransaction {
            lineSeries {
                val dateX = periods.map { it.periodStartEpochDay.toLong() }
                series(x = dateX, y = periods.map { it.revenuePaise / 100 })
                series(x = dateX, y = periods.map { it.purchasesPaise / 100 })
                series(x = dateX, y = periods.map { it.expensesPaise / 100 })
                series(x = dateX, y = periods.map { it.profitPaise / 100 })
            }
        }
    }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = reportDateFormatter())
        ),
        modelProducer = producer,
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
    )
    Text(
        stringResource(R.string.chart_values_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SegmentChart(totals: List<ReportSegmentTotal>) {
    val ordered = PartySegment.entries.mapNotNull { segment ->
        totals.firstOrNull { it.segment == segment }?.let { segment to it }
    }
    if (ordered.isEmpty()) {
        EmptyChartMessage()
        return
    }
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(ordered) {
        producer.runTransaction {
            columnSeries { series(ordered.map { it.second.revenuePaise / 100 }) }
        }
    }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(
                valueFormatter = CartesianValueFormatter { _, value, _ ->
                    ordered.getOrNull(value.toInt())?.first?.label() ?: ""
                }
            )
        ),
        modelProducer = producer,
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
    )
    ordered.forEach { (segment, total) ->
        Text(
            "${segment.label()}: ${formatPaise(total.revenuePaise)} · ${total.bagsSold} bags"
        )
    }
}

@Composable
private fun CustomerChart(customers: List<ReportTopCustomer>) {
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(customers) {
        producer.runTransaction {
            columnSeries {
                series(customers.indices.map { index -> customers[index].revenuePaise / 100 })
            }
        }
    }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(
                valueFormatter = CartesianValueFormatter { _, value, _ ->
                    customers.getOrNull(value.toInt())?.customerName?.take(8) ?: ""
                }
            )
        ),
        modelProducer = producer,
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
    )
}

@Composable
private fun RateTrendChart(rates: List<ReportProductRate>) {
    val potato = rates.filter { it.productName.name == "POTATO" }
    val onion = rates.filter { it.productName.name == "ONION" }
    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(rates) {
        producer.runTransaction {
            lineSeries {
                if (potato.isNotEmpty()) {
                    series(
                        x = potato.map { it.periodStartEpochDay.toLong() },
                        y = potato.map { it.ratePerBagPaise / 100 }
                    )
                }
                if (onion.isNotEmpty()) {
                    series(
                        x = onion.map { it.periodStartEpochDay.toLong() },
                        y = onion.map { it.ratePerBagPaise / 100 }
                    )
                }
            }
        }
    }
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = reportDateFormatter())
        ),
        modelProducer = producer,
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
    )
    Text(
        stringResource(R.string.rate_chart_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ChartLegend(labels: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        labels.forEachIndexed { index, label ->
            Text(
                "${index + 1}. $label",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyChartMessage() {
    Text(stringResource(R.string.no_sales_in_range))
}

private fun PartySegment.label(): String = when (this) {
    PartySegment.B2B -> "B2B"
    PartySegment.B2C -> "B2C"
}

@Composable
private fun ReportGrouping.label(): String = when (this) {
    ReportGrouping.DAY -> stringResource(R.string.day)
    ReportGrouping.WEEK -> stringResource(R.string.week)
    ReportGrouping.MONTH -> stringResource(R.string.month)
}

private fun Double.format2(): String = String.format(Locale.ROOT, "%.2f", this)

private fun formatDate(epochDay: Int): String =
    LocalDate.ofEpochDay(epochDay.toLong()).format(DateTimeFormatter.ofPattern("d MMM yyyy"))

private fun epochDayToMillis(epochDay: Int): Long =
    LocalDate.ofEpochDay(epochDay.toLong())
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()

private fun millisToEpochDay(millis: Long): Int =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toEpochDay()
        .toInt()

private fun periodAxisLabel(periods: List<ReportPeriod>): String {
    if (periods.isEmpty()) return ""
    val first = formatDate(periods.first().periodStartEpochDay)
    val last = formatDate(periods.last().periodStartEpochDay)
    return "$first → $last"
}

@Composable
private fun reportDateFormatter(): CartesianValueFormatter {
    val formatter = remember { DateTimeFormatter.ofPattern("d MMM") }
    return remember(formatter) {
        CartesianValueFormatter { _, value, _ ->
            LocalDate.ofEpochDay(value.toLong()).format(formatter)
        }
    }
}
