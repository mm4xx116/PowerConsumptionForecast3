package ua.kpi.powerforecast

import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ua.kpi.powerforecast.data.local.ConsumptionDatabase
import ua.kpi.powerforecast.ui.AppNavigation
import ua.kpi.powerforecast.ui.theme.PowerForecastTheme

/** Сценарії користувача. Зображення екранів зберігаються в build/screens. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val weatherServer = MockWebServer()
    private lateinit var container: AppContainer

    @Before
    fun setUp() {
        weatherServer.start()
        val context: Context = ApplicationProvider.getApplicationContext()
        container = AppContainer(
            context, weatherServer.url("/").toString(), { true },
            Room.inMemoryDatabaseBuilder(context, ConsumptionDatabase::class.java).build()
        )
        container.tokens.save(null)
        container.errorLog.clear()
        compose.setContent { PowerForecastTheme { AppNavigation(container) } }
    }

    @After
    fun tearDown() {
        container.database.close()
        weatherServer.shutdown()
    }

    private fun waitText(text: String) = compose.waitUntilAtLeastOneExists(hasText(text, substring = true), 15_000)

    private fun click(text: String) {
        waitText(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/screens/$name.png")
    }

    @Test
    fun consumptionList() {
        shot("menu")
        click("Споживання об'єктів")
        waitText("Записів: 5")
        click("За споживанням")
        waitText("Отримано записів")
        shot("consumption")
        compose.onNodeWithText("Соціальний").performScrollTo().performClick()
        waitText("Записів: 2, разом")
        shot("consumption_filter")
    }

    @Test
    fun weatherForecast() {
        val temperatures = List(24) { -4.0 + 5 * kotlin.math.sin((it - 8) * Math.PI / 12) }
        val times = List(24) { "\"2026-12-28T%02d:00\"".format(it) }
        weatherServer.enqueue(
            MockResponse().setBody("""{"hourly":{"time":$times,"temperature_2m":${temperatures.map { Math.round(it * 10) / 10.0 }}}}""")
        )
        click("Прогноз за погодою")
        waitText("Прогноз за добу")
        shot("weather")
    }

    @Test
    fun weatherError() {
        weatherServer.enqueue(MockResponse().setResponseCode(404))
        click("Прогноз за погодою")
        waitText("Дані не знайдено (404)")
        shot("weather_error")
    }

    @Test
    fun login() {
        click("Вхід і захищений звіт")
        click("Увійти")
        waitText("Введіть логін і пароль")
        compose.onNodeWithText("Логін").performTextInput("admin")
        compose.onNodeWithText("Пароль").performTextInput("admin2026")
        shot("login")
        click("Увійти")
        click("Відкрити захищений звіт")
        waitText("Зведення за добу")
        shot("report")
        compose.onNodeWithText("Зіпсувати токен (перевірка)").performScrollTo().performClick()
        click("Відкрити захищений звіт")
        waitText("Потрібен вхід")
        waitText("Тестові користувачі")
    }

    @Test
    fun operatorHasNoAccess() {
        click("Вхід і захищений звіт")
        compose.onNodeWithText("Логін").performTextInput("operator")
        compose.onNodeWithText("Пароль").performTextInput("oper2026")
        click("Увійти")
        click("Відкрити захищений звіт")
        waitText("Недостатньо прав")
        compose.onNodeWithText("Зіпсувати токен (перевірка)").assertDoesNotExist()
        shot("operator")
    }

    @Test
    fun errorsAndLog() {
        click("Помилки мережі")
        click("404")
        waitText("Перевірка коду 404")
        click("503")
        waitText("спроба 2")
        waitText("Запит успішний після повторних спроб")
        shot("errors")
    }
}
