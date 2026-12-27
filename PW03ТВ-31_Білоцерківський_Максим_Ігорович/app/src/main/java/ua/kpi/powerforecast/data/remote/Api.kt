package ua.kpi.powerforecast.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/*
 * Поля DTO оголошено як nullable: Gson не перевіряє null-безпеку Kotlin,
 * тому пропущене в JSON поле має оброблятися явно.
 */
data class LoginRequest(val login: String, val password: String)
data class LoginResponse(val token: String?)
data class ConsumptionDto(
    val id: String?,
    val name: String?,
    val type: String?,
    @SerializedName("energy_kwh") val energyKwh: Double?
)
data class SecureReportDto(val title: String?, val total: Double?, val limit: Double?)

/** Відповідь Open-Meteo: погодинні ряди лежать у вкладеному об'єкті hourly. */
data class WeatherDto(val hourly: HourlyDto?)
data class HourlyDto(
    val time: List<String>?,
    @SerializedName("temperature_2m") val temperature: List<Double?>?
)

/** Імітаційний сервер енергосистеми. */
interface EnergyApi {
    @POST("login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @GET("consumption")
    suspend fun consumption(): List<ConsumptionDto>

    /** Захищений ресурс: без дійсного токена повертає 401. */
    @GET("secure/report")
    suspend fun report(): SecureReportDto

    /** Навмисно повертає відповідь із заданим кодом, щоб показати обробку помилок. */
    @GET("status/{code}")
    suspend fun status(@Path("code") code: Int): LoginResponse
}

/** Публічний сервіс прогнозу погоди, ключ не потрібен. */
interface WeatherApi {
    @GET("v1/forecast?hourly=temperature_2m&timezone=auto")
    suspend fun forecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("forecast_days") days: Int = 1
    ): WeatherDto
}
