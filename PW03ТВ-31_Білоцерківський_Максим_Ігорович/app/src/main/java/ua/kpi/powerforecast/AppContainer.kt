package ua.kpi.powerforecast

import android.content.Context
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import ua.kpi.powerforecast.data.AuthRepository
import ua.kpi.powerforecast.data.ConsumptionRepository
import ua.kpi.powerforecast.data.WeatherRepository
import ua.kpi.powerforecast.data.local.ConsumptionDatabase
import ua.kpi.powerforecast.data.local.ErrorLog
import ua.kpi.powerforecast.data.local.TokenStorage
import ua.kpi.powerforecast.data.remote.AuthInterceptor
import ua.kpi.powerforecast.data.remote.EnergyApi
import ua.kpi.powerforecast.data.remote.MockEnergyServer
import ua.kpi.powerforecast.data.remote.NetworkMonitor
import ua.kpi.powerforecast.data.remote.RequestExecutor
import ua.kpi.powerforecast.data.remote.WeatherApi
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Збирає залежності застосунку.
 * Погода надходить зі справжнього сервісу Open-Meteo, а дані про об'єкти й автентифікація
 * з імітаційного сервера, який відповідає всередині OkHttp і не потребує мережі.
 */
class AppContainer(
    context: Context,
    weatherUrl: String = "https://api.open-meteo.com/",
    isOnline: () -> Boolean = NetworkMonitor(context)::isOnline,
    val database: ConsumptionDatabase = ConsumptionDatabase.create(context)
) {
    val errorLog = ErrorLog(File(context.filesDir, "network_errors.log"))
    val tokens = TokenStorage(context)
    val server = MockEnergyServer()
    private val executor = RequestExecutor(isOnline, errorLog)

    private val energyApi = Retrofit.Builder()
        .baseUrl("https://energy.mock/")
        .client(
            OkHttpClient.Builder()
                .addInterceptor(AuthInterceptor(tokens::token))
                .addInterceptor(server)
                .build()
        )
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(EnergyApi::class.java)

    private val weatherApi = Retrofit.Builder()
        .baseUrl(weatherUrl)
        .client(OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(WeatherApi::class.java)

    val consumption = ConsumptionRepository(database.dao(), energyApi, executor)
    val weather = WeatherRepository(weatherApi, executor)
    val auth = AuthRepository(energyApi, tokens, executor)
}
