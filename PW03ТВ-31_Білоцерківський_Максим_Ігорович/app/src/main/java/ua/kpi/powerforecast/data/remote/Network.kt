package ua.kpi.powerforecast.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import kotlinx.coroutines.delay
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.HttpException
import ua.kpi.powerforecast.data.local.ErrorLog
import java.io.IOException
import java.net.SocketTimeoutException

/** Додає заголовок Authorization до кожного запиту, якщо користувач увійшов. */
class AuthInterceptor(private val token: () -> String?) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = token() ?: return chain.proceed(chain.request())
        return chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer $token").build())
    }
}

/** Перевіряє підключення до інтернету перед запитом. */
class NetworkMonitor(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    fun isOnline(): Boolean = manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

/** Помилка запиту з текстом, який можна показати користувачу. */
class ApiException(override val message: String, val code: Int? = null) : Exception(message)

/**
 * Єдине місце обробки мережевих помилок: перевіряє з'єднання, повторює тимчасові збої,
 * перетворює винятки на зрозумілі повідомлення і записує їх у журнал.
 */
class RequestExecutor(
    private val isOnline: () -> Boolean,
    private val log: ErrorLog,
    private val firstPause: Long = 300
) {

    /** @param needsNetwork false для імітаційного сервера, який працює без інтернету */
    suspend fun <T> execute(operation: String, needsNetwork: Boolean = false, request: suspend () -> T): Result<T> {
        if (needsNetwork && !isOnline()) return fail(operation, ApiException("Немає підключення до інтернету"))
        var pause = firstPause
        for (attempt in 1..ATTEMPTS) {
            val error: Exception = try {
                return Result.success(request())
            } catch (error: IOException) {
                error
            } catch (error: HttpException) {
                error
            } catch (error: JsonParseException) {
                error
            }
            if (!isTemporary(error) || attempt == ATTEMPTS) return fail(operation, describe(error))
            log.add(operation, "спроба $attempt: ${describe(error).message}")
            delay(pause)
            pause *= 2
        }
        error("Недосяжний рядок: цикл завжди завершується через return")
    }

    /** Повтор має сенс для збоїв з'єднання та сервера, але не для помилок клієнта (4xx) чи формату даних. */
    private fun isTemporary(error: Exception): Boolean = when (error) {
        is MalformedJsonException -> false
        is IOException -> true
        is HttpException -> error.code() >= 500
        else -> false
    }

    private fun <T> fail(operation: String, error: ApiException): Result<T> {
        log.add(operation, error.message)
        return Result.failure(error)
    }

    private fun describe(error: Exception): ApiException = when (error) {
        is HttpException -> ApiException(
            when (error.code()) {
                400 -> "Неправильний запит (400)"
                401 -> "Потрібен вхід: токен відсутній або недійсний (401)"
                403 -> "Недостатньо прав для цієї дії (403)"
                404 -> "Дані не знайдено (404)"
                in 500..599 -> "Сервер тимчасово недоступний (${error.code()})"
                else -> "Помилка сервера (${error.code()})"
            },
            error.code()
        )
        is SocketTimeoutException -> ApiException("Сервер не відповів вчасно")
        is JsonParseException, is MalformedJsonException -> ApiException("Сервер повернув некоректні дані")
        else -> ApiException("Не вдалося з'єднатися із сервером")
    }

    private companion object {
        const val ATTEMPTS = 3
    }
}
