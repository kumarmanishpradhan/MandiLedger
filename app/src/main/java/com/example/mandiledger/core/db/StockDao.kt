package com.example.mandiledger.core.db

import androidx.room.Dao
import androidx.room.Query
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.flow.Flow

data class ProductStock(
    val productId: Long,
    val name: ProductName,
    val variantName: String?,
    val purchasedBags: Long,
    val purchasedWeightGrams: Long,
    val soldWeightGrams: Long,
    val availableWeightGrams: Long,
    val availableBagEquivalentMilli: Long,
    val bagWeightsGramsCsv: String = ""
) {
    val productLabel: String
        get() = variantName ?: name.name.lowercase().replaceFirstChar(Char::uppercase)

    val recordedBagWeightsGrams: List<Long>
        get() = bagWeightsGramsCsv.split(',')
            .mapNotNull(String::toLongOrNull)
            .filter { it > 0 }

    fun bagEquivalentForKilograms(weightKilograms: Long): Long {
        if (purchasedWeightGrams <= 0 || purchasedBags <= 0 || weightKilograms <= 0) return 0
        return BigDecimal.valueOf(weightKilograms)
            .multiply(BigDecimal.valueOf(1_000L))
            .multiply(BigDecimal.valueOf(purchasedBags))
            .multiply(BigDecimal.valueOf(1_000L))
            .divide(BigDecimal.valueOf(purchasedWeightGrams), 0, RoundingMode.DOWN)
            .longValueExact()
    }
}

@Dao
interface StockDao {
    @Query(
        """
        SELECT
            products.id AS productId,
            products.name AS name,
            products.variantName AS variantName,
            COALESCE((SELECT SUM(p.qtyBags) FROM purchases p
                WHERE p.productId = products.id AND p.isDeleted = 0), 0) AS purchasedBags,
            COALESCE((SELECT SUM(p.totalWeightGrams) FROM purchases p
                WHERE p.productId = products.id AND p.isDeleted = 0), 0) AS purchasedWeightGrams,
            COALESCE((SELECT SUM(s.stockWeightGrams) FROM sales s
                WHERE s.productId = products.id AND s.isDeleted = 0), 0) AS soldWeightGrams,
            MAX(0,
                COALESCE((SELECT SUM(p.totalWeightGrams) FROM purchases p
                    WHERE p.productId = products.id AND p.isDeleted = 0), 0)
                - COALESCE((SELECT SUM(s.stockWeightGrams) FROM sales s
                    WHERE s.productId = products.id AND s.isDeleted = 0), 0)
            ) AS availableWeightGrams,
            CASE
                WHEN COALESCE((SELECT SUM(p.totalWeightGrams) FROM purchases p
                    WHERE p.productId = products.id AND p.isDeleted = 0), 0) > 0
                THEN CAST(
                    MAX(0,
                        COALESCE((SELECT SUM(p.totalWeightGrams) FROM purchases p
                            WHERE p.productId = products.id AND p.isDeleted = 0), 0)
                        - COALESCE((SELECT SUM(s.stockWeightGrams) FROM sales s
                            WHERE s.productId = products.id AND s.isDeleted = 0), 0)
                    ) * 1000.0 *
                    COALESCE((SELECT SUM(p.qtyBags) FROM purchases p
                        WHERE p.productId = products.id AND p.isDeleted = 0), 0)
                    / COALESCE((SELECT SUM(p.totalWeightGrams) FROM purchases p
                        WHERE p.productId = products.id AND p.isDeleted = 0), 0)
                    AS INTEGER
                )
                ELSE 0
            END AS availableBagEquivalentMilli,
            COALESCE((
                SELECT GROUP_CONCAT(bag.weightGrams, ',')
                FROM purchase_bag_weights bag
                JOIN purchases purchase ON purchase.id = bag.purchaseId
                WHERE purchase.productId = products.id AND purchase.isDeleted = 0
            ), '') AS bagWeightsGramsCsv
        FROM products
        WHERE products.isDeleted = 0
        ORDER BY products.name, products.variantName
        """
    )
    fun observeAll(): Flow<List<ProductStock>>
}
