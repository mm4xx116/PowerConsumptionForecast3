package ua.kpi.powerforecast.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.kpi.powerforecast.data.ConsumptionRepository
import ua.kpi.powerforecast.data.local.ErrorLog
import ua.kpi.powerforecast.ui.components.AppScreen
import ua.kpi.powerforecast.ui.components.ChipRow
import ua.kpi.powerforecast.ui.components.ScreenColumn
import ua.kpi.powerforecast.ui.components.SectionCard

/** Надсилає запити, що завершуються помилкою, і показує журнал. */
class ErrorsViewModel(private val repository: ConsumptionRepository, private val log: ErrorLog) : ViewModel() {

    private val _records = MutableStateFlow<List<String>>(emptyList())
    val records = _records.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private val _selected = MutableStateFlow<Int?>(null)
    val selected = _selected.asStateFlow()

    init {
        readLog()
    }

    fun check(code: Int) {
        viewModelScope.launch {
            _selected.value = code
            _message.value = repository.checkStatus(code)
                .fold({ "Запит успішний після повторних спроб" }, { it.message })
            readLog()
        }
    }

    fun clear() {
        log.clear()
        readLog()
    }

    fun messageShown() {
        _message.value = null
    }

    private fun readLog() {
        viewModelScope.launch { _records.value = withContext(Dispatchers.IO) { log.read() } }
    }
}

/** Екран перевірки помилок: повідомлення показує Snackbar, історію зберігає журнал. */
@Composable
fun ErrorsScreen(viewModel: ErrorsViewModel, onBack: () -> Unit) {
    val records by viewModel.records.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }
    AppScreen(
        "Помилки мережі", onBack, snackbar,
        actions = { IconButton(viewModel::clear) { Icon(Icons.Default.Delete, "Очистити журнал") } }
    ) { padding ->
        ScreenColumn(padding) {
            SectionCard("Код відповіді сервера") {
                ChipRow(listOf<Int?>(400, 401, 403, 404, 500, 503), selected, { it.toString() }) { it?.let(viewModel::check) }
                Text(
                    "Помилки 4xx показуються одразу. Запити з кодами 5xx повторюються до трьох разів; для 503 третя спроба успішна.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            SectionCard("Журнал помилок") {
                if (records.isEmpty()) Text("Помилок не було")
                records.take(30).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
