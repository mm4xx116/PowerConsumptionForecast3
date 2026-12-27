package ua.kpi.powerforecast.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.kpi.powerforecast.data.AuthRepository
import ua.kpi.powerforecast.data.remote.ApiException
import ua.kpi.powerforecast.data.remote.SecureReportDto
import ua.kpi.powerforecast.data.remote.UserRole
import ua.kpi.powerforecast.ui.components.AppScreen
import ua.kpi.powerforecast.ui.components.InputField
import ua.kpi.powerforecast.ui.components.ScreenColumn
import ua.kpi.powerforecast.ui.components.SectionCard
import ua.kpi.powerforecast.ui.components.ValueRow
import ua.kpi.powerforecast.ui.components.format
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Керує входом і доступом до захищеного звіту. */
class AuthViewModel(private val repository: AuthRepository) : ViewModel() {

    val user = repository.user.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _report = MutableStateFlow<SecureReportDto?>(null)
    val report = _report.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun login(login: String, password: String) {
        if (login.isBlank() || password.isBlank()) {
            _message.value = "Введіть логін і пароль"
            return
        }
        viewModelScope.launch {
            _message.value = repository.login(login, password).fold({ "Вхід успішний" }, { it.message })
        }
    }

    /** 401 означає, що токен більше не діє, тому користувача повертають до форми входу. */
    fun loadReport() {
        viewModelScope.launch {
            repository.report().fold(
                onSuccess = {
                    _report.value = it
                    _message.value = null
                },
                onFailure = { error ->
                    _report.value = null
                    _message.value = error.message
                    if ((error as? ApiException)?.code == 401) repository.logout()
                }
            )
        }
    }

    fun corruptToken() {
        repository.corruptToken()
        _message.value = "Підпис токена змінено, спробуйте відкрити звіт"
    }

    fun logout() {
        repository.logout()
        _report.value = null
        _message.value = null
    }
}

/** Без токена показує форму входу, з токеном кабінет користувача. */
@Composable
fun AuthScreen(viewModel: AuthViewModel, onBack: () -> Unit) {
    val user by viewModel.user.collectAsStateWithLifecycle()
    val report by viewModel.report.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    AppScreen("Вхід і захищений звіт", onBack) { padding ->
        ScreenColumn(padding) {
            message?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) }
            val current = user
            if (current == null) {
                LoginForm(viewModel::login)
            } else {
                SectionCard("Користувач") {
                    ValueRow("Логін", current.sub)
                    ValueRow("Роль", current.role.title)
                    ValueRow("Токен діє до", formatTime(current.exp))
                }
                Button(viewModel::loadReport, Modifier.fillMaxWidth()) { Text("Відкрити захищений звіт") }
                report?.let {
                    SectionCard(it.title.orEmpty(), color = MaterialTheme.colorScheme.primaryContainer) {
                        ValueRow("Спожито", "${(it.total ?: 0.0).format()} кВт·год")
                        ValueRow("Межа", "${(it.limit ?: 0.0).format()} кВт·год")
                    }
                }
                // Ця кнопка залежить від ролі: оператор її не бачить
                if (current.role == UserRole.ADMIN) {
                    OutlinedButton(viewModel::corruptToken, Modifier.fillMaxWidth()) { Text("Зіпсувати токен (перевірка)") }
                }
                OutlinedButton(viewModel::logout, Modifier.fillMaxWidth()) { Text("Вийти") }
            }
        }
    }
}

/** Форма входу з тестовими обліковими записами. */
@Composable
private fun LoginForm(onLogin: (String, String) -> Unit) {
    var login by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    InputField(login, { login = it }, "Логін")
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text("Пароль") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth()
    )
    Button({ onLogin(login, password) }, Modifier.fillMaxWidth()) { Text("Увійти") }
    SectionCard("Тестові користувачі") {
        ValueRow("admin / admin2026", UserRole.ADMIN.title)
        ValueRow("operator / oper2026", UserRole.OPERATOR.title)
    }
}

private fun formatTime(seconds: Long): String =
    Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm:ss"))
