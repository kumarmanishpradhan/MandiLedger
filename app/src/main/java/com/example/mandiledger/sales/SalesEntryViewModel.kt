package com.example.mandiledger.sales

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.PartyDao
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PartySegment
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.PaymentDao
import com.example.mandiledger.core.db.PaymentDirection
import com.example.mandiledger.core.db.PaymentEntity
import com.example.mandiledger.core.db.PaymentMode
import com.example.mandiledger.core.db.ProductDao
import com.example.mandiledger.core.db.ProductEntity
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.core.db.SaleDao
import com.example.mandiledger.core.db.SaleEntity
import com.example.mandiledger.core.db.ProductStock
import com.example.mandiledger.core.db.StockDao
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

data class SaleLineDraft(
    val productId: Long,
    val productName: ProductName,
    val variantName: String?,
    val quantityBags: Int,
    val quantityKg: Int,
    val soldInKg: Boolean,
    val ratePerUnitPaise: Long,
    val totalPaise: Long
)

data class SalesEntryUiState(
    val parties: List<PartyEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val stock: List<ProductStock> = emptyList(),
    val selectedPartyId: Long? = null,
    val selectedPartyOutstandingPaise: Long = 0,
    val selectedProductId: Long? = null,
    val partySearch: String = "",
    val quantityBags: String = "",
    val ratePerBagRupees: String = "",
    val paidRupees: String = "",
    val paidWasEdited: Boolean = false,
    val paymentMode: PaymentMode = PaymentMode.CASH,
    val notes: String = "",
    val potatoSoldInKg: Boolean = false,
    val draftLines: List<SaleLineDraft> = emptyList(),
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
    val saved: Boolean = false,
    val isRecordingPayment: Boolean = false,
    val paymentSaved: Boolean = false,
    val paymentError: String? = null,
    val frequentProducts: List<ProductEntity> = emptyList()
) {
    val filteredParties: List<PartyEntity>
        get() = parties.filter { it.type == PartyType.CUSTOMER && it.name.contains(partySearch.trim(), ignoreCase = true) }

    val draftTotalPaise: Long?
        get() {
            val quantity = quantityBags.toIntOrNull() ?: return null
            val rate = parseRupeesToPaise(ratePerBagRupees) ?: return null
            if (quantity <= 0 || rate < 0) return null
            return try { Math.multiplyExact(quantity.toLong(), rate) } catch (_: ArithmeticException) { null }
        }

    val cartTotalPaise: Long
        get() = draftLines.sumOf { it.totalPaise }

    val paidPaise: Long?
        get() = parseRupeesToPaise(paidRupees)

    val creditPaise: Long
        get() = ((cartTotalPaise + (draftTotalPaise ?: 0L)) - (paidPaise ?: 0L)).coerceAtLeast(0L)

    val totalPaise: Long?
        get() = (cartTotalPaise + (draftTotalPaise ?: 0L)).takeIf { cartTotalPaise > 0L || draftTotalPaise != null }
}

@HiltViewModel
class SalesEntryViewModel @Inject constructor(
    private val partyDao: PartyDao,
    private val productDao: ProductDao,
    private val saleDao: SaleDao,
    private val stockDao: StockDao,
    private val paymentDao: PaymentDao,
    private val creditScorer: CreditScorer
) : ViewModel() {
    private val todayEpochDay = LocalDate.now().toEpochDay().toInt()
    private val _uiState = MutableStateFlow(SalesEntryUiState())
    val uiState: StateFlow<SalesEntryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            ProductName.entries.forEach { name ->
                if (productDao.countBaseForName(name) == 0) {
                    productDao.insert(
                        ProductEntity(
                            name = name,
                            bagWeightKg = if (name == ProductName.POTATO) 50 else 0,
                            defaultSoldInKg = name != ProductName.POTATO
                        )
                    )
                }
            }
        }
        viewModelScope.launch { partyDao.observeAll().collect { parties -> _uiState.update { it.copy(parties = parties) } } }
        viewModelScope.launch {
            combine(
                productDao.observeActive(),
                saleDao.observeTopProducts(),
                stockDao.observeAll()
            ) { products, frequent, stock ->
                Triple(products, frequent.map { it.productId }, stock)
            }.collect { (allProducts, frequentIds, stock) ->
                _uiState.update { state ->
                    val availableIds = stock.filter { it.availableWeightGrams > 0 }
                        .map { it.productId }.toSet()
                    val products = allProducts.filter { it.id in availableIds }
                    val selectedId = state.selectedProductId?.takeIf { id ->
                        products.any { it.id == id }
                    } ?: products.firstOrNull()?.id
                    val productsById = products.associateBy { it.id }
                    state.copy(
                        products = products,
                        stock = stock.filter { it.availableWeightGrams > 0 },
                        selectedProductId = selectedId,
                        frequentProducts = frequentIds.mapNotNull(productsById::get).take(4)
                    )
                }
            }
        }
        viewModelScope.launch {
            saleDao.observeRunningTotals(todayEpochDay).collect { totals ->
                _uiState.update { it.copy(todayBags = totals.bags, todayRevenuePaise = totals.revenuePaise, todayCreditPaise = totals.creditGivenPaise) }
            }
        }
    }

    fun updatePartySearch(value: String) = _uiState.update { it.copy(partySearch = value, partyError = null) }

    fun selectParty(partyId: Long) {
        _uiState.update {
            it.copy(
                selectedPartyId = partyId,
                selectedPartyOutstandingPaise = 0,
                partySearch = "",
                partyError = null,
                paymentError = null
            )
        }
        refreshCreditAssessment()
        refreshPartyOutstanding(partyId)
    }

    fun selectProduct(productId: Long) {
        val product = _uiState.value.products.firstOrNull { it.id == productId } ?: return
        val soldInKg = if (product.name == ProductName.POTATO) product.defaultSoldInKg else true
        _uiState.update {
            it.copy(
                selectedProductId = productId,
                potatoSoldInKg = soldInKg,
                ratePerBagRupees = if (product.defaultRatePaise > 0) paiseToRupeesInput(product.defaultRatePaise) else it.ratePerBagRupees,
                productError = null,
                rateError = null
            ).syncPaid()
        }
    }

    fun setPotatoSoldInKg(soldInKg: Boolean) = _uiState.update { it.copy(potatoSoldInKg = soldInKg) }

    fun updateQuantity(value: String) = _uiState.update { it.copy(quantityBags = value.filter(Char::isDigit), quantityError = null).syncPaid() }

    fun updateRate(value: String) = _uiState.update { it.copy(ratePerBagRupees = value.moneyInput(), rateError = null).syncPaid() }

    fun updatePaid(value: String) = _uiState.update { it.copy(paidRupees = value.moneyInput(), paidWasEdited = true, paidError = null) }

    fun updatePaymentMode(mode: PaymentMode) = _uiState.update { it.copy(paymentMode = mode) }
    fun updateNotes(value: String) = _uiState.update { it.copy(notes = value) }

    fun recordDuePayment(amountRupees: String, mode: PaymentMode, notes: String = "") {
        val state = _uiState.value
        val partyId = state.selectedPartyId
        val amountPaise = parseRupeesToPaise(amountRupees)
        if (state.isRecordingPayment) return
        if (partyId == null) {
            _uiState.update { it.copy(paymentError = "Select a customer first.") }
            return
        }
        if (amountPaise == null || amountPaise <= 0) {
            _uiState.update { it.copy(paymentError = "Enter a valid payment amount.") }
            return
        }
        if (amountPaise > state.selectedPartyOutstandingPaise) {
            _uiState.update { it.copy(paymentError = "Payment cannot exceed the current due.") }
            return
        }
        _uiState.update { it.copy(isRecordingPayment = true, paymentError = null, paymentSaved = false) }
        viewModelScope.launch {
            try {
                paymentDao.recordPaymentFifo(
                    PaymentEntity(
                        date = todayEpochDay,
                        partyId = partyId,
                        amountPaise = amountPaise,
                        direction = PaymentDirection.RECEIVED,
                        mode = mode,
                        notes = notes.trim().ifEmpty { null }
                    )
                )
                _uiState.update { it.copy(isRecordingPayment = false, paymentSaved = true) }
                refreshPartyOutstanding(partyId)
            } catch (exception: IllegalArgumentException) {
                _uiState.update {
                    it.copy(isRecordingPayment = false, paymentError = exception.message)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Failed to record customer due payment", exception)
                _uiState.update {
                    it.copy(
                        isRecordingPayment = false,
                        paymentError = exception.message ?: "Could not record this payment."
                    )
                }
            }
        }
    }

    fun dismissPaymentMessage() = _uiState.update {
        it.copy(paymentSaved = false, paymentError = null)
    }

    fun addDraftLine() {
        val state = _uiState.value
        val product = state.products.firstOrNull { it.id == state.selectedProductId } ?: run {
            _uiState.update { it.copy(productError = "Select a product") }; return
        }
        val quantity = state.quantityBags.toIntOrNull()
        val rate = parseRupeesToPaise(state.ratePerBagRupees)
        if (quantity == null || quantity <= 0) { _uiState.update { it.copy(quantityError = "Enter a quantity") }; return }
        if (rate == null || rate <= 0) { _uiState.update { it.copy(rateError = "Enter a valid rate") }; return }
        val total = try { Math.multiplyExact(quantity.toLong(), rate) } catch (_: ArithmeticException) { null }
        if (total == null) { _uiState.update { it.copy(saveError = "The line total is too large") }; return }
        val soldInKg = product.name != ProductName.POTATO || state.potatoSoldInKg
        val line = SaleLineDraft(product.id, product.name, product.variantName, if (soldInKg) 0 else quantity, if (soldInKg) quantity else 0, soldInKg, rate, total)
        _uiState.update {
            val lines = it.draftLines + line
            it.copy(
                draftLines = lines,
                quantityBags = "",
                ratePerBagRupees = it.ratePerBagRupees,
                quantityError = null,
                rateError = null,
                paidWasEdited = false
            ).syncPaid()
        }
    }

    fun removeDraftLine(index: Int) = _uiState.update { it.copy(draftLines = it.draftLines.filterIndexed { i, _ -> i != index }).syncPaid() }

    fun addCustomer(name: String, phone: String, address: String = "", email: String = "") {
        val normalizedName = name.trim()
        if (normalizedName.isEmpty()) { _uiState.update { it.copy(partyError = "Enter a customer name") }; return }
        viewModelScope.launch {
            try {
                if (partyDao.countCustomersNamed(normalizedName) > 0) {
                    _uiState.update { it.copy(partyError = "A customer with this name already exists") }
                    return@launch
                }
                val id = partyDao.insert(
                    PartyEntity(
                        name = normalizedName,
                        phone = phone.trim().ifEmpty { null },
                        type = PartyType.CUSTOMER,
                        segment = PartySegment.B2C,
                        creditLimitPaise = 0,
                        isTrusted = false,
                        createdAt = todayEpochDay,
                        address = address.trim().ifEmpty { null },
                        email = email.trim().ifEmpty { null }
                    )
                )
                selectParty(id)
            } catch (exception: SQLiteException) {
                _uiState.update { it.copy(partyError = exception.message ?: "Could not add customer") }
            }
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return
        if (state.selectedPartyId == null) { _uiState.update { it.copy(partyError = "Select a customer") }; return }
        if (state.draftLines.isEmpty()) { _uiState.update { it.copy(saveError = "Add at least one product line") }; return }
        val paid = state.paidPaise
        val total = state.cartTotalPaise
        if (paid == null) { _uiState.update { it.copy(paidError = "Enter a valid paid amount") }; return }
        if (paid > total) { _uiState.update { it.copy(paidError = "Paid amount cannot exceed the total") }; return }
        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                val lines = state.draftLines.map { line -> SaleEntity(date = todayEpochDay, partyId = state.selectedPartyId, productId = line.productId, qtyBags = line.quantityBags, qtyKg = line.quantityKg, soldInKg = line.soldInKg, ratePerBagPaise = line.ratePerUnitPaise, totalPaise = line.totalPaise, paidPaise = 0L, paymentMode = state.paymentMode, notes = state.notes.trim().ifEmpty { null }) }
                val assessment = creditScorer.assess(state.selectedPartyId, total - paid)
                if (assessment == null) { _uiState.update { it.copy(isSaving = false, saveError = "Customer is no longer available") }; return@launch }
                saleDao.insertSaleLines(lines, paid)
                _uiState.update {
                    SalesEntryUiState(
                        parties = it.parties,
                        products = it.products,
                        stock = it.stock,
                        todayBags = it.todayBags,
                        todayRevenuePaise = it.todayRevenuePaise,
                        todayCreditPaise = it.todayCreditPaise,
                        frequentProducts = it.frequentProducts,
                        saved = true
                    )
                }
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to save sale", exception)
                _uiState.update { it.copy(isSaving = false, saveError = exception.message ?: "Could not save this sale") }
            } catch (exception: IllegalArgumentException) {
                _uiState.update {
                it.copy(isSaving = false, saveError = exception.message ?: "Could not save this sale")
                }
            } catch (exception: ArithmeticException) {
                _uiState.update { it.copy(isSaving = false, saveError = "The sale total is too large") }
            }
        }
    }

    fun dismissSavedMessage() = _uiState.update { it.copy(saved = false) }

    private fun refreshCreditAssessment() {
        val state = _uiState.value
        val partyId = state.selectedPartyId ?: return
        viewModelScope.launch {
            try {
                val assessment = creditScorer.assess(partyId, state.creditPaise)
                _uiState.update { if (it.selectedPartyId == partyId) it.copy(creditAssessment = assessment, saveError = null) else it }
            } catch (_: SQLiteException) {
                _uiState.update { it.copy(creditAssessment = null, saveError = "Could not check the customer's credit balance") }
            }
        }
    }

    private fun refreshPartyOutstanding(partyId: Long) {
        viewModelScope.launch {
            try {
                val outstanding = partyDao.outstandingBalancePaise(partyId) ?: 0L
                _uiState.update {
                    if (it.selectedPartyId == partyId) {
                        it.copy(selectedPartyOutstandingPaise = outstanding.coerceAtLeast(0))
                    } else it
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Failed to load customer outstanding balance", exception)
                _uiState.update {
                    if (it.selectedPartyId == partyId) {
                        it.copy(partyError = "Could not load this customer's due balance.")
                    } else it
                }
            }
        }
    }

    private companion object { const val TAG = "SalesEntryViewModel" }
}

private fun SalesEntryUiState.syncPaid(): SalesEntryUiState {
    val total = cartTotalPaise + (draftTotalPaise ?: 0L)
    return if (paidWasEdited) this else copy(paidRupees = if (total > 0) paiseToRupeesInput(total) else "")
}

private fun String.moneyInput(): String = filter { it.isDigit() || it == '.' }.let { input ->
    val dot = input.indexOf('.')
    if (dot < 0) input else input.take(dot + 1) + input.drop(dot + 1).replace(".", "").take(2)
}

internal fun normalizeMoneyFilterInput(value: String): String =
    value.filter { it.isDigit() || it == '.' }.let { input ->
        val dot = input.indexOf('.')
        if (dot < 0) input else input.take(dot + 1) + input.drop(dot + 1).replace(".", "").take(2)
    }

internal fun parseOptionalRupeesToPaise(value: String): Long? =
    value.trim().takeIf(String::isNotEmpty)?.let(::parseRupeesToPaise)

internal fun parseRupeesToPaise(value: String): Long? {
    if (value.isBlank()) return null
    return try {
        BigDecimal(value).movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact().takeIf { it >= 0 }
    } catch (_: NumberFormatException) { null } catch (_: ArithmeticException) { null }
}

internal fun paiseToRupeesInput(paise: Long): String = BigDecimal.valueOf(paise, 2).stripTrailingZeros().toPlainString()
