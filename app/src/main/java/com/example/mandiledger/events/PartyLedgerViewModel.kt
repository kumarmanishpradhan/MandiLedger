package com.example.mandiledger.events

import android.database.sqlite.SQLiteException
import android.content.Context
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mandiledger.core.db.PartyDao
import com.example.mandiledger.core.db.PartyEntity
import com.example.mandiledger.core.db.PartyType
import com.example.mandiledger.core.db.PaymentDao
import com.example.mandiledger.core.db.PaymentDirection
import com.example.mandiledger.core.db.PaymentEntity
import com.example.mandiledger.core.db.PaymentMode
import com.example.mandiledger.core.db.PurchaseDao
import com.example.mandiledger.core.db.PurchaseEntity
import com.example.mandiledger.core.db.SaleDao
import com.example.mandiledger.core.db.SaleEntity
import com.example.mandiledger.R
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

data class PartyLedgerEntry(
    val recordId: Long,
    val isPayment: Boolean,
    val canEditNotes: Boolean,
    val date: Int,
    val title: String,
    val debitPaise: Long,
    val creditPaise: Long,
    val balancePaise: Long,
    val notes: String?,
    val editHistoryNote: String?
)

data class PartyLedgerUiState(
    val party: PartyEntity? = null,
    val entries: List<PartyLedgerEntry> = emptyList(),
    val balancePaise: Long = 0,
    val isLoading: Boolean = true,
    val isSavingPayment: Boolean = false,
    val paymentError: String? = null,
    val paymentSaved: Boolean = false
)

@HiltViewModel
class PartyLedgerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    partyDao: PartyDao,
    private val saleDao: SaleDao,
    purchaseDao: PurchaseDao,
    private val paymentDao: PaymentDao,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val partyId: Long = checkNotNull(savedStateHandle.get<Long>("partyId"))
    private val _uiState = MutableStateFlow(PartyLedgerUiState())
    val uiState: StateFlow<PartyLedgerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                combine(
                    partyDao.observeAll(),
                    saleDao.observeForParty(partyId),
                    purchaseDao.observeForSupplier(partyId),
                    paymentDao.observeForParty(partyId)
                ) { parties, sales, purchases, payments ->
                    val party = parties.firstOrNull { it.id == partyId }
                    party to buildEntries(party, sales, purchases, payments)
                }.collect { (party, ledger) ->
                    _uiState.update {
                        it.copy(
                            party = party,
                            entries = ledger.first,
                            balancePaise = ledger.second,
                            isLoading = false
                        )
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Failed to load party ledger", exception)
                _uiState.update {
                    it.copy(isLoading = false, paymentError = "Could not load this ledger.")
                }
            }
        }
    }

    fun receivePayment(
        amountPaise: Long,
        mode: PaymentMode,
        notes: String?
    ) {
        val current = _uiState.value
        val party = current.party
        if (current.isSavingPayment) return
        if (party == null || amountPaise <= 0 || amountPaise > current.balancePaise) {
            _uiState.update {
                it.copy(paymentError = "Enter an amount up to the outstanding balance.")
            }
            return
        }

        _uiState.update {
            it.copy(isSavingPayment = true, paymentError = null, paymentSaved = false)
        }
        viewModelScope.launch {
            try {
                paymentDao.recordPaymentFifo(
                    PaymentEntity(
                        date = LocalDate.now().toEpochDay().toInt(),
                        partyId = party.id,
                        amountPaise = amountPaise,
                        direction = if (party.type == PartyType.CUSTOMER) {
                            PaymentDirection.RECEIVED
                        } else {
                            PaymentDirection.PAID
                        },
                        mode = mode,
                        notes = notes?.trim()?.ifEmpty { null }
                    )
                )
                _uiState.update {
                    it.copy(isSavingPayment = false, paymentSaved = true, paymentError = null)
                }
            } catch (exception: IllegalArgumentException) {
                _uiState.update {
                    it.copy(isSavingPayment = false, paymentError = exception.message)
                }
            } catch (exception: SQLiteException) {
                Log.e(TAG, "Failed to record ledger payment", exception)
                _uiState.update {
                    it.copy(
                        isSavingPayment = false,
                        paymentError = exception.message ?: "Could not save payment."
                    )
                }
            }
        }
    }

    fun clearPaymentMessage() {
        _uiState.update { it.copy(paymentSaved = false, paymentError = null) }
    }

    suspend fun softDeletePayment(paymentId: Long) {
        check(paymentDao.softDelete(paymentId) == 1) { "This payment is no longer available." }
    }

    suspend fun undoDeletePayment(paymentId: Long) {
        check(paymentDao.undoSoftDelete(paymentId) == 1) {
            "This payment can no longer be restored."
        }
    }

    suspend fun updatePaymentNotes(paymentId: Long, notes: String?) {
        paymentDao.updateNotesWithHistory(paymentId, notes, LocalDateTime.now().toString())
    }

    suspend fun updateSaleNotes(saleId: Long, notes: String?) {
        saleDao.updateNotesWithHistory(saleId, notes, LocalDateTime.now().toString())
    }

    private fun buildEntries(
        party: PartyEntity?,
        sales: List<SaleEntity>,
        purchases: List<PurchaseEntity>,
        payments: List<PaymentEntity>
    ): Pair<List<PartyLedgerEntry>, Long> {
        if (party == null) return emptyList<PartyLedgerEntry>() to 0L

        val isCustomer = party.type == PartyType.CUSTOMER
        val datedEntries = buildList {
            if (isCustomer) {
                sales.forEach { sale ->
                    add(
                        DatedLedgerEntry(
                            date = sale.date,
                            sortOrder = 0,
                            id = sale.id,
                            isPayment = false,
                            canEditNotes = true,
                            title = context.getString(R.string.sale_title, sale.qtyBags),
                            debitPaise = sale.totalPaise,
                            creditPaise = sale.paidPaise,
                            notes = sale.notes,
                            editHistoryNote = sale.editHistoryNote
                        )
                    )
                }
            } else {
                purchases.forEach { purchase ->
                    add(
                        DatedLedgerEntry(
                            date = purchase.date,
                            sortOrder = 0,
                            id = purchase.id,
                            isPayment = false,
                            canEditNotes = false,
                            title = context.getString(R.string.purchase_title, purchase.qtyBags),
                            debitPaise = purchase.totalPaise,
                            creditPaise = purchase.paidPaise,
                            notes = purchase.notes,
                            editHistoryNote = null
                        )
                    )
                }
            }
            payments
                .filter {
                    if (isCustomer) it.direction == PaymentDirection.RECEIVED
                    else it.direction == PaymentDirection.PAID
                }
                .forEach { payment ->
                    add(payment.toDatedEntry(isCustomer))
                }
        }.sortedWith(
            compareBy<DatedLedgerEntry> { it.date }
                .thenBy { it.sortOrder }
                .thenBy { it.id }
        )

        var balance = party.openingBalancePaise
        val entries = datedEntries.map { entry ->
            balance = Math.addExact(balance, entry.debitPaise)
            balance = Math.subtractExact(balance, entry.creditPaise)
            PartyLedgerEntry(
                recordId = entry.id,
                isPayment = entry.isPayment,
                canEditNotes = entry.canEditNotes,
                date = entry.date,
                title = entry.title,
                debitPaise = entry.debitPaise,
                creditPaise = entry.creditPaise,
                balancePaise = balance,
                notes = entry.notes,
                editHistoryNote = entry.editHistoryNote
            )
        }
        return entries to balance
    }

    private fun PaymentEntity.toDatedEntry(isCustomer: Boolean) = DatedLedgerEntry(
        date = date,
        sortOrder = 1,
        id = id,
        isPayment = true,
        canEditNotes = true,
        title = context.getString(
            if (isCustomer) R.string.payment_received else R.string.payment_made
        ),
        debitPaise = 0,
        creditPaise = amountPaise,
        notes = notes,
        editHistoryNote = editHistoryNote
    )

    private data class DatedLedgerEntry(
        val date: Int,
        val sortOrder: Int,
        val id: Long,
        val isPayment: Boolean,
        val canEditNotes: Boolean,
        val title: String,
        val debitPaise: Long,
        val creditPaise: Long,
        val notes: String?,
        val editHistoryNote: String?
    )

    private companion object {
        const val TAG = "PartyLedgerViewModel"
    }
}
