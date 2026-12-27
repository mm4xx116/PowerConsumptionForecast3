package ua.kpi.powerforecast.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ua.kpi.powerforecast.AppContainer
import ua.kpi.powerforecast.ui.components.AppScreen
import ua.kpi.powerforecast.ui.components.MenuGrid
import ua.kpi.powerforecast.ui.components.MenuItem
import ua.kpi.powerforecast.ui.screens.AuthScreen
import ua.kpi.powerforecast.ui.screens.AuthViewModel
import ua.kpi.powerforecast.ui.screens.ConsumptionScreen
import ua.kpi.powerforecast.ui.screens.ConsumptionViewModel
import ua.kpi.powerforecast.ui.screens.ErrorsScreen
import ua.kpi.powerforecast.ui.screens.ErrorsViewModel
import ua.kpi.powerforecast.ui.screens.WeatherScreen
import ua.kpi.powerforecast.ui.screens.WeatherViewModel

/** Головне меню веде на чотири екрани, по одному на кожне практичне заняття. */
@Composable
fun AppNavigation(container: AppContainer) {
    val navController = rememberNavController()
    val back: () -> Unit = { navController.popBackStack() }

    NavHost(navController, startDestination = "menu") {
        composable("menu") {
            AppScreen("Прогноз споживання") { padding ->
                MenuGrid(
                    listOf(
                        MenuItem("Споживання об'єктів", "Локальна база і сервер через Repository", Icons.AutoMirrored.Filled.List) { navController.navigate("consumption") },
                        MenuItem("Прогноз за погодою", "REST API Open-Meteo, Retrofit і Gson", Icons.Default.DateRange) { navController.navigate("weather") },
                        MenuItem("Вхід і захищений звіт", "JWT, ролі та термін дії токена", Icons.Default.Lock) { navController.navigate("auth") },
                        MenuItem("Помилки мережі", "Коди HTTP, повторні спроби, журнал", Icons.Default.Warning) { navController.navigate("errors") }
                    ),
                    padding
                )
            }
        }
        composable("consumption") { ConsumptionScreen(viewModel { ConsumptionViewModel(container.consumption) }, back) }
        composable("weather") { WeatherScreen(viewModel { WeatherViewModel(container.weather, container.consumption) }, back) }
        composable("auth") { AuthScreen(viewModel { AuthViewModel(container.auth) }, back) }
        composable("errors") { ErrorsScreen(viewModel { ErrorsViewModel(container.consumption, container.errorLog) }, back) }
    }
}
