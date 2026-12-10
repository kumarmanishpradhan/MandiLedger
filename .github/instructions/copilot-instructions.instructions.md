---
applyTo: '**'
---
Project: MandiLedger, an offline-only Android app for a potato/onion wholesale shop.
Stack: Kotlin, Jetpack Compose (Material 3), MVVM, Hilt, Room, Navigation Compose,
Coroutines/Flow, WorkManager. No internet permission.
Rules: money is stored as Long paise (never Double). Dates are stored as epoch-day Int or ISO strings.
Every multi-table write runs in a Room @Transaction. Use unidirectional data flow
(UiState + StateFlow). Write unit tests for DAOs and business logic. Keep files small and feature-based.
