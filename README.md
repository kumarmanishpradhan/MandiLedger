# MandiLedger

MandiLedger is an offline-first Android ledger and inventory app for potato and onion wholesale shops. Record purchases, sales, payments, stock, and expenses in one place, and keep track of what customers owe and what remains payable to suppliers.

## What it does

- **Sales and customer credit:** Record sales by bag or kilogram, track paid and due amounts, apply a discount/write-off when settling, and review transaction history. Customer payments can be allocated against older unpaid sales.
- **Purchases and supplier payables:** Record suppliers, product varieties, bag counts, individual bag weights, purchase totals, and payments. Review each purchase and its remaining balance in Purchase History.
- **Shared stock:** Purchases add stock and sales remove it. See available stock by product, inspect bag-weight details, and prevent sales from exceeding recorded stock.
- **Ledger and party profiles:** View customer receivables and supplier payables, search party accounts, and review transaction history and profile details.
- **Reports and exports:** Choose a date range and export a shareable ZIP containing CSV data. It includes a sales summary for the selected range and current lists of customers with credit and suppliers with unpaid balances.
- **Backups:** Create and restore a full database backup. Nightly automatic backups are also scheduled on the device.
- **Preferences:** Choose English, Hindi, or Odia, select a light/dark/system theme, and optionally enable app lock.

## Screens

| Screen | Purpose |
| --- | --- |
| Home | Shop dashboard and stock overview |
| Sales | Record sales and open Sales History |
| Ledger | Review party balances and account activity |
| Reports | View sales and business reports |
| Purchases | Record purchases and open Purchase History |
| Expenses | Record shop expenses |
| Events | Track events that may affect business activity |
| Settings | Language, appearance, app lock, export, and backup |

## Data and privacy

MandiLedger is designed to work offline. It does not require an internet connection or send ledger data to a server. App records are stored in a local Room database on the device. When you export or share a ZIP/backup, Android’s share or file picker is used to transfer the file to the destination you choose.

Keep a backup somewhere safe: uninstalling the app or losing the device may make locally stored records unavailable.

## Build and test

Requirements: Android Studio with a compatible Android SDK and JDK, and the Android SDK platform/build tools required by this project.

On Windows PowerShell, from the project root:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
```

To run database and UI instrumentation tests on a connected device or emulator:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Project structure

- `app/src/main/java/com/example/mandiledger/` — Kotlin app code, organized by feature
- `app/src/main/java/com/example/mandiledger/core/db/` — Room entities, DAOs, migrations, and database setup
- `app/src/main/java/com/example/mandiledger/core/ui/` — shared Compose UI, navigation, and dashboard
- `app/src/main/java/com/example/mandiledger/export/` — CSV archive and database backup/restore
- `app/src/main/res/` — UI resources and English, Hindi, and Odia strings
- `app/src/test/` — JVM tests
- `app/src/androidTest/` — Android/Room instrumentation tests

Money is stored as integer paise. Purchase and inventory weights are stored in grams, and ledger dates are stored as epoch-day integers.

## Technology

Kotlin · Jetpack Compose · Material 3 · MVVM · Hilt · Room · Coroutines/Flow · Navigation Compose · WorkManager
