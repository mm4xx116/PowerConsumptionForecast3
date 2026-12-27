package ua.kpi.powerforecast.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Зберігає токен у SharedPreferences, тому вхід не губиться після перезапуску. */
class TokenStorage(context: Context) {
    private val preferences = context.getSharedPreferences("auth", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(preferences.getString(KEY, null))

    val state: StateFlow<String?> = _state.asStateFlow()

    fun token(): String? = _state.value

    fun save(token: String?) {
        preferences.edit().putString(KEY, token).apply()
        _state.value = token
    }

    private companion object {
        const val KEY = "token"
    }
}

/** Журнал мережевих помилок у файлі: один рядок на помилку. */
class ErrorLog(private val file: File) {

    @Synchronized
    fun add(operation: String, message: String) {
        val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"))
        file.appendText("$time | $operation | $message\n")
    }

    /** Найновіші записи йдуть першими. */
    @Synchronized
    fun read(): List<String> = if (file.exists()) file.readLines().asReversed() else emptyList()

    @Synchronized
    fun clear() {
        file.delete()
    }
}
