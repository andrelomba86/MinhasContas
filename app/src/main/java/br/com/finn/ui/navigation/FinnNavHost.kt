package br.com.finn.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import br.com.finn.ui.detail.DebtDetailScreen
import br.com.finn.ui.form.DebtFormScreen
import br.com.finn.ui.home.HomeScreen
import br.com.finn.ui.settings.SettingsScreen

private object Routes {
    const val HOME = "home"
    const val FORM = "form"
    const val DETAIL = "detail/{debtId}"
    const val SETTINGS = "settings"

    fun detail(debtId: String): String = "detail/$debtId"
}

@Composable
fun FinnNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onAddDebt = { navController.navigate(Routes.FORM) },
                onOpenDebt = { debtId -> navController.navigate(Routes.detail(debtId)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(Routes.FORM) {
            DebtFormScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument("debtId") { type = NavType.StringType }),
        ) {
            DebtDetailScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
