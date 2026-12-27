package ua.kpi.powerforecast.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.powerforecast.data.ConsumptionRepository
import ua.kpi.powerforecast.data.local.ConsumptionEntity
import ua.kpi.powerforecast.domain.ConsumerType
import ua.kpi.powerforecast.ui.components.AppScreen
import ua.kpi.powerforecast.ui.components.ChipRow
import ua.kpi.powerforecast.ui.components.EditCard
import ua.kpi.powerforecast.ui.components.InputField
import ua.kpi.powerforecast.ui.components.format
import ua.kpi.powerforecast.ui.components.toNumber

enum class SortOrder(val title: String) { NAME("За назвою"), ENERGY("За споживанням") }

/** Вибрані користувачем параметри списку. */
data class ListFilter(val query: String = "", val type: ConsumerType? = null, val sort: SortOrder = SortOrder.NAME)

data class ConsumptionState(
    val filter: ListFilter = ListFilter(),
    val items: List<ConsumptionEntity> = emptyList(),
    val total: Double = 0.0,
    val isLoading: Boolean = false,
    val message: String? = null
)

/** Поєднує дані репозиторію з фільтром, тому список оновлюється після зміни будь-чого з них. */
class ConsumptionViewModel(private val repository: ConsumptionRepository) : ViewModel() {

    private val filter = MutableStateFlow(ListFilter())
    private val isLoading = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)

    val state = combine(repository.items, filter, isLoading, message) { all, filter, loading, message ->
        val items = all
            .filter { filter.type == null || it.type == filter.type }
            .filter { it.name.contains(filter.query.trim(), ignoreCase = true) }
            .let { list ->
                if (filter.sort == SortOrder.NAME) list.sortedBy { it.name.lowercase() } else list.sortedByDescending { it.energyKwh }
            }
        ConsumptionState(filter, items, items.sumOf { it.energyKwh }, loading, message)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConsumptionState())

    init {
        refresh()
    }

    fun setFilter(value: ListFilter) = filter.update { value }

    fun refresh() {
        viewModelScope.launch {
            isLoading.value = true
            message.value = repository.refresh().fold({ "Отримано записів: $it" }, { it.message })
            isLoading.value = false
        }
    }

    /** source == null створює новий запис, інакше змінює наявний. */
    fun save(source: ConsumptionEntity?, name: String, type: ConsumerType, energy: Double) {
        viewModelScope.launch {
            if (source == null) repository.add(name, type, energy)
            else repository.update(source.copy(name = name.trim(), type = type, energyKwh = energy))
        }
    }

    fun delete(id: String) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun messageShown() = message.update { null }
}

/** Список споживання з пошуком, фільтром за типом і сортуванням. */
@Composable
fun ConsumptionScreen(viewModel: ConsumptionViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var adding by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf<ConsumptionEntity?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }
    AppScreen(
        "Споживання об'єктів", onBack, snackbar,
        actions = {
            IconButton(viewModel::refresh) { Icon(Icons.Default.Refresh, "Оновити із сервера") }
            IconButton({ adding = true }) { Icon(Icons.Default.Add, "Додати запис") }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (adding || edited != null) {
                // key створює форму заново, коли вибрано інший запис
                key(edited?.id) {
                    val close = { adding = false; edited = null }
                    ItemForm(edited, close) { name, type, energy ->
                        viewModel.save(edited, name, type, energy)
                        close()
                    }
                }
            }
            InputField(state.filter.query, { viewModel.setFilter(state.filter.copy(query = it)) }, "Пошук за назвою")
            ChipRow(listOf(null) + ConsumerType.entries, state.filter.type, { it?.title ?: "Усі" }) {
                viewModel.setFilter(state.filter.copy(type = it))
            }
            ChipRow(SortOrder.entries, state.filter.sort, { it.title }) { viewModel.setFilter(state.filter.copy(sort = it)) }
            Text(
                "Записів: ${state.items.size}, разом ${state.total.format()} кВт·год",
                style = MaterialTheme.typography.titleMedium
            )
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.items, key = { it.id }) { item ->
                    Card(onClick = { edited = item }) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium)
                                Text("${item.type.title}, ${if (item.local) "додано на пристрої" else "із сервера"}")
                            }
                            Text("${item.energyKwh.format()} кВт·год")
                            IconButton({ viewModel.delete(item.id) }) { Icon(Icons.Default.Delete, "Видалити ${item.name}") }
                        }
                    }
                }
            }
        }
    }
}

/** Форма додавання або зміни запису з перевіркою значень. */
@Composable
private fun ItemForm(source: ConsumptionEntity?, onCancel: () -> Unit, onSave: (String, ConsumerType, Double) -> Unit) {
    var name by remember { mutableStateOf(source?.name.orEmpty()) }
    var type by remember { mutableStateOf(source?.type ?: ConsumerType.RESIDENTIAL) }
    var energy by remember { mutableStateOf(source?.energyKwh?.toString().orEmpty()) }
    val value = energy.toNumber()?.takeIf { it >= 0 }
    EditCard(
        title = if (source == null) "Новий запис" else "Зміна запису",
        canSave = name.isNotBlank() && value != null,
        onSave = { onSave(name, type, value!!) },
        onCancel = onCancel
    ) {
        InputField(name, { name = it }, "Назва")
        ChipRow(ConsumerType.entries, type, { it.title }) { type = it }
        InputField(energy, { energy = it }, "Споживання, кВт·год", hint = "Невід'ємне число", numeric = true)
    }
}
