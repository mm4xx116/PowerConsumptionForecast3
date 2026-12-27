package ua.kpi.powerforecast.domain

/** Типи споживачів електроенергії. */
enum class ConsumerType(val title: String) {
    RESIDENTIAL("Житловий"),
    INDUSTRY("Промисловий"),
    COMMERCIAL("Комерційний"),
    PUBLIC("Соціальний")
}

/** Стан навантаження відносно дозволеної межі. */
enum class LoadStatus(val title: String) {
    NORMAL("Норма"),
    HIGH("Підвищене"),
    OVERLOAD("Перевантаження")
}

/**
 * Розрахунки прогнозу споживання. Об'єкт не залежить від Android,
 * тому його перевіряють звичайні юніт-тести.
 */
object ForecastEngine {

    private const val HEATING_LIMIT = 18.0
    private const val COOLING_LIMIT = 24.0
    private const val HEATING_RATE = 0.012
    private const val COOLING_RATE = 0.015
    private const val WINDOW = 7

    /**
     * Температурна поправка: нижче 18 °C споживання зростає через опалення (1,2 % на градус),
     * вище 24 °C через кондиціонування (1,5 % на градус).
     */
    fun temperatureFactor(temperature: Double): Double = when {
        temperature < HEATING_LIMIT -> 1 + (HEATING_LIMIT - temperature) * HEATING_RATE
        temperature > COOLING_LIMIT -> 1 + (temperature - COOLING_LIMIT) * COOLING_RATE
        else -> 1.0
    }

    /**
     * Прогноз на наступний період: зважене середнє останніх семи значень
     * (найновіше має найбільшу вагу), помножене на температурну поправку.
     */
    fun forecast(history: List<Double>, temperature: Double): Double {
        val last = history.takeLast(WINDOW)
        if (last.isEmpty()) return 0.0
        val weighted = last.withIndex().sumOf { (index, value) -> value * (index + 1) }
        val weights = last.size * (last.size + 1) / 2
        return weighted / weights * temperatureFactor(temperature)
    }

    /** До 80 % межі навантаження нормальне, до 100 % підвищене, далі перевантаження. */
    fun status(load: Double, limit: Double): LoadStatus = when {
        load > limit -> LoadStatus.OVERLOAD
        load > limit * 0.8 -> LoadStatus.HIGH
        else -> LoadStatus.NORMAL
    }
}
