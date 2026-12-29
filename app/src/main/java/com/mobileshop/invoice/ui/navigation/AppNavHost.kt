package com.mobileshop.invoice.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mobileshop.invoice.models.InvoiceLayout
import com.mobileshop.invoice.ui.screens.dashboard.DashboardScreen
import com.mobileshop.invoice.ui.screens.detail.InvoiceDetailScreen
import com.mobileshop.invoice.ui.screens.editor.InvoiceEditorScreen
import com.mobileshop.invoice.ui.screens.history.HistoryScreen
import com.mobileshop.invoice.ui.screens.preview.InvoicePreviewScreen
import com.mobileshop.invoice.ui.screens.settings.SettingsScreen
import com.mobileshop.invoice.ui.theme.Gold050
import com.mobileshop.invoice.ui.theme.Brand700

object Routes {
    const val DASHBOARD = "dashboard"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val EDITOR = "editor?invoiceId={invoiceId}"
    const val DETAIL = "invoice/{invoiceId}"
    const val PREVIEW = "preview/{invoiceId}?layout={layout}&saved={saved}"

    fun editor(invoiceId: Long = 0L): String = "editor?invoiceId=$invoiceId"
    fun detail(invoiceId: Long): String = "invoice/$invoiceId"
    fun preview(invoiceId: Long, layout: InvoiceLayout? = null, justSaved: Boolean = false): String =
        "preview/$invoiceId?layout=${layout?.key ?: "default"}&saved=$justSaved"

    private val topLevel = setOf(DASHBOARD, HISTORY, SETTINGS)
    fun isTopLevel(route: String?): Boolean = route in topLevel
    val bottomBarLabels = listOf(
        "dashboard" to Triple("Home", Icons.Rounded.Home, "Go home"),
        "history" to Triple("Bills", Icons.Rounded.History, "Invoice history"),
        "settings" to Triple("Shop", Icons.Rounded.Settings, "Shop settings")
    )
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = Routes.isTopLevel(currentRoute)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                AppBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { target ->
                        if (target != currentRoute) {
                            navController.navigate(target) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            // The outer Scaffold already applies the system bar insets, so the
            // screens inside must not add them a second time.
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onNewInvoice = { navController.navigate(Routes.editor()) },
                    onOpenHistory = { navController.navigate(Routes.HISTORY) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenInvoice = { invoiceId -> navController.navigate(Routes.detail(invoiceId)) }
                )
            }

            composable(Routes.HISTORY) {
                HistoryScreen(
                    onBack = { navController.popBackStack() },
                    onNewInvoice = { navController.navigate(Routes.editor()) },
                    onOpenInvoice = { invoiceId -> navController.navigate(Routes.detail(invoiceId)) }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = Routes.EDITOR,
                arguments = listOf(
                    navArgument("invoiceId") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                )
            ) { entry ->
                val invoiceId = entry.arguments?.getLong("invoiceId") ?: 0L
                InvoiceEditorScreen(
                    invoiceId = invoiceId,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onSaved = { savedId ->
                        navController.navigate(Routes.preview(savedId, justSaved = true)) {
                            popUpTo(Routes.EDITOR) { inclusive = true }
                        }
                    }
                )
            }

            composable(
                route = Routes.DETAIL,
                arguments = listOf(
                    navArgument("invoiceId") { type = NavType.LongType }
                )
            ) { entry ->
                val invoiceId = entry.arguments?.getLong("invoiceId") ?: 0L
                InvoiceDetailScreen(
                    invoiceId = invoiceId,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.editor(id)) },
                    onPreview = { id -> navController.navigate(Routes.preview(id)) },
                    onDeleted = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Routes.DASHBOARD) {
                                popUpTo(Routes.DASHBOARD) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(
                route = Routes.PREVIEW,
                arguments = listOf(
                    navArgument("invoiceId") { type = NavType.LongType },
                    navArgument("layout") {
                        type = NavType.StringType
                        defaultValue = "default"
                    },
                    navArgument("saved") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { entry ->
                val invoiceId = entry.arguments?.getLong("invoiceId") ?: 0L
                val layout = entry.arguments?.getString("layout") ?: "default"
                val saved = entry.arguments?.getBoolean("saved") ?: false
                InvoicePreviewScreen(
                    invoiceId = invoiceId,
                    layoutArg = layout,
                    justSaved = saved,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
private fun AppBottomBar(
    currentRoute: String?,
    onSelect: (String) -> Unit
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        Routes.bottomBarLabels.forEach { (route, data) ->
            val (label, icon, _) = data
            val selected = currentRoute == route
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(route) },
                icon = { Icon(icon, contentDescription = null) },
                label = { Text(label, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Brand700,
                    selectedTextColor = Brand700,
                    indicatorColor = Gold050,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
