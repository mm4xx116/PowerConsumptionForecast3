package ua.kpi.powerforecast.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParseException
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class UserRole(val title: String) { ADMIN("Адміністратор"), OPERATOR("Оператор") }

/** Корисна частина токена: хто увійшов, з якою роллю і до якого моменту (секунди Unix). */
data class TokenPayload(val sub: String, val role: UserRole, val exp: Long)

/**
 * Мінімальна реалізація JWT (заголовок.дані.підпис HS256).
 * Клієнт лише читає дані, а підпис перевіряє сервер, бо тільки він знає ключ.
 */
object Jwt {
    private val gson = Gson()
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    fun create(payload: TokenPayload, secret: String): String {
        val content = encode("""{"alg":"HS256","typ":"JWT"}""") + "." + encode(gson.toJson(payload))
        return "$content.${sign(content, secret)}"
    }

    /** Повертає null, якщо рядок не схожий на токен. */
    fun decode(token: String): TokenPayload? {
        val parts = token.split(".")
        if (parts.size != 3) return null
        return try {
            gson.fromJson(String(Base64.getUrlDecoder().decode(parts[1])), TokenPayload::class.java)
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: JsonParseException) {
            null
        }
    }

    fun isSignatureValid(token: String, secret: String): Boolean =
        token.count { it == '.' } == 2 && sign(token.substringBeforeLast('.'), secret) == token.substringAfterLast('.')

    private fun encode(text: String) = encoder.encodeToString(text.toByteArray())

    private fun sign(content: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
        return encoder.encodeToString(mac.doFinal(content.toByteArray()))
    }
}
