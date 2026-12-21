package ru.nekrasav.deposits.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ru.nekrasav.deposits.ui.screens.details.DepositDetailScreen
import ru.nekrasav.deposits.ui.screens.edit.DepositEditScreen
import ru.nekrasav.deposits.ui.screens.forecast.ForecastScreen
import ru.nekrasav.deposits.ui.screens.list.DepositListScreen
import ru.nekrasav.deposits.ui.screens.schedule.ScheduleScreen
import ru.nekrasav.deposits.ui.screens.settings.SettingsScreen
import ru.nekrasav.deposits.ui.screens.tax.TaxScreen

/** Маршруты навигации. */
object Routes {
    const val LIST = "list"
    const val ADD = "add"
    const val TAX = "tax"
    const val SETTINGS = "settings"
    const val FORECAST = "forecast"
    const val ARG_DEPOSIT_ID = "depositId"

    fun details(depositId: Long) = "deposit/$depositId"

    fun edit(depositId: Long) = "edit/$depositId"

    fun schedule(depositId: Long) = "schedule/$depositId"
}

/**
 * Навигация приложения.
 *
 * @param openDepositId идентификатор вклада, карточку которого нужно открыть (из уведомления)
 * @param onDepositOpened вызывается после открытия, чтобы сбросить [openDepositId]
 */
@Composable
fun DepositsNavHost(
    openDepositId: Long?,
    onDepositOpened: () -> Unit,
) {
    val navController: NavHostController = rememberNavController()

    LaunchedEffect(openDepositId) {
        val id = openDepositId ?: return@LaunchedEffect
        navController.navigate(Routes.details(id))
        onDepositOpened()
    }

    NavHost(navController = navController, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            DepositListScreen(
                onAddDeposit = { navController.navigate(Routes.ADD) },
                onOpenDeposit = { navController.navigate(Routes.details(it)) },
                onOpenTax = { navController.navigate(Routes.TAX) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenForecast = { navController.navigate(Routes.FORECAST) },
            )
        }

        composable(Routes.ADD) {
            DepositEditScreen(
                depositId = null,
                onBack = { navController.popBackStack() },
                onSaved = {
                    navController.popBackStack()
                },
            )
        }

        composable(
            route = "edit/{${Routes.ARG_DEPOSIT_ID}}",
            arguments = listOf(navArgument(Routes.ARG_DEPOSIT_ID) { type = NavType.LongType }),
        ) { entry ->
            DepositEditScreen(
                depositId = entry.arguments?.getLong(Routes.ARG_DEPOSIT_ID),
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }

        composable(
            route = "deposit/{${Routes.ARG_DEPOSIT_ID}}",
            arguments = listOf(navArgument(Routes.ARG_DEPOSIT_ID) { type = NavType.LongType }),
        ) { entry ->
            DepositDetailScreen(
                depositId = entry.arguments?.getLong(Routes.ARG_DEPOSIT_ID) ?: 0L,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(Routes.edit(it)) },
                onOpenSchedule = { navController.navigate(Routes.schedule(it)) },
                onDeleted = { navController.popBackStack() },
            )
        }

        composable(
            route = "schedule/{${Routes.ARG_DEPOSIT_ID}}",
            arguments = listOf(navArgument(Routes.ARG_DEPOSIT_ID) { type = NavType.LongType }),
        ) { entry ->
            ScheduleScreen(
                depositId = entry.arguments?.getLong(Routes.ARG_DEPOSIT_ID) ?: 0L,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.TAX) {
            TaxScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.FORECAST) {
            ForecastScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
