package ua.kpi.powerforecast

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ua.kpi.powerforecast.data.local.ConsumptionDatabase
import ua.kpi.powerforecast.data.remote.ApiException
import ua.kpi.powerforecast.data.remote.Jwt
import ua.kpi.powerforecast.data.remote.TokenPayload
import ua.kpi.powerforecast.data.remote.UserRole
import ua.kpi.powerforecast.domain.ConsumerType

/** Репозиторії перевіряються разом із Retrofit, Gson, Room і перехоплювачами. */
@RunWith(RobolectricTestRunner::class)
class NetworkTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val weatherServer = MockWebServer()
    private var online = true
    private lateinit var container: AppContainer

    @Before
    fun setUp() {
        weatherServer.start()
        container = AppContainer(
            context, weatherServer.url("/").toString(), { online },
            Room.inMemoryDatabaseBuilder(context, ConsumptionDatabase::class.java).build()
        )
        container.tokens.save(null)
        container.errorLog.clear()
    }

    @After
    fun tearDown() {
        container.database.close()
        weatherServer.shutdown()
    }

    @Test
    fun refreshKeepsLocalRecords() = runBlocking {
        container.consumption.add("Мій будинок", ConsumerType.RESIDENTIAL, 12.5)
        assertEquals(5, container.consumption.refresh().getOrThrow())
        val items = container.consumption.items.first()
        assertEquals(6, items.size)
        assertEquals(1, items.count { it.local })
    }

    @Test
    fun weatherIsParsedAndCached() = runBlocking {
        weatherServer.enqueue(
            MockResponse().setBody("""{"hourly":{"time":["2026-12-28T00:00","2026-12-28T01:00","2026-12-28T02:00"],"temperature_2m":[-3.5,null,-4.1]}}""")
        )
        val hours = container.weather.today().getOrThrow()
        assertEquals(listOf("00:00", "02:00"), hours.map { it.hour })
        assertEquals(-3.5, hours.first().temperature, 1e-9)
        container.weather.today().getOrThrow()
        assertEquals("друга відповідь береться з кешу", 1, weatherServer.requestCount)
    }

    @Test
    fun serverErrorIsRetried() = runBlocking {
        repeat(2) { weatherServer.enqueue(MockResponse().setResponseCode(500)) }
        weatherServer.enqueue(MockResponse().setBody("""{"hourly":{"time":["2026-12-28T00:00"],"temperature_2m":[1.0]}}"""))
        assertTrue(container.weather.today().isSuccess)
        assertEquals(3, weatherServer.requestCount)
        assertEquals(2, container.errorLog.read().size)
    }

    @Test
    fun clientErrorIsNotRetried() = runBlocking {
        weatherServer.enqueue(MockResponse().setResponseCode(404))
        assertEquals("Дані не знайдено (404)", container.weather.today().exceptionOrNull()?.message)
        assertEquals(1, weatherServer.requestCount)
    }

    @Test
    fun brokenJsonAndOffline() = runBlocking {
        weatherServer.enqueue(MockResponse().setBody("<html>"))
        assertEquals("Сервер повернув некоректні дані", container.weather.today().exceptionOrNull()?.message)
        online = false
        assertEquals("Немає підключення до інтернету", container.weather.today().exceptionOrNull()?.message)
        assertEquals(1, weatherServer.requestCount)
    }

    @Test
    fun loginAndRoles() = runBlocking {
        assertEquals("Неправильний логін або пароль", container.auth.login("admin", "123").exceptionOrNull()?.message)
        assertEquals(401, code { container.auth.report() })

        container.auth.login("operator", "oper2026").getOrThrow()
        assertEquals(UserRole.OPERATOR, container.auth.user.first()?.role)
        assertEquals(403, code { container.auth.report() })

        container.auth.login("admin", "admin2026").getOrThrow()
        assertEquals(15840.5, container.auth.report().getOrThrow().total!!, 1e-9)
        container.auth.corruptToken()
        assertEquals(401, code { container.auth.report() })
    }

    @Test
    fun expiredTokenIsRejected() = runBlocking {
        container.server.tokenLifetime = -1
        container.auth.login("admin", "admin2026").getOrThrow()
        assertEquals(401, code { container.auth.report() })
    }

    @Test
    fun jwtDetectsChanges() {
        val token = Jwt.create(TokenPayload("admin", UserRole.ADMIN, 100), "key")
        assertEquals("admin", Jwt.decode(token)?.sub)
        assertTrue(Jwt.isSignatureValid(token, "key"))
        assertFalse(Jwt.isSignatureValid(token, "other"))
        assertNull(Jwt.decode("not a token"))
        assertNull(Jwt.decode("a.%%%.c"))
    }

    private suspend fun code(request: suspend () -> Result<*>): Int? = (request().exceptionOrNull() as? ApiException)?.code
}
