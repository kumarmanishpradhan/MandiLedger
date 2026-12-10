package com.example.mandiledger.core.db

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MandiLedgerDatabase =
        Room.databaseBuilder(
            context,
            MandiLedgerDatabase::class.java,
            "mandiledger.db"
        )
            .addMigrations(
                MandiLedgerDatabase.MIGRATION_1_2,
                MandiLedgerDatabase.MIGRATION_2_3,
                MandiLedgerDatabase.MIGRATION_3_4,
                MandiLedgerDatabase.MIGRATION_4_5,
                MandiLedgerDatabase.MIGRATION_5_6
            )
            .build()

    @Provides
    fun providePartyDao(database: MandiLedgerDatabase): PartyDao = database.partyDao()

    @Provides
    fun provideProductDao(database: MandiLedgerDatabase): ProductDao = database.productDao()

    @Provides
    fun provideSaleDao(database: MandiLedgerDatabase): SaleDao = database.saleDao()

    @Provides
    fun providePurchaseDao(database: MandiLedgerDatabase): PurchaseDao = database.purchaseDao()

    @Provides
    fun providePaymentDao(database: MandiLedgerDatabase): PaymentDao = database.paymentDao()

    @Provides
    fun provideExpenseDao(database: MandiLedgerDatabase): ExpenseDao = database.expenseDao()

    @Provides
    fun provideEventDao(database: MandiLedgerDatabase): EventDao = database.eventDao()

    @Provides
    fun provideReportDao(database: MandiLedgerDatabase): ReportDao = database.reportDao()

    @Provides
    fun provideLedgerTotalsDao(database: MandiLedgerDatabase): LedgerTotalsDao =
        database.ledgerTotalsDao()

    @Provides
    fun provideExportDao(database: MandiLedgerDatabase): ExportDao = database.exportDao()
}
