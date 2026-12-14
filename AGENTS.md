# AGENTS.md

## Project overview

- MandiLedger is an offline-only Android app for potato/onion wholesale accounting.
- The Android module is `:app`; package namespace and application ID are `com.example.mandiledger`.
- Stack: Kotlin, Jetpack Compose/Material 3, MVVM, Hilt, Room, Navigation Compose, Coroutines/Flow, and WorkManager.
- The manifest has no internet permission. Do not add network APIs or dependencies unless the requirement explicitly changes the offline-only design.

## Essential commands

Run commands from the project root:

- `./gradlew assembleDebug` — build the debug APK.
- `./gradlew testDebugUnitTest` — run JVM unit tests.
- `./gradlew connectedDebugAndroidTest` — run instrumentation tests on a connected device/emulator.
- `./gradlew lintDebug` — run Android lint.

On Windows PowerShell, `./gradlew.bat` may be clearer: `./gradlew.bat testDebugUnitTest`.

## Code layout

- Feature packages live under `app/src/main/java/com/example/mandiledger/`:
  - `sales/`, `purchases/`, `expenses/`, `events/`, `reports/`, `export/`, `settings/`.
- Shared database code is under `core/db/`.
- Shared Compose/theme/navigation code is under `core/ui/` and `core/ui/theme/`.
- Navigation routes are centralized in `core/ui/theme/Routes.kt`; update `MandiLedgerApp.kt` when adding a destination.
- The Room database is `mandiledger.db`, and all database versions/migrations are in `core/db/MandiLedgerDatabase.kt`.

## Architecture and state

- Use MVVM with `@HiltViewModel` classes under each feature package.
- Expose read-only `StateFlow<UiState>` from `_uiState: MutableStateFlow<UiState>`; screens collect it with Compose lifecycle APIs and call ViewModel functions for events.
- Collect Room `Flow` results in `viewModelScope` and copy new values into the feature `UiState`. Examples: `SalesEntryViewModel`, `LedgerViewModel`, and `ReportsViewModel`.
- Inject DAOs directly into ViewModels through Hilt-provided DAO bindings in `core/db/DatabaseModule.kt`.
- Keep Compose screens event-oriented: pass callbacks and navigate through `MandiLedgerApp.kt` rather than introducing a second navigation system.

## Data conventions

- Store money as `Long` paise in entities and UI state. Do not introduce `Double` or `Float` money fields.
- Parse rupee input at the UI/business boundary using exact conversion such as `parseRupeesToPaise()` in `sales/SalesEntryViewModel.kt`; represent persisted values in paise.
- Store dates as epoch-day `Int` in Room entities and queries. Do not switch new ledger dates to `java.time` entity fields.
- Keep soft-deleted rows and date filtering visible in DAO queries when appropriate; existing entities use `isDeleted`, and most ledger reads explicitly exclude deleted records.
- Every multi-table write must use Room `@Transaction`. Examples include FIFO payment allocation in `PaymentDao.recordPaymentFifo()` and ledger/report/export operations in the DAO files.
- When changing the Room schema, increment the database version and add a migration in `MandiLedgerDatabase.kt`; also update `app/schemas/` export schemas and `DatabaseModule.kt` migration registration.
- Preserve existing party/sale/purchase/payment semantics, including payment allocations and edit-history notes. `PaymentDao.recordPaymentFifo()` is the example to follow for allocation behavior.

## Hilt, settings, and background work

- The application class is `MandiLedgerApplication`; it initializes Hilt WorkManager and schedules the nightly backup.
- `DatabaseBackupWorker` uses `@HiltWorker`/assisted injection and `LedgerExportManager` for backup work.
- Do not call `WorkManager.initialize` outside the application setup.
- App preferences use `AppPreferencesRepository` and SharedPreferences-backed `StateFlow`. Supported languages are English, Hindi, and Odia; theme values are `SYSTEM`, `LIGHT`, and `DARK`.
- App lock behavior is centralized in `core/ui/AppLockGate.kt` and `settings/AppLockAuthenticator.kt`; keep lifecycle locking behavior intact.

## Export and localization

- CSV export and database backup/restore live in `export/LedgerExportManager.kt`; CSV row escaping is implemented in `export/CsvWriter.kt`.
- Database backups are named `mandiledger-backup-<timestamp>.db` under app external-files storage and restore validation is database-version/integrity-aware.
- User-visible strings must be resource-backed. Update all locale sets when adding text: `res/values/`, `res/values-hi/`, and `res/values-or/`.

## Testing

- JVM tests live in `app/src/test/java/com/example/mandiledger/`:
  - money parsing/credit behavior: `SalesMoneyTest.kt`
  - FIFO settlement: `FifoSettlementTest.kt`
  - CSV formatting: `CsvWriterTest.kt`
- Instrumentation tests live in `app/src/androidTest/java/com/example/mandiledger/` and use an in-memory Room database for DAO/transaction/migration tests.
- Follow `LedgerDaoTest.kt` for Room test setup (`Room.inMemoryDatabaseBuilder`) and `runBlocking`/`Flow.first()` assertions.
- Add DAO coverage for new queries and Room transactions, plus JVM tests for pure allocation, money, CSV, and parsing logic.

