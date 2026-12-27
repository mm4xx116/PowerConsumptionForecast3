package ua.kpi.powerforecast.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.kpi.powerforecast.data.local.ConsumptionDao
import ua.kpi.powerforecast.data.local.ConsumptionEntity
import ua.kpi.powerforecast.data.local.TokenStorage
import ua.kpi.powerforecast.data.remote.ApiException
import ua.kpi.powerforecast.data.remote.EnergyApi
import ua.kpi.powerforecast.data.remote.Jwt
import ua.kpi.powerforecast.data.remote.LoginRequest
import ua.kpi.powerforecast.data.remote.RequestExecutor
import ua.kpi.powerforecast.data.remote.SecureReportDto
import ua.kpi.powerforecast.data.remote.TokenPayload
import ua.kpi.powerforecast.data.remote.WeatherApi
import ua.kpi.powerforecast.domain.ConsumerType
import java.util.UUID

/** Погодинна температура. */
data class HourTemperature(val hour: String, val temperature: Double)

/**
 * Об'єднує локальне (Room) і віддалене (Retrofit) джерела. Інтерфейс завжди читає з бази,
 * а сервер лише оновлює її, тому список доступний і без мережі.
 */
class ConsumptionRepository(
    private val dao: ConsumptionDao,
    private val api: EnergyApi,
    private val executor: RequestExecutor
) {
    val items: Flow<List<ConsumptionEntity>> = dao.observeAll()

    /** Завантажує дані із сервера. Записи без обов'язкових полів пропускаються. */
    suspend fun refresh(): Result<Int> = executor.execute("Оновлення списку") { api.consumption() }.map { answer ->
        val valid = answer.mapNotNull { dto ->
            ConsumptionEntity(
                id = dto.id ?: return@mapNotNull null,
                name = dto.name ?: return@mapNotNull null,
                type = ConsumerType.entries.find { it.name == dto.type } ?: return@mapNotNull null,
                energyKwh = dto.energyKwh?.takeIf { it >= 0 } ?: return@mapNotNull null,
                local = false
            )
        }
        dao.save(valid)
        dao.deleteMissing(valid.map { it.id })
        valid.size
    }

    suspend fun add(name: String, type: ConsumerType, energyKwh: Double) =
        dao.save(listOf(ConsumptionEntity(UUID.randomUUID().toString(), name.trim(), type, energyKwh, local = true)))

    suspend fun update(item: ConsumptionEntity) = dao.save(listOf(item))

    suspend fun delete(id: String) = dao.delete(id)

    /** Показує, як обробляється відповідь із заданим кодом. */
    suspend fun checkStatus(code: Int): Result<Unit> =
        executor.execute("Перевірка коду $code") { api.status(code) }.map { }
}

/** Прогноз температури для Києва з кешем в оперативній пам'яті на 30 хвилин. */
class WeatherRepository(
    private val api: WeatherApi,
    private val executor: RequestExecutor,
    private val now: () -> Long = System::currentTimeMillis
) {
    private var cache: List<HourTemperature> = emptyList()
    private var loadedAt = 0L

    suspend fun today(force: Boolean = false): Result<List<HourTemperature>> {
        if (!force && cache.isNotEmpty() && now() - loadedAt < CACHE_TIME) return Result.success(cache)
        return executor.execute("Погода", needsNetwork = true) { api.forecast(50.45, 30.52) }.mapCatching { answer ->
            val times = answer.hourly?.time.orEmpty()
            val temperatures = answer.hourly?.temperature.orEmpty()
            val hours = times.zip(temperatures).mapNotNull { (time, value) ->
                value?.let { HourTemperature(time.substringAfter('T'), it) }
            }
            if (hours.isEmpty()) throw ApiException("Сервіс погоди не повернув даних")
            cache = hours
            loadedAt = now()
            hours
        }
    }

    private companion object {
        const val CACHE_TIME = 30 * 60 * 1000L
    }
}

/** Вхід, вихід і читання даних поточного користувача з токена. */
class AuthRepository(
    private val api: EnergyApi,
    private val tokens: TokenStorage,
    private val executor: RequestExecutor
) {
    val user: Flow<TokenPayload?> = tokens.state.map { token -> token?.let(Jwt::decode) }

    suspend fun login(login: String, password: String): Result<Unit> =
        executor.execute("Вхід") { api.login(LoginRequest(login.trim(), password)) }
            .recoverCatching { error ->
                // Для входу код 401 означає неправильні дані, а не відсутній токен
                throw if ((error as? ApiException)?.code == 401) ApiException("Неправильний логін або пароль", 401) else error
            }
            .mapCatching { tokens.save(it.token ?: throw ApiException("Сервер не видав токен")) }

    fun logout() = tokens.save(null)

    /** Псує підпис токена, щоб перевірити реакцію захищеного ресурсу. */
    fun corruptToken() {
        tokens.token()?.let { tokens.save(it.substringBeforeLast('.') + ".invalid") }
    }

    suspend fun report(): Result<SecureReportDto> = executor.execute("Захищений звіт") { api.report() }
}
