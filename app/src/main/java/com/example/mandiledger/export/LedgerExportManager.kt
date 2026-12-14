package com.example.mandiledger.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.mandiledger.core.db.ExportDao
import com.example.mandiledger.core.db.MandiLedgerDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class LedgerExportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val exportDao: ExportDao,
    private val database: MandiLedgerDatabase
) {
    suspend fun createCsvArchive(startEpochDay: Int, endEpochDay: Int): File =
        withContext(Dispatchers.IO) {
            require(startEpochDay <= endEpochDay) { "Invalid export date range." }
            val exportDirectory = File(context.cacheDir, "exports")
            check(exportDirectory.exists() || exportDirectory.mkdirs()) {
                "Could not create the export directory."
            }
            val workDirectory = File(exportDirectory, "work-${System.nanoTime()}")
            check(workDirectory.mkdirs()) { "Could not create temporary export files." }
            try {
                writeSales(File(workDirectory, "sales.csv"), startEpochDay, endEpochDay)
                writeSalesSummary(File(workDirectory, "sales_summary.csv"), startEpochDay, endEpochDay)
                writeCustomerCredits(File(workDirectory, "customer_credits.csv"))
                writeSupplierPayables(File(workDirectory, "supplier_payables.csv"))
                writePurchases(File(workDirectory, "purchases.csv"), startEpochDay, endEpochDay)
                writePayments(File(workDirectory, "payments.csv"), startEpochDay, endEpochDay)
                writeExpenses(File(workDirectory, "expenses.csv"), startEpochDay, endEpochDay)
                writeEvents(File(workDirectory, "events.csv"), startEpochDay, endEpochDay)
                writeParties(File(workDirectory, "parties.csv"))
                writeMlDataset(File(workDirectory, "ml_dataset.csv"), startEpochDay, endEpochDay)

                val archive = File(
                    exportDirectory,
                    "mandiledger-export-$startEpochDay-$endEpochDay.zip"
                )
                ZipOutputStream(FileOutputStream(archive)).use { zip ->
                    CSV_FILE_NAMES.forEach { name ->
                        zip.putNextEntry(ZipEntry(name))
                        File(workDirectory, name).inputStream().use { input -> input.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
                archive
            } finally {
                workDirectory.listFiles()?.forEach(File::delete)
                workDirectory.delete()
            }
        }

    fun shareUri(file: File): Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )

    suspend fun createDatabaseBackup(destination: Uri) = withContext(Dispatchers.IO) {
        checkpointDatabase()
        val source = context.getDatabasePath(DATABASE_NAME)
        check(source.isFile) { "The database file is unavailable." }
        context.contentResolver.openOutputStream(destination, "w")?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        } ?: error("Could not write the backup destination.")
    }

    suspend fun createExternalDatabaseBackup(): File = withContext(Dispatchers.IO) {
        val externalFiles = context.getExternalFilesDir(null)
            ?: error("App external storage is currently unavailable.")
        val backupDirectory = File(externalFiles, BACKUP_DIRECTORY)
        check(backupDirectory.exists() || backupDirectory.mkdirs()) {
            "Could not create the backup directory."
        }

        checkpointDatabase()
        val source = context.getDatabasePath(DATABASE_NAME)
        check(source.isFile) { "The database file is unavailable." }
        val timestamp = System.currentTimeMillis()
        val backup = File(backupDirectory, "$BACKUP_FILE_PREFIX$timestamp.db")
        val temporary = File(backupDirectory, ".$BACKUP_FILE_PREFIX$timestamp.tmp")
        try {
            source.inputStream().use { input ->
                temporary.outputStream().use { output -> input.copyTo(output) }
            }
            validateBackup(temporary)
            check(temporary.renameTo(backup)) { "Could not finalize the database backup." }
            pruneOldBackups(backupDirectory)
            check(
                context.getSharedPreferences(BACKUP_PREFERENCES, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(LAST_BACKUP_TIMESTAMP, timestamp)
                    .commit()
            ) { "The backup was created, but its timestamp could not be saved." }
            backup
        } finally {
            temporary.delete()
        }
    }

    fun lastBackupTimestamp(): Long? =
        context.getSharedPreferences(BACKUP_PREFERENCES, Context.MODE_PRIVATE)
            .getLong(LAST_BACKUP_TIMESTAMP, 0L)
            .takeIf { it > 0L }

    suspend fun restoreDatabaseBackup(source: Uri) = withContext(Dispatchers.IO) {
        val databaseDirectory = context.getDatabasePath(DATABASE_NAME).parentFile
            ?: error("The database directory is unavailable.")
        check(databaseDirectory.exists() || databaseDirectory.mkdirs()) {
            "Could not access the database directory."
        }
        val suffix = System.nanoTime()
        val staged = File(databaseDirectory, "$DATABASE_NAME.restore-$suffix")
        val previous = File(databaseDirectory, "$DATABASE_NAME.previous-$suffix")
        var restoreCommitted = false
        try {
            context.contentResolver.openInputStream(source)?.use { input ->
                staged.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Could not read the selected backup.")
            validateBackup(staged)

            checkpointDatabase()
            database.close()
            val liveDatabase = context.getDatabasePath(DATABASE_NAME)
            File(liveDatabase.path + "-wal").delete()
            File(liveDatabase.path + "-shm").delete()
            check(!liveDatabase.exists() || liveDatabase.renameTo(previous)) {
                "Could not preserve the current database before restore."
            }
            if (!staged.renameTo(liveDatabase)) {
                previous.renameTo(liveDatabase)
                error("Could not install the restored database.")
            }
            restoreCommitted = true
        } catch (exception: Exception) {
            if (previous.exists() && !context.getDatabasePath(DATABASE_NAME).exists()) {
                previous.renameTo(context.getDatabasePath(DATABASE_NAME))
            }
            throw exception
        } finally {
            staged.delete()
            if (restoreCommitted) previous.delete()
        }
    }

    private fun checkpointDatabase() {
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
            check(cursor.moveToFirst() && cursor.getInt(0) == 0) {
                "Could not checkpoint the database before copying it."
            }
        }
    }

    private fun pruneOldBackups(directory: File) {
        val backups = directory.listFiles { file ->
            file.isFile &&
                file.name.startsWith(BACKUP_FILE_PREFIX) &&
                file.extension == "db"
        }?.sortedByDescending(File::lastModified)
            ?: error("Could not list existing database backups.")
        backups.drop(MAX_EXTERNAL_BACKUPS).forEach { oldBackup ->
            check(oldBackup.delete()) {
                "Could not remove an expired database backup: ${oldBackup.name}"
            }
        }
    }

    private fun validateBackup(file: File) {
        val backup = android.database.sqlite.SQLiteDatabase.openDatabase(
            file.path,
            null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY
        )
        backup.use { sqlite ->
            sqlite.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                check(cursor.moveToFirst() && cursor.getString(0) == "ok") {
                    "The selected file is not a valid SQLite database."
                }
            }
            check(sqlite.version == MandiLedgerDatabase.VERSION) {
                "Backup version ${sqlite.version} is not supported; expected ${MandiLedgerDatabase.VERSION}."
            }
            sqlite.rawQuery("PRAGMA foreign_key_check", null).use { cursor ->
                check(!cursor.moveToFirst()) { "The backup contains broken database references." }
            }
            sqlite.rawQuery(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN " +
                    "('parties', 'products', 'sales', 'purchases', 'payments', " +
                    "'payment_allocations', 'expenses', 'events')",
                null
            ).use { cursor ->
                check(cursor.moveToFirst() && cursor.getInt(0) == REQUIRED_TABLE_COUNT) {
                    "The selected file is not a complete MandiLedger backup."
                }
            }
        }
    }

    private suspend fun writeSales(file: File, start: Int, end: Int) =
        writeCsv(file, "sales", listOf(
            "id", "date", "party_id", "party_name", "segment", "product", "qty_bags",
            "rate_paise", "total_paise", "paid_paise", "payment_mode", "notes", "is_deleted",
            "edit_history_note", "discount_paise", "discount_date"
        ), version = 2) {
            exportDao.sales(start, end).forEach { row ->
                this.row(
                    row.id, row.date, row.partyId, row.partyName, row.segment, row.product,
                    row.qtyBags, row.ratePerBagPaise, row.totalPaise, row.paidPaise,
                    row.paymentMode, row.notes, row.isDeleted.asCsvBoolean(), row.editHistoryNote,
                    row.discountPaise, row.discountDate
                )
            }
        }

    private suspend fun writeSalesSummary(file: File, start: Int, end: Int) =
        writeCsv(file, "sales_summary", listOf(
            "period_start", "period_end", "sales_count", "gross_sales_paise",
            "discount_paise", "net_sales_paise"
        )) {
            val summary = exportDao.salesSummary(start, end)
            row(
                LocalDate.ofEpochDay(start.toLong()),
                LocalDate.ofEpochDay(end.toLong()),
                summary.saleCount,
                summary.totalSalesPaise,
                summary.discountPaise,
                summary.totalSalesPaise - summary.discountPaise
            )
        }

    private suspend fun writeCustomerCredits(file: File) =
        writeCsv(file, "customer_credits_current", listOf(
            "party_id", "customer_name", "phone", "current_outstanding_paise"
        )) {
            exportDao.customersWithOutstandingCredit().forEach { party ->
                row(party.partyId, party.name, party.phone, party.outstandingPaise)
            }
        }

    private suspend fun writeSupplierPayables(file: File) =
        writeCsv(file, "supplier_payables_current", listOf(
            "party_id", "supplier_name", "phone", "current_outstanding_paise"
        )) {
            exportDao.suppliersWithOutstandingPayables().forEach { party ->
                row(party.partyId, party.name, party.phone, party.outstandingPaise)
            }
        }

    private suspend fun writePurchases(file: File, start: Int, end: Int) =
        writeCsv(file, "purchases", listOf(
            "id", "date", "supplier_id", "supplier_name", "product", "qty_bags",
            "rate_paise", "total_paise", "paid_paise", "notes", "is_deleted"
        )) {
            exportDao.purchases(start, end).forEach { row ->
                this.row(
                    row.id, row.date, row.supplierId, row.supplierName, row.product, row.qtyBags,
                    row.ratePerBagPaise, row.totalPaise, row.paidPaise, row.notes,
                    row.isDeleted.asCsvBoolean()
                )
            }
        }

    private suspend fun writePayments(file: File, start: Int, end: Int) =
        writeCsv(file, "payments", listOf(
            "id", "date", "party_id", "party_name", "amount_paise", "direction",
            "mode", "notes", "is_deleted", "edit_history_note"
        )) {
            exportDao.payments(start, end).forEach { row ->
                this.row(
                    row.id, row.date, row.partyId, row.partyName, row.amountPaise,
                    row.direction, row.mode, row.notes, row.isDeleted.asCsvBoolean(),
                    row.editHistoryNote
                )
            }
        }

    private suspend fun writeExpenses(file: File, start: Int, end: Int) =
        writeCsv(file, "expenses", listOf(
            "id", "date", "category", "amount_paise", "notes", "is_deleted"
        )) {
            exportDao.expenses(start, end).forEach { row ->
                this.row(row.id, row.date, row.category, row.amountPaise, row.notes, row.isDeleted.asCsvBoolean())
            }
        }

    private suspend fun writeEvents(file: File, start: Int, end: Int) =
        writeCsv(file, "events", listOf(
            "id", "date", "name", "type", "impact_note", "repeats_yearly"
        )) {
            exportDao.events(start, end).forEach { row ->
                this.row(
                    row.id, row.date, row.name, row.type, row.impactNote,
                    row.repeatsYearly.asCsvBoolean()
                )
            }
        }

    private suspend fun writeParties(file: File) =
        writeCsv(file, "parties", listOf(
            "id", "name", "phone", "address", "email", "type", "segment", "credit_limit_paise",
            "trusted", "opening_balance_paise", "created_at"
        )) {
            exportDao.parties().forEach { row ->
                this.row(
                    row.id, row.name, row.phone, row.address, row.email, row.type, row.segment, row.creditLimitPaise,
                    row.isTrusted.asCsvBoolean(), row.openingBalancePaise, row.createdAt
                )
            }
        }

    private suspend fun writeMlDataset(file: File, start: Int, end: Int) =
        writeCsv(file, "ml_dataset", listOf(
            "date", "day_of_week", "month", "is_event", "event_type", "party_id",
            "segment", "product", "qty_bags", "rate", "total", "paid", "credit_given",
            "days_to_full_payment", "party_prior_outstanding", "party_prior_late_payments",
            "party_avg_monthly_bags", "party_age_days"
        )) {
            exportDao.mlDataset(start, end).forEach { row ->
                this.row(
                    row.date, row.dayOfWeek, row.month, row.isEvent.asCsvBoolean(), row.eventType,
                    row.partyId, row.segment, row.product, row.qtyBags, row.ratePaise,
                    row.totalPaise, row.paidPaise, row.creditGivenPaise,
                    row.daysToFullPayment, row.partyPriorOutstandingPaise,
                    row.partyPriorLatePayments, row.partyAvgMonthlyBags, row.partyAgeDays
                )
            }
        }

    private suspend fun writeCsv(
        file: File,
        dataset: String,
        columns: List<String>,
        version: Int = 1,
        rows: suspend CsvWriter.() -> Unit
    ) {
        OutputStreamWriter(file.outputStream(), StandardCharsets.UTF_8).buffered().use { writer ->
            val csv = CsvWriter(writer)
            csv.versionedHeader(dataset, columns, version)
            rows(csv)
        }
    }

    private fun Boolean.asCsvBoolean(): Int = if (this) 1 else 0

    private companion object {
        const val DATABASE_NAME = "mandiledger.db"
        const val BACKUP_DIRECTORY = "backups"
        const val BACKUP_FILE_PREFIX = "mandiledger-backup-"
        const val BACKUP_PREFERENCES = "database_backups"
        const val LAST_BACKUP_TIMESTAMP = "last_backup_timestamp"
        const val MAX_EXTERNAL_BACKUPS = 14
        const val REQUIRED_TABLE_COUNT = 8
        val CSV_FILE_NAMES = listOf(
            "sales.csv",
            "sales_summary.csv",
            "customer_credits.csv",
            "supplier_payables.csv",
            "purchases.csv",
            "payments.csv",
            "expenses.csv",
            "events.csv",
            "parties.csv",
            "ml_dataset.csv"
        )
    }
}
