package com.example.mandiledger.sales

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.PartyDao
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PartySegment
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.PaymentMode
import com.example.mandiledger.core.db.ProductDao
import com.example.mandiledger.core.db.ProductEntity
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.core.db.SaleDao
import com.example.mandiledger.core.db.SaleEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SalesEntryUiState(
    val parties: List<PartyEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val selectedPartyId: Long? = null,
    val selectedProductId: Long? = null,
    val partySearch: String = "",
    val quantityBags: String = "",
    val ratePerBagRupees: String = "",
    val paidRupees: String = "",
    val paidWasEdited: Boolean = false,
    val paymentMode: PaymentMode = PaymentMode.CASH,
    val notes: String = "",
    val todayBags: Int = 0,
    val todayRevenuePaise: Long = 0,
    val todayCreditPaise: Long = 0,
    val creditAssessment: CreditAssessment? = null,
    val partyError: String? = null,
    val productError: String? = null,
    val quantityError: String? = null,
    val rateError: String? = null,
    val paidError: String? = null,
    val saveError: String? = null,
    val isSaving: Boolean = false,
    val saved: Boolean = false
) {
    val filteredParties: List<PartyEntity>
        get() = parties.filter {
            it.type == PartyType.CUSTOMER &&
                it.name.contains(partySearch.trim(), ignoreCase = true)
        }

    val totalPaise: Long?
        get() {
            val quantity = quantityBags.toIntOrNull() ?: return null
            val rate = parseRupeesToPaise(ratePerBagRupees) ?: return null
            if (quantity <= 0 || rate < 0) return null
            return try {
                Math.multiplyExact(quantity.toLong(), rate)
            } catch (_: ArithmeticException) {
                null
            }
        }

    val paidPaise: Long?
        get() = parseRupeesToPaise(paidRupees)

    val creditPaise: Long
        get() = ((totalPaise ?: 0L) - (paidPaise ?: 0L)).coerceAtLeast(0L)
}

@HiltViewModel
class SalesEntryViewModel @Inject constructor(
    private val partyDao: PartyDao,
    private val productDao: ProductDao,
    private val saleDao: SaleDao,
    private val creditScorer: CreditScorer
) : ViewModel() {
    private val todayEpochDay = LocalDate.now().toEpochDay().toInt()
    private val _uiState = MutableStateFlow(SalesEntryUiState())
    val uiState: StateFlow<SalesEntryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            ProductName.entries.forEach { name ->
                productDao.insert(ProductEntity(name = name, bagWeightKg = 50))
            }
        }
        viewModelScope.launch {
            partyDao.observeAll().collect { parties ->
                _uiState.update { it.copy(parties = parties) }
            }
        }
        viewModelScope.launch {
            productDao.observeAll().collect { products ->
                _uiState.update { state ->
                    state.copy(
                        products = products,
                        selectedProductId = state.selectedProductId
                            ?: products.firstOrNull()?.id
                    )
                }
            }
        }
        viewModelScope.launch {
            saleDao.observeRunningTotals(todayEpochDay).collect { totals ->
                _uiState.update {
                    it.copy(
                        todayBags = totals.bags,
                        todayRevenuePaise = totals.revenuePaise,
                        todayCreditPaise = totals.creditGivenPaise
                    )
                }
            }
        }
    }

    fun updatePartySearch(value: String) {
        _uiState.update { it.copy(partySearch = value, partyError = null) }
    }

    fun selectParty(partyId: Long) {
        _uiState.update {
            it.copy(selectedPartyId = partyId, partySearch = "", partyError = null)
        }
        refreshCreditAssessment()
    }

    fun selectProduct(productId: Long) {
        _uiState.update { it.copy(selectedProductId = productId, productError = null) }
    }

    fun updateQuantity(value: String) {
        _uiState.update {
            it.copy(quantityBags = value.filter(Char::isDigit), quantityError = null)
                .syncDefaultPaid()
        }
        refreshCreditAssessment()
    }

    fun updateRate(value: String) {
        _uiState.update {
            it.copy(ratePerBagRupees = value.moneyInput(), rateError = null)
                .syncDefaultPaid()
        }
        refreshCreditAssessment()
    }

    fun updatePaid(value: String) {
        _uiState.update {
            it.copy(
                paidRupees = value.moneyInput(),
                paidWasEdited = true,
                paidError = null
            )
        }
        refreshCreditAssessment()
    }

    fun updatePaymentMode(mode: PaymentMode) {
        _uiState.update { it.copy(paymentMode = mode) }
    }

    fun updateNotes(value: String) {
        _uiState.update { it.copy(notes = value) }
    }

    fun addCustomer(name: String, phone: String) {
        val normalizedName = name.trim()
        if (normalizedName.isEmpty()) {
            _uiState.update { it.copy(partyError = "Enter a customer name.") }
            return
        }
        viewModelScope.launch {
            try {
                val id = partyDao.insert(
                    PartyEntity(
                        name = normalizedName,
                        phone = phone.trim().ifEmpty { null },
                        type = PartyType.CUSTOMER,
                        segment = PartySegment.B2C,
                        creditLimitPaise = 0,
                        isTrusted = false,
                        createdAt = todayEpochDay
                    )
                )
                selectParty(id)
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to add customer", exception)
                _uiState.update {
                    it.copy(partyError = exception.message ?: "Could not add customer.")
                }
            }
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return

        val quantity = state.quantityBags.toIntOrNull()
        val rate = parseRupeesToPaise(state.ratePerBagRupees)
        val total = state.totalPaise
        val paid = state.paidPaise
        val partyId = state.selectedPartyId
        val productId = state.selectedProductId

        val quantityError = if (quantity == null || quantity <= 0) {
            "Enter at least one bag."
        } else null
        val rateError = when {
            rate == null -> "Enter a valid rate."
            rate <= 0 -> "Rate must be greater than zero."
            else -> null
        }
        val paidError = when {
            paid == null -> "Enter a valid paid amount."
            total != null && paid > total -> "Paid amount cannot exceed the total."
            else -> null
        }

        if (partyId == null || productId == null || total == null ||
            quantityError != null || rateError != null || paidError != null
        ) {
            _uiState.update {
                it.copy(
                    partyError = if (partyId == null) "Select a customer." else null,
                    productError = if (productId == null) "Select a product." else null,
                    quantityError = quantityError,
                    rateError = rateError,
                    paidError = paidError,
                    saveError = if (
                        total == null &&
                        quantityError == null &&
                        rateError == null
                    ) {
                        "The total is too large to calculate."
                    } else null
                )
            }
            return
        }
        val validQuantity = checkNotNull(quantity)
        val validRate = checkNotNull(rate)
        _uiState.update { it.copy(isSaving = true, saveError = null) }

        viewModelScope.launch {
            try {
                val latest = _uiState.value
                val finalPaid = latest.paidPaise
                val finalTotal = latest.totalPaise
                if (latest.selectedPartyId != partyId ||
                    latest.selectedProductId != productId ||
                    finalPaid == null || finalTotal == null ||
                    finalPaid > finalTotal
                ) {
                    _uiState.update {
                        it.copy(isSaving = false, paidError = "Review the sale amounts before saving.")
                    }
                    return@launch
                }
                val assessment = creditScorer.assess(partyId, finalTotal - finalPaid)
                if (assessment == null) {
                    _uiState.update {
                        it.copy(isSaving = false, saveError = "Customer is no longer available.")
                    }
                    return@launch
                }
                _uiState.update { it.copy(creditAssessment = assessment) }
                saleDao.insertSale(
                    SaleEntity(
                        date = todayEpochDay,
                        partyId = partyId,
                        productId = productId,
                        qtyBags = validQuantity,
                        ratePerBagPaise = validRate,
                        totalPaise = finalTotal,
                        paidPaise = finalPaid,
                        paymentMode = latest.paymentMode,
                        notes = latest.notes.trim().ifEmpty { null }
                    )
                )
                _uiState.update {
                    SalesEntryUiState(
                        parties = it.parties,
                        products = it.products,
                        selectedProductId = productId,
                        todayBags = it.todayBags,
                        todayRevenuePaise = it.todayRevenuePaise,
                        todayCreditPaise = it.todayCreditPaise,
                        saved = true
                    )
                }
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to save sale", exception)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveError = exception.message ?: "Could not save this sale."
                    )
                }
            } catch (exception: ArithmeticException) {
                Log.e(TAG, "Sale amount overflow", exception)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveError = "The credit balance is too large to calculate."
                    )
                }
            }
        }
    }

    fun dismissSavedMessage() {
        _uiState.update { it.copy(saved = false) }
    }

    private fun refreshCreditAssessment() {
        val current = _uiState.value
        val partyId = current.selectedPartyId
        val credit = current.creditPaise
        if (partyId == null) {
            _uiState.update { it.copy(creditAssessment = null) }
            return
        }
        viewModelScope.launch {
            try {
                val assessment = creditScorer.assess(partyId, credit)
                _uiState.update { state ->
                    if (state.selectedPartyId == partyId && state.creditPaise == credit) {
                        state.copy(creditAssessment = assessment, saveError = null)
                    } else state
                }
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to assess customer credit", exception)
                _uiState.update {
                    it.copy(
                        creditAssessment = null,
                        saveError = "Could not check the customer's credit balance."
                    )
                }
            } catch (exception: ArithmeticException) {
                Log.e(TAG, "Customer credit balance overflow", exception)
                _uiState.update {
                    it.copy(
                        creditAssessment = null,
                        saveError = "The customer's credit balance is too large to calculate."
                    )
                }
            }
        }
    }

    private companion object {
        const val TAG = "SalesEntryViewModel"
    }
}

private fun SalesEntryUiState.syncDefaultPaid(): SalesEntryUiState =
    if (paidWasEdited) this else copy(paidRupees = totalPaise?.let(::paiseToRupeesInput).orEmpty())

private fun String.moneyInput(): String =
    filter { it.isDigit() || it == '.' }.let { input ->
        val dot = input.indexOf('.')
        if (dot < 0) input else input.take(dot + 1) + input.drop(dot + 1).replace(".", "").take(2)
    }

internal fun parseRupeesToPaise(value: String): Long? {
    if (value.isBlank()) return null
    return try {
        BigDecimal(value)
            .movePointRight(2)
            .setScale(0, RoundingMode.UNNECESSARY)
            .longValueExact()
            .takeIf { it >= 0 }
    } catch (_: NumberFormatException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}

internal fun paiseToRupeesInput(paise: Long): String =
    BigDecimal.valueOf(paise, 2).stripTrailingZeros().toPlainString()
