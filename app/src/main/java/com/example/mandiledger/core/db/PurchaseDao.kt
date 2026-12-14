package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class PurchaseListItem(
    val id: Long,
    val date: Int,
    val supplierId: Long,
    val supplierName: String,
    val supplierPhotoUri: String?,
    val productName: ProductName,
    val variantName: String?,
    val qtyBags: Int,
    val totalWeightGrams: Long,
    val ratePerBagPaise: Long,
    val totalPaise: Long,
    val paidPaise: Long,
    val notes: String?
) {
    val remainingPaise: Long
        get() = (totalPaise - paidPaise).coerceAtLeast(0)
}

@Dao
interface PurchaseDao {
    @Query("SELECT * FROM purchases WHERE isDeleted = 0 ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<PurchaseEntity>>

    @Query(
        """
        SELECT pu.id, pu.date, pu.supplierId, p.name AS supplierName,
            p.photoUri AS supplierPhotoUri, pr.name AS productName, pr.variantName,
            pu.qtyBags, pu.totalWeightGrams, pu.ratePerBagPaise,
            pu.totalPaise, pu.paidPaise, pu.notes
        FROM purchases pu
        JOIN parties p ON p.id = pu.supplierId
        JOIN products pr ON pr.id = pu.productId
        WHERE pu.isDeleted = 0
        ORDER BY pu.date DESC, pu.id DESC
        """
    )
    fun observePurchaseList(): Flow<List<PurchaseListItem>>

    @Query(
        """
        SELECT bagWeights.id, bagWeights.purchaseId, bagWeights.bagNumber, bagWeights.weightGrams
        FROM purchase_bag_weights AS bagWeights
        JOIN purchases pu ON pu.id = bagWeights.purchaseId
        WHERE pu.isDeleted = 0
        ORDER BY bagWeights.purchaseId, bagWeights.bagNumber
        """
    )
    fun observeBagWeights(): Flow<List<PurchaseBagWeightEntity>>

    @Query(
        "SELECT * FROM purchases WHERE supplierId = :partyId AND isDeleted = 0 ORDER BY date, id"
    )
    fun observeForSupplier(partyId: Long): Flow<List<PurchaseEntity>>

    @Transaction
    suspend fun insertPurchase(purchase: PurchaseEntity): Long = insert(purchase)

    @Transaction
    suspend fun insertPurchaseWithBagWeights(
        purchase: PurchaseEntity,
        bagWeightsGrams: List<Long>
    ): Long {
        require(bagWeightsGrams.size == purchase.qtyBags)
        require(bagWeightsGrams.all { it > 0L })
        require(bagWeightsGrams.sum() == purchase.totalWeightGrams)
        val purchaseId = insert(purchase)
        insertBagWeights(
            bagWeightsGrams.mapIndexed { index, weight ->
                PurchaseBagWeightEntity(
                    purchaseId = purchaseId,
                    bagNumber = index + 1,
                    weightGrams = weight
                )
            }
        )
        return purchaseId
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(purchase: PurchaseEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBagWeights(bagWeights: List<PurchaseBagWeightEntity>)
}
