package com.example.mandiledger.core.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PartyEntity::class,
        ProductEntity::class,
        SaleEntity::class,
        PurchaseEntity::class,
        PaymentEntity::class,
        PaymentAllocationEntity::class,
        ExpenseEntity::class,
        EventEntity::class
    ],
    version = 6,
    exportSchema = true
)
@TypeConverters(MandiLedgerConverters::class)
abstract class MandiLedgerDatabase : RoomDatabase() {
    abstract fun partyDao(): PartyDao
    abstract fun productDao(): ProductDao
    abstract fun saleDao(): SaleDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun paymentDao(): PaymentDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun eventDao(): EventDao
    abstract fun reportDao(): ReportDao
    abstract fun ledgerTotalsDao(): LedgerTotalsDao
    abstract fun exportDao(): ExportDao

    companion object {
        const val VERSION = 6

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE parties RENAME TO parties_legacy")
                db.execSQL(
                    """
                    CREATE TABLE parties (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        phone TEXT,
                        type TEXT NOT NULL,
                        segment TEXT NOT NULL,
                        creditLimitPaise INTEGER NOT NULL,
                        isTrusted INTEGER NOT NULL,
                        openingBalancePaise INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO parties (
                        id, name, phone, type, segment, creditLimitPaise, isTrusted,
                        openingBalancePaise, createdAt
                    )
                    SELECT
                        id, name, phone, 'CUSTOMER', 'B2C', 0, 0,
                        openingBalancePaise, createdEpochDay
                    FROM parties_legacy
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE parties_legacy")
                createLedgerTables(db)
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                deduplicateProducts(db)
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                deduplicateProducts(db)
                db.execSQL(
                    """
                    CREATE TABLE payment_allocations (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        paymentId INTEGER NOT NULL,
                        saleId INTEGER,
                        purchaseId INTEGER,
                        amountPaise INTEGER NOT NULL,
                        FOREIGN KEY(paymentId) REFERENCES payments(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(saleId) REFERENCES sales(id)
                            ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(purchaseId) REFERENCES purchases(id)
                            ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX index_payment_allocations_paymentId ON payment_allocations(paymentId)")
                db.execSQL("CREATE INDEX index_payment_allocations_saleId ON payment_allocations(saleId)")
                db.execSQL("CREATE INDEX index_payment_allocations_purchaseId ON payment_allocations(purchaseId)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE events ADD COLUMN repeatsYearly INTEGER NOT NULL DEFAULT 0"
                )
            }

        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sales ADD COLUMN editHistoryNote TEXT")
                db.execSQL("ALTER TABLE payments ADD COLUMN editHistoryNote TEXT")
            }
        }

        private fun deduplicateProducts(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                UPDATE sales
                SET productId = (
                    SELECT MIN(canonical.id)
                    FROM products duplicate
                    JOIN products canonical ON canonical.name = duplicate.name
                    WHERE duplicate.id = sales.productId
                )
                WHERE productId NOT IN (
                    SELECT MIN(id) FROM products GROUP BY name
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                UPDATE purchases
                SET productId = (
                    SELECT MIN(canonical.id)
                    FROM products duplicate
                    JOIN products canonical ON canonical.name = duplicate.name
                    WHERE duplicate.id = purchases.productId
                )
                WHERE productId NOT IN (
                    SELECT MIN(id) FROM products GROUP BY name
                )
                """.trimIndent()
            )
            db.execSQL(
                "DELETE FROM products WHERE id NOT IN (SELECT MIN(id) FROM products GROUP BY name)"
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_products_name ON products(name)")
        }

        private fun createLedgerTables(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE products (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    bagWeightKg INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE sales (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    partyId INTEGER NOT NULL,
                    productId INTEGER NOT NULL,
                    qtyBags INTEGER NOT NULL,
                    ratePerBagPaise INTEGER NOT NULL,
                    totalPaise INTEGER NOT NULL,
                    paidPaise INTEGER NOT NULL,
                    paymentMode TEXT NOT NULL,
                    notes TEXT,
                    isDeleted INTEGER NOT NULL,
                    FOREIGN KEY(partyId) REFERENCES parties(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX index_sales_date ON sales(date)")
            db.execSQL("CREATE INDEX index_sales_partyId ON sales(partyId)")
            db.execSQL("CREATE INDEX index_sales_productId ON sales(productId)")
            db.execSQL(
                """
                CREATE TABLE purchases (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    supplierId INTEGER NOT NULL,
                    productId INTEGER NOT NULL,
                    qtyBags INTEGER NOT NULL,
                    ratePerBagPaise INTEGER NOT NULL,
                    totalPaise INTEGER NOT NULL,
                    paidPaise INTEGER NOT NULL,
                    notes TEXT,
                    isDeleted INTEGER NOT NULL,
                    FOREIGN KEY(supplierId) REFERENCES parties(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX index_purchases_date ON purchases(date)")
            db.execSQL("CREATE INDEX index_purchases_supplierId ON purchases(supplierId)")
            db.execSQL("CREATE INDEX index_purchases_productId ON purchases(productId)")
            db.execSQL(
                """
                CREATE TABLE payments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    partyId INTEGER NOT NULL,
                    amountPaise INTEGER NOT NULL,
                    direction TEXT NOT NULL,
                    mode TEXT NOT NULL,
                    notes TEXT,
                    isDeleted INTEGER NOT NULL,
                    FOREIGN KEY(partyId) REFERENCES parties(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX index_payments_date ON payments(date)")
            db.execSQL("CREATE INDEX index_payments_partyId ON payments(partyId)")
            db.execSQL(
                """
                CREATE TABLE expenses (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    category TEXT NOT NULL,
                    amountPaise INTEGER NOT NULL,
                    notes TEXT,
                    isDeleted INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX index_expenses_date ON expenses(date)")
            db.execSQL(
                """
                CREATE TABLE events (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    impactNote TEXT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX index_events_date ON events(date)")
        }
    }
}
