package com.example.mandiledger.core.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.example.mandiledger.R
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.mandiledger.core.ui.theme.AppRoute
import com.example.mandiledger.events.LedgerScreen
import com.example.mandiledger.events.EventsScreen
import com.example.mandiledger.events.PartyLedgerScreen
import com.example.mandiledger.export.ExportScreen
import com.example.mandiledger.expenses.ExpensesScreen
import com.example.mandiledger.purchases.PurchasesScreen
import com.example.mandiledger.purchases.PurchaseHistoryScreen
import com.example.mandiledger.reports.ReportsScreen
import com.example.mandiledger.sales.SalesScreen
import com.example.mandiledger.sales.SalesHistoryScreen
import com.example.mandiledger.settings.SettingsScreen

private data class BottomDestination(
    val route: String,
    val label: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private val bottomDestinations = listOf(
    BottomDestination(AppRoute.Home, R.string.home, Icons.Filled.Home),
    BottomDestination(AppRoute.Sales, R.string.sales, Icons.Filled.PointOfSale),
    BottomDestination(AppRoute.Ledger, R.string.ledger, Icons.AutoMirrored.Filled.MenuBook),
    BottomDestination(AppRoute.Reports, R.string.reports, Icons.Filled.BarChart),
    BottomDestination(AppRoute.Settings, R.string.settings, Icons.Filled.Settings)
)

@Composable
fun MandiLedgerApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val selectedBottomIndex = bottomDestinations.indexOfFirst { destination ->
        currentDestination?.hierarchy?.any { it.route == destination.route } == true ||
            (destination.route == AppRoute.Ledger &&
                currentDestination?.route?.startsWith("${AppRoute.Ledger}/") == true) ||
            (destination.route == AppRoute.Sales &&
                currentDestination?.route?.startsWith("${AppRoute.Sales}/") == true)
    }
    val density = LocalDensity.current
    val navigateToBottomDestination: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                bottomDestinations.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == destination.route ||
                            (destination.route == AppRoute.Ledger &&
                                it.route?.startsWith("${AppRoute.Ledger}/") == true) ||
                            (destination.route == AppRoute.Sales &&
                                it.route?.startsWith("${AppRoute.Sales}/") == true)
                    } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navigateToBottomDestination(destination.route)
                        },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = stringResource(destination.label)
                            )
                        },
                        label = { Text(stringResource(destination.label)) }
                    )
                }
            }
        }
    ) { contentPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoute.Home,
            modifier = Modifier
                .padding(contentPadding)
                .pointerInput(selectedBottomIndex) {
                    if (selectedBottomIndex >= 0) {
                        var horizontalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { horizontalDrag = 0f },
                            onHorizontalDrag = { change, amount ->
                                horizontalDrag += amount
                                change.consume()
                            },
                            onDragEnd = {
                                val nextIndex = when {
                                    horizontalDrag > with(density) { 80.dp.toPx() } ->
                                        selectedBottomIndex + 1
                                    horizontalDrag < -with(density) { 80.dp.toPx() } ->
                                        selectedBottomIndex - 1
                                    else -> selectedBottomIndex
                                }
                                bottomDestinations.getOrNull(nextIndex)?.let {
                                    navigateToBottomDestination(it.route)
                                }
                            }
                        )
                    }
                }
        ) {
            composable(AppRoute.Home) {
                HomeScreen(
                    onPurchasesClick = { navController.navigate(AppRoute.Purchases) },
                    onExpensesClick = { navController.navigate(AppRoute.Expenses) },
                    onEventsClick = { navController.navigate(AppRoute.Events) }
                )
            }
            composable(AppRoute.Sales) {
                SalesScreen(onHistoryClick = { navController.navigate(AppRoute.SalesHistory) })
            }
            composable(AppRoute.SalesHistory) {
                SalesHistoryScreen(onBack = { navController.navigateUp() })
            }
            composable(AppRoute.Events) { EventsScreen() }
            composable(AppRoute.Purchases) {
                PurchasesScreen(onHistoryClick = { navController.navigate(AppRoute.PurchaseHistory) })
            }
            composable(AppRoute.PurchaseHistory) {
                PurchaseHistoryScreen(onBack = { navController.navigateUp() })
            }
            composable(AppRoute.Expenses) { ExpensesScreen() }
            composable(AppRoute.Ledger) {
                LedgerScreen(
                    onPartyClick = { partyId ->
                        navController.navigate("${AppRoute.Ledger}/party/$partyId")
                    }
                )
            }
            composable(
                route = "${AppRoute.Ledger}/party/{partyId}",
                arguments = listOf(navArgument("partyId") { type = NavType.LongType })
            ) {
                PartyLedgerScreen(onBack = { navController.navigateUp() })
            }
            composable(AppRoute.Reports) { ReportsScreen() }
            composable(AppRoute.Settings) {
                SettingsScreen(onExportClick = { navController.navigate(AppRoute.Export) })
            }
            composable(AppRoute.Export) { ExportScreen() }
        }
    }
}
