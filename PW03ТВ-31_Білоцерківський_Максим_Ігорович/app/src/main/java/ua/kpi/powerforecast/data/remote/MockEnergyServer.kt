package ua.kpi.powerforecast.data.remote

import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/**
 * Імітаційний сервер у вигляді перехоплювача OkHttp. Запит проходить увесь шлях Retrofit
 * (серіалізація, заголовки, коди відповіді), але в мережу не виходить.
 */
class MockEnergyServer(private val now: () -> Long = { System.currentTimeMillis() / 1000 }) : Interceptor {

    /** Скільки секунд діє виданий токен. */
    var tokenLifetime = 300L

    private val gson = Gson()
    private val users = mapOf(
        "admin" to ("admin2026" to UserRole.ADMIN),
        "operator" to ("oper2026" to UserRole.OPERATOR)
    )
    private val failures = mutableMapOf<Int, Int>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath
        return when {
            path == "/login" -> login(request)
            path == "/consumption" -> answer(request, 200, consumptionJson)
            path == "/secure/report" -> report(request)
            path.startsWith("/status/") -> status(request, path.substringAfterLast('/').toInt())
            else -> answer(request, 404)
        }
    }

    private fun login(request: Request): Response {
        val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
        val credentials = gson.fromJson(body, LoginRequest::class.java)
        val (password, role) = users[credentials.login] ?: return answer(request, 401)
        if (password != credentials.password) return answer(request, 401)
        val token = Jwt.create(TokenPayload(credentials.login, role, now() + tokenLifetime), SECRET)
        return answer(request, 200, gson.toJson(LoginResponse(token)))
    }

    /** 401, якщо токена немає, він підроблений або прострочений; 403, якщо роль не дозволяє доступ. */
    private fun report(request: Request): Response {
        val token = request.header("Authorization")?.removePrefix("Bearer ") ?: return answer(request, 401)
        if (!Jwt.isSignatureValid(token, SECRET)) return answer(request, 401)
        val payload = Jwt.decode(token)
        return when {
            payload == null || payload.exp <= now() -> answer(request, 401)
            payload.role != UserRole.ADMIN -> answer(request, 403)
            else -> answer(request, 200, """{"title":"Зведення за добу","total":15840.5,"limit":18000}""")
        }
    }

    /** 503 двічі закінчується помилкою, а третій запит успішний: так видно роботу повторних спроб. */
    private fun status(request: Request, code: Int): Response {
        if (code == 503) {
            val attempt = (failures[code] ?: 0) + 1
            failures[code] = attempt % 3
            if (attempt == 3) return answer(request, 200, "{}")
        }
        return answer(request, code)
    }

    private fun answer(request: Request, code: Int, json: String = "{}"): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("Mock")
        .body(json.toResponseBody("application/json".toMediaType()))
        .build()

    private companion object {
        const val SECRET = "mock-secret-for-practical-work"
        val consumptionJson = """
            [
              {"id":"s1","name":"Насосна станція","type":"INDUSTRY","energy_kwh":3120.0},
              {"id":"s2","name":"Школа № 12","type":"PUBLIC","energy_kwh":196.8},
              {"id":"s3","name":"Житловий будинок","type":"RESIDENTIAL","energy_kwh":462.3},
              {"id":"s4","name":"Торговий центр","type":"COMMERCIAL","energy_kwh":2840.7},
              {"id":"s5","name":"Лікарня","type":"PUBLIC","energy_kwh":1575.2}
            ]
        """.trimIndent()
    }
}
