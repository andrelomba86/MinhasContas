package br.com.minhascontas.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import br.com.minhascontas.ui.detail.DebtDetailScreen
import br.com.minhascontas.ui.form.DebtFormScreen
import br.com.minhascontas.ui.home.HomeScreen
import br.com.minhascontas.ui.settings.SettingsScreen

private object Routes {
    const val HOME = "home"
    const val FORM = "form?debtId={debtId}"
    const val DETAIL = "detail/{debtId}"
    const val SETTINGS = "settings"

    fun form(debtId: String? = null): String =
        if (debtId.isNullOrBlank()) "form" else "form?debtId=$debtId"

    fun detail(debtId: String): String = "detail/$debtId"
}

@Composable
fun MinhasContasNavHost(
    initialDebtId: String? = null,
    onInitialDebtConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()

    LaunchedEffect(initialDebtId) {
        if (!initialDebtId.isNullOrBlank()) {
            navController.navigate(Routes.detail(initialDebtId)) {
                launchSingleTop = true
            }
            onInitialDebtConsumed()
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onAddDebt = { navController.navigate(Routes.form()) },
                onOpenDebt = { debtId -> navController.navigate(Routes.detail(debtId)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(
            route = Routes.FORM,
            arguments = listOf(
                navArgument("debtId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) {
            DebtFormScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument("debtId") { type = NavType.StringType }),
        ) { entry ->
            val debtId = entry.arguments?.getString("debtId").orEmpty()
            DebtDetailScreen(
                onBack = { navController.popBackStack() },
                onEdit = {
                    if (debtId.isNotBlank()) {
                        navController.navigate(Routes.form(debtId)) {
                            launchSingleTop = true
                        }
                    }
                },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
