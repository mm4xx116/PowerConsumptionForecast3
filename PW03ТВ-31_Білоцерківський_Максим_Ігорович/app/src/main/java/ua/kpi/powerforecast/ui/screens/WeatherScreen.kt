package ua.kpi.powerforecast.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ua.kpi.powerforecast.data.ConsumptionRepository
import ua.kpi.powerforecast.data.WeatherRepository
import ua.kpi.powerforecast.domain.ForecastEngine
import ua.kpi.powerforecast.ui.components.AppScreen
import ua.kpi.powerforecast.ui.components.SectionCard
import ua.kpi.powerforecast.ui.components.ValueRow
import ua.kpi.powerforecast.ui.components.format

/** Прогноз для однієї години. */
data class HourForecast(val hour: String, val temperature: Double, val load: Double)

/** Екран перебуває рівно в одному з трьох станів. */
sealed interface WeatherState {
    data object Loading : WeatherState
    data class Error(val message: String) : WeatherState
    data class Success(val hours: List<HourForecast>, val total: Double, val peak: HourForecast) : WeatherState
}

/** Поєднує два ресурси: споживання об'єктів і погодинну температуру. */
class WeatherViewModel(
    private val weather: WeatherRepository,
    private val consumption: ConsumptionRepository
) : ViewModel() {

    private val _state = MutableStateFlow<WeatherState>(WeatherState.Loading)
    val state = _state.asStateFlow()

    init {
        load()
    }

    fun load(force: Boolean = false) {
        viewModelScope.launch {
            _state.value = WeatherState.Loading
            if (consumption.items.first().isEmpty()) consumption.refresh()
            // Середнє навантаження за годину без впливу температури
            val base = consumption.items.first().sumOf { it.energyKwh } / 24
            _state.value = weather.today(force).fold(
                onSuccess = { hours ->
                    val forecast = hours.map {
                        HourForecast(it.hour, it.temperature, base * ForecastEngine.temperatureFactor(it.temperature))
                    }
                    WeatherState.Success(forecast, forecast.sumOf { it.load }, forecast.maxBy { it.load })
                },
                onFailure = { WeatherState.Error(it.message ?: "Невідома помилка") }
            )
        }
    }
}

/** Погодинний прогноз навантаження з урахуванням температури в Києві. */
@Composable
fun WeatherScreen(viewModel: WeatherViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AppScreen(
        "Прогноз за погодою", onBack,
        actions = { IconButton({ viewModel.load(force = true) }) { Icon(Icons.Default.Refresh, "Оновити погоду") } }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (val current = state) {
                WeatherState.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                is WeatherState.Error -> item {
                    SectionCard("Не вдалося отримати погоду", color = MaterialTheme.colorScheme.errorContainer) {
                        Text(current.message)
                        Button({ viewModel.load(force = true) }) { Text("Спробувати ще раз") }
                    }
                }
                is WeatherState.Success -> {
                    item {
                        SectionCard("Київ, сьогодні") {
                            ValueRow("Прогноз за добу", "${current.total.format()} кВт·год")
                            ValueRow("Пік о ${current.peak.hour}", "${current.peak.load.format()} кВт")
                        }
                    }
                    items(current.hours) { hour ->
                        ValueRow("${hour.hour}   ${hour.temperature.format()} °C", "${hour.load.format()} кВт")
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
