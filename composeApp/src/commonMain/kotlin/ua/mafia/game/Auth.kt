package ua.mafia.game

import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Анонімний вхід Firebase: без пошти й пароля, лише технічний ідентифікатор пристрою.
 * Потрібен тільки в захищених кімнатах, щоб сервер відрізняв гравців. Вхід виконується, коли така кімната трапилась.
 * [host] — адреса емулятора для тестів; порожньо — справжні сервери Google.
 */
class Auth(private val pf: Platform, private val host: String = "") {
    private var token = ""
    private var taken = 0L
    private var until = 0L
    private val lock = Mutex()

    var uid = pf.load("uid") ?: ""
        private set

    private fun at(service: String) = if (host.isEmpty()) "https://$service" else "$host/$service"

    /**
     * Чинний ключ доступу; за потреби оновлює його або входить уперше. [key] — публічний ключ проєкту Firebase.
     * [renew] — сервер не прийняв ключ: беремо новий, якщо цей не щойно отримано.
     */
    suspend fun token(key: String, renew: Boolean = false): String = lock.withLock {
        if (token.isNotEmpty() && now() < until && !(renew && now() - taken > RENEW_MS)) return token
        val saved = pf.load("auth")
        // Збережений вхід міг бути видалений на сервері — тоді входимо наново
        if (saved != null) call(at("securetoken.googleapis.com/v1/token?key=$key"),
            "grant_type" to "refresh_token", "refresh_token" to saved)?.let { o ->
            return keep(o["id_token"].str(), o["refresh_token"].str(), o["user_id"].str(), o["expires_in"].str())
        }
        val o = call(at("identitytoolkit.googleapis.com/v1/accounts:signUp?key=$key"), "returnSecureToken" to "true")
            ?: throw ServerError("Не вдалося увійти на сервер. Спробуй ще раз.")
        return keep(o["idToken"].str(), o["refreshToken"].str(), o["localId"].str(), o["expiresIn"].str())
    }

    /** Видалити технічний ідентифікатор на сервері й на пристрої. */
    suspend fun delete(key: String) {
        if (pf.load("auth") == null) return
        call(at("identitytoolkit.googleapis.com/v1/accounts:delete?key=$key"), "idToken" to token(key))
        token = ""; uid = ""
        pf.save("auth", null); pf.save("uid", null)
    }

    private fun keep(id: String, refresh: String, user: String, seconds: String): String {
        token = id; uid = user
        taken = now()
        until = taken + ((seconds.toLongOrNull() ?: 3600) - 300) * 1000
        pf.save("auth", refresh); pf.save("uid", user)
        return id
    }

    /** null — сервер відмовив; немає мережі — виняток. */
    private suspend fun call(url: String, vararg body: Pair<String, String>): JsonObject? {
        val r = http.post(url) {
            contentType(ContentType.Application.Json)
            setBody(JsonObject(body.associate { it.first to JsonPrimitive(it.second) }).toString())
        }
        val text = r.bodyAsText()
        if (r.status.isSuccess()) return json.parseToJsonElement(text).jsonObject
        if (r.status.value in 400..403) return null
        throw ServerError("Сервер входу не відповідає (${r.status.value}).")
    }

    private fun JsonElement?.str() = this?.jsonPrimitive?.content ?: ""

    private companion object { const val RENEW_MS = 5 * 60_000L }
}
