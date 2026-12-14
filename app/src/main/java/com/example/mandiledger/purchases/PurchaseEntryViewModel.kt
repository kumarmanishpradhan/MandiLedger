package com.example.mandiledger.purchases

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.PartyDao
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PartySegment
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.ProductDao
import com.example.mandiledger.core.db.ProductEntity
import com.example.mandiledger.core.db.ProductName
import com.example.mandiledger.core.db.PurchaseDao
import com.example.mandiledger.core.db.PurchaseEntity
import com.example.mandiledger.core.ui.asMoneyInput
import com.example.mandiledger.core.ui.parseRupeesToPaise
import com.example.mandiledger.core.ui.paiseAsInput
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PurchaseEntryUiState(
    val suppliers: List<PartyEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val selectedSupplierId: Long? = null,
    val selectedProductId: Long? = null,
    val supplierSearch: String = "",
    val quantityBags: String = "",
    val bagWeightsKg: List<String> = emptyList(),
    val usesPerKgPricing: Boolean = false,
    val ratePerBagRupees: String = "",
    val paidRupees: String = "",
    val paidWasEdited: Boolean = false,
    val notes: String = "",
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val supplierError: String? = null,
    val productError: String? = null,
    val newProductError: String? = null,
    val quantityError: String? = null,
    val rateError: String? = null,
    val paidError: String? = null,
    val saveError: String? = null
) {
    val filteredSuppliers: List<PartyEntity>
        get() = suppliers.filter {
            it.type == PartyType.SUPPLIER &&
                it.name.contains(supplierSearch.trim(), ignoreCase = true)
        }

    val totalPaise: Long?
        get() {
            val quantity = quantityBags.toIntOrNull() ?: return null
            val rate = parseRupeesToPaise(ratePerBagRupees) ?: return null
            if (quantity <= 0) return null
            return try {
                if (usesPerKgPricing) {
                    val weightGrams = totalWeightGrams ?: return null
                    BigDecimal.valueOf(rate)
                        .multiply(BigDecimal.valueOf(weightGrams))
                        .divide(BigDecimal.valueOf(1_000), 0, RoundingMode.HALF_UP)
                        .longValueExact()
                } else {
                    Math.multiplyExact(quantity.toLong(), rate)
                }
            } catch (_: ArithmeticException) {
                null
            }
        }

    val paidPaise: Long?
        get() = parseRupeesToPaise(paidRupees)

    val bagWeightsGrams: List<Long>?
        get() = bagWeightsKg.map { weight ->
            try {
                BigDecimal(weight).movePointRight(3)
                    .setScale(0, RoundingMode.UNNECESSARY)
                    .longValueExact()
                    .takeIf { it > 0 } ?: return null
            } catch (_: ArithmeticException) {
                return null
            } catch (_: NumberFormatException) {
                return null
            }
        }.takeIf { it.isNotEmpty() && it.size == quantityBags.toIntOrNull() }

    val totalWeightGrams: Long?
        get() = try {
            bagWeightsGrams?.fold(0L) { total, weight -> Math.addExact(total, weight) }
        } catch (_: ArithmeticException) {
            null
        }
}

@HiltViewModel
class PurchaseEntryViewModel @Inject constructor(
    private val partyDao: PartyDao,
    private val productDao: ProductDao,
    private val purchaseDao: PurchaseDao
) : ViewModel() {
    private val todayEpochDay = LocalDate.now().toEpochDay().toInt()
    private val _uiState = MutableStateFlow(PurchaseEntryUiState())
    val uiState: StateFlow<PurchaseEntryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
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
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to initialize purchase products", exception)
                _uiState.update { it.copy(saveError = "Could not load products.") }
            }
        }
        viewModelScope.launch {
            partyDao.observeAll().collect { parties ->
                _uiState.update { it.copy(suppliers = parties) }
            }
        }
        viewModelScope.launch {
            productDao.observeActive().collect { products ->
                _uiState.update {
                    it.copy(
                        products = products,
                        selectedProductId = it.selectedProductId ?: products.firstOrNull()?.id
                    )
                }
            }
        }
    }

    fun updateSupplierSearch(value: String) {
        _uiState.update { it.copy(supplierSearch = value, supplierError = null) }
    }

    fun selectSupplier(id: Long) {
        _uiState.update {
            it.copy(selectedSupplierId = id, supplierSearch = "", supplierError = null)
        }
    }

    fun selectProduct(id: Long) {
        _uiState.update {
            val updated = it.copy(
                selectedProductId = id,
                bagWeightsKg = defaultBagWeights(
                    it.quantityBags.toIntOrNull() ?: 0,
                    it.products.firstOrNull { product -> product.id == id }
                ),
                productError = null
            ).withPricingModeDetected(it.usesPerKgPricing)
            updated.withPricingModeReset(it).syncDefaultPaid()
        }
    }

    fun updateQuantity(value: String) {
        _uiState.update {
            val digits = value.filter(Char::isDigit)
            val requestedQuantity = digits.toIntOrNull()
            val quantity = requestedQuantity?.coerceAtMost(MAX_BAGS_PER_PURCHASE) ?: 0
            val updated = it.copy(
                quantityBags = digits,
                bagWeightsKg = defaultBagWeights(
                    quantity,
                    it.products.firstOrNull { product -> product.id == it.selectedProductId },
                    it.bagWeightsKg
                ),
                quantityError = if (
                    requestedQuantity != null && requestedQuantity > MAX_BAGS_PER_PURCHASE
                ) "A purchase can contain up to $MAX_BAGS_PER_PURCHASE bags."
                else null
            ).withPricingModeDetected(it.usesPerKgPricing)
            updated.withPricingModeReset(it)
                .syncDefaultPaid()
        }
    }

    fun updateBagWeight(index: Int, value: String) {
        _uiState.update {
            val updated = it.copy(
                bagWeightsKg = it.bagWeightsKg.mapIndexed { currentIndex, existing ->
                    if (index == currentIndex) {
                        value.filter { char -> char.isDigit() || char == '.' }
                    } else existing
                },
                quantityError = null
            ).withPricingModeDetected(it.usesPerKgPricing)
            updated.withPricingModeReset(it).syncDefaultPaid()
        }
    }

    fun updateRate(value: String) {
        _uiState.update {
            it.copy(ratePerBagRupees = value.asMoneyInput(), rateError = null).syncDefaultPaid()
        }
    }

    fun updatePaid(value: String) {
        _uiState.update {
            it.copy(paidRupees = value.asMoneyInput(), paidWasEdited = true, paidError = null)
        }
    }

    fun updateNotes(value: String) {
        _uiState.update { it.copy(notes = value) }
    }

    fun addProductVariant(name: String, productName: ProductName) {
        val normalizedName = name.trim()
        if (normalizedName.isEmpty()) {
            _uiState.update { it.copy(newProductError = "Enter a product type name.") }
            return
        }
        viewModelScope.launch {
            try {
                val product = ProductEntity(
                    name = productName,
                    bagWeightKg = if (productName == ProductName.POTATO) 50 else 0,
                    variantName = normalizedName,
                    defaultSoldInKg = productName != ProductName.POTATO
                )
                val id = productDao.insert(product)
                if (id > 0) {
                    selectProduct(id)
                    _uiState.update { it.copy(newProductError = null) }
                } else {
                    _uiState.update {
                        it.copy(newProductError = "This product type already exists.")
                    }
                }
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to add purchase product", exception)
                _uiState.update {
                    it.copy(newProductError = exception.message ?: "Could not add product.")
                }
            }
        }
    }

    fun addSupplier(name: String, phone: String, address: String = "", email: String = "") {
        val normalizedName = name.trim()
        if (normalizedName.isEmpty()) {
            _uiState.update { it.copy(supplierError = "Enter a supplier name.") }
            return
        }
        viewModelScope.launch {
            try {
                val id = partyDao.insert(
                    PartyEntity(
                        name = normalizedName,
                        phone = phone.trim().ifEmpty { null },
                        type = PartyType.SUPPLIER,
                        segment = PartySegment.B2B,
                        creditLimitPaise = 0,
                        isTrusted = false,
                        createdAt = todayEpochDay,
                        address = address.trim().ifEmpty { null },
                        email = email.trim().ifEmpty { null }
                    )
                )
                selectSupplier(id)
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to add supplier", exception)
                _uiState.update {
                    it.copy(supplierError = exception.message ?: "Could not add supplier.")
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
        val totalWeightGrams = state.totalWeightGrams
        val paid = state.paidPaise
        val supplierId = state.selectedSupplierId
        val productId = state.selectedProductId
        val quantityError = if (quantity == null || quantity <= 0) "Enter at least one bag." else null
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
        if (supplierId == null || productId == null || total == null || totalWeightGrams == null ||
            quantityError != null || rateError != null || paidError != null
        ) {
            _uiState.update {
                it.copy(
                    supplierError = if (supplierId == null) "Select a supplier." else null,
                    productError = if (productId == null) "Select a product." else null,
                    quantityError = quantityError,
                    rateError = rateError,
                    paidError = paidError,
                    saveError = if (totalWeightGrams == null && quantityError == null) {
                        "Enter a valid total weight in kilograms."
                    } else if (total == null && quantityError == null && rateError == null) {
                        "The total is too large to calculate."
                    } else null
                )
            }
            return
        }
        val validQuantity = checkNotNull(quantity)
        val validRate = checkNotNull(rate)
        val validTotal = checkNotNull(total)
        val validTotalWeightGrams = checkNotNull(totalWeightGrams)
        val validPaid = checkNotNull(paid)
        _uiState.update { it.copy(isSaving = true, saveError = null) }

        viewModelScope.launch {
            try {
                purchaseDao.insertPurchaseWithBagWeights(
                    PurchaseEntity(
                        date = todayEpochDay,
                        supplierId = supplierId,
                        productId = productId,
                        qtyBags = validQuantity,
                        totalWeightGrams = validTotalWeightGrams,
                        ratePerBagPaise = if (state.usesPerKgPricing) {
                            validTotal / validQuantity
                        } else {
                            validRate
                        },
                        totalPaise = validTotal,
                        paidPaise = validPaid,
                        notes = state.notes.trim().ifEmpty { null }
                    ),
                    checkNotNull(state.bagWeightsGrams)
                )
                _uiState.update {
                    PurchaseEntryUiState(
                        suppliers = it.suppliers,
                        products = it.products,
                        selectedProductId = productId,
                        saved = true
                    )
                }
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to save purchase", exception)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveError = exception.message ?: "Could not save this purchase."
                    )
                }
            }
        }
    }

    fun dismissSavedMessage() {
        _uiState.update { it.copy(saved = false) }
    }

    private fun PurchaseEntryUiState.syncDefaultPaid() =
        if (paidWasEdited) this else copy(paidRupees = totalPaise?.let(::paiseAsInput).orEmpty())

    private fun PurchaseEntryUiState.withPricingModeReset(
        previous: PurchaseEntryUiState
    ) = if (usesPerKgPricing == previous.usesPerKgPricing) {
        this
    } else {
        copy(ratePerBagRupees = "", rateError = null, paidWasEdited = false)
    }

    private fun PurchaseEntryUiState.withPricingModeDetected(fallback: Boolean): PurchaseEntryUiState {
        val weights = bagWeightsGrams
        val perKgPricing = when {
            quantityBags.toIntOrNull() == 0 -> false
            weights == null -> fallback
            else -> weights.distinct().size > 1
        }
        return copy(usesPerKgPricing = perKgPricing)
    }

    private fun defaultBagWeights(
        quantity: Int,
        product: ProductEntity?,
        existing: List<String> = emptyList()
    ): List<String> {
        val defaultKg = product?.bagWeightKg?.takeIf { it > 0 }
            ?: when (product?.name) {
                ProductName.POTATO, ProductName.ONION -> 50
                ProductName.GINGER, ProductName.GARLIC -> 30
                null -> 50
            }
        return List(quantity.coerceIn(0, MAX_BAGS_PER_PURCHASE)) { index ->
            existing.getOrNull(index)?.takeIf(String::isNotBlank) ?: defaultKg.toString()
        }
    }

    private companion object {
        const val MAX_BAGS_PER_PURCHASE = 500
        const val TAG = "PurchaseEntryViewModel"
    }
}
