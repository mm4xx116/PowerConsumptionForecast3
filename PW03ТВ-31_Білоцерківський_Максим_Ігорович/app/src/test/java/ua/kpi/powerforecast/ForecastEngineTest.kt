package ua.kpi.powerforecast

import org.junit.Assert.assertEquals
import org.junit.Test
import ua.kpi.powerforecast.domain.ForecastEngine
import ua.kpi.powerforecast.domain.LoadStatus

class ForecastEngineTest {

    @Test
    fun temperatureInsideComfortZoneDoesNotChangeForecast() {
        assertEquals(1.0, ForecastEngine.temperatureFactor(18.0), 1e-9)
        assertEquals(1.0, ForecastEngine.temperatureFactor(24.0), 1e-9)
    }

    @Test
    fun coldAndHeatIncreaseConsumption() {
        assertEquals(1.216, ForecastEngine.temperatureFactor(0.0), 1e-9)
        assertEquals(1.09, ForecastEngine.temperatureFactor(30.0), 1e-9)
    }

    @Test
    fun newerValuesHaveBiggerWeight() {
        // (100·1 + 200·2 + 300·3) / 6 = 233,33
        assertEquals(233.333, ForecastEngine.forecast(listOf(100.0, 200.0, 300.0), 20.0), 0.001)
    }

    @Test
    fun onlyLastSevenValuesAreUsed() {
        val history = listOf(10_000.0) + List(7) { 50.0 }
        assertEquals(50.0, ForecastEngine.forecast(history, 20.0), 1e-9)
    }

    @Test
    fun emptyHistoryGivesZero() {
        assertEquals(0.0, ForecastEngine.forecast(emptyList(), -5.0), 1e-9)
    }

    @Test
    fun statusBoundaries() {
        assertEquals(LoadStatus.NORMAL, ForecastEngine.status(80.0, 100.0))
        assertEquals(LoadStatus.HIGH, ForecastEngine.status(80.1, 100.0))
        assertEquals(LoadStatus.HIGH, ForecastEngine.status(100.0, 100.0))
        assertEquals(LoadStatus.OVERLOAD, ForecastEngine.status(100.1, 100.0))
    }
}
