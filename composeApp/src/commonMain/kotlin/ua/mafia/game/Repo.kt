package ua.mafia.game

import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.withTimeoutOrNull
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

class ServerError(msg: String) : Exception(msg)

/** Доступ до Firebase Realtime Database через REST API. */
class Repo(rawBase: String) {
    val base: String = normalizeServer(rawBase)

    private fun url(path: String) = "$base/$path.json"

    /** Для запису: сервер не повертає записане назад — менше трафіку. */
    private fun writeUrl(path: String) = "${url(path)}?print=silent"

    /**
     * Стежити за кімнатою: [onRoom] викликається одразу з усією кімнатою, а потім після кожної зміни
     * (null — кімнати немає). Сервер надсилає лише зміни. Працює, поки з'єднання живе; обрив — виняток.
     */
    suspend fun watch(code: String, onAlive: () -> Unit, onRoom: suspend (Room?) -> Unit) {
        http.prepareGet(url("rooms/$code")) {
            header("Accept", "text/event-stream")
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = SILENCE_MS
            }
        }.execute { r ->
            if (!r.status.isSuccess()) check(r)
            val ch = r.bodyAsChannel()
            val tree = LiveTree()
            val lines = EventLines()
            var first = true
            while (true) {
                // Firebase шле keep-alive кожні 30 с: довша тиша означає, що зв'язку вже немає
                val l = withTimeoutOrNull(if (first) FIRST_MS else SILENCE_MS) { Line(ch.readUTF8Line()) }
                    ?: throw ServerError("Сервер мовчить.")
                val e = lines.line(l.text ?: throw ServerError("З'єднання закрито.")) ?: continue
                if (e.first == "cancel" || e.first == "auth_revoked") throw ServerError("Сервер закрив доступ до кімнати.")
                first = false
                onAlive()
                if (tree.apply(e.first, e.second)) onRoom(tree.room())
            }
        }
    }

    private class Line(val text: String?)

    suspend fun getRoom(code: String): Room? {
        val body = check(http.get(url("rooms/$code"))).trim()
        if (body.isEmpty() || body == "null") return null
        return json.decodeFromString(Room.serializer(), body)
    }

    suspend fun exists(code: String): Boolean =
        check(http.get(url("rooms/$code/created"))).trim().let { it.isNotEmpty() && it != "null" }

    /** Часткове оновлення: ключі — шляхи всередині кімнати ("game/votes/abc"), null — видалити. */
    suspend fun patch(code: String, changes: Map<String, JsonElement?>) {
        val body = JsonObject(changes.mapValues { it.value ?: JsonNull }).toString()
        check(http.patch(writeUrl("rooms/$code")) { contentType(ContentType.Application.Json); setBody(body) })
    }

    suspend fun putRoom(code: String, room: Room) {
        val body = json.encodeToString(Room.serializer(), room)
        check(http.put(writeUrl("rooms/$code")) { contentType(ContentType.Application.Json); setBody(body) })
    }

    /** Результат промокоду: [error] — текст помилки для гравця, інакше [products] — що відкрито. */
    data class Redeemed(val error: String? = null, val products: Set<String> = emptySet())

    /**
     * Активувати промокод за донат (Mac і веб). Коди лежать у promo/<КОД>, правила Firebase дозволяють
     * лише один раз записати promo/<КОД>/used. Поле product у коді: "themes" (або його немає) — нуарні теми,
     * "roles" — розширені ролі, "all" — усе разом.
     */
    suspend fun redeem(code: String, deviceId: String): Redeemed {
        val body = check(http.get(url("promo/$code"))).trim()
        if (body.isEmpty() || body == "null") return Redeemed("Такого коду немає. Перевір, чи правильно ти його ввів.")
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
        fun field(k: String) = obj?.get(k)?.toString()?.trim('"')
        val used = field("used")
        if (used != null && used != deviceId) return Redeemed("Цей код уже використано.")
        if (used == null) {
            val r = http.put(url("promo/$code/used")) { contentType(ContentType.Application.Json); setBody("\"$deviceId\"") }
            if (!r.status.isSuccess()) return Redeemed("Цей код уже використано.")
        }
        return Redeemed(products = when (field("product")) {
            "roles" -> setOf(ROLES_PRODUCT)
            "all" -> setOf(THEMES_PRODUCT, ROLES_PRODUCT)
            else -> setOf(THEMES_PRODUCT)
        })
    }

    suspend fun deleteRoom(code: String) {
        check(http.delete(url("rooms/$code")))
    }

    private suspend fun check(r: HttpResponse): String {
        val text = r.bodyAsText()
        if (!r.status.isSuccess()) throw ServerError(
            when (r.status.value) {
                401, 403 -> "Сервер заборонив доступ. Перевір правила (Rules) у Firebase."
                404 -> "Сервер не знайдено. Перевір адресу бази."
                else -> "Помилка сервера ${r.status.value}"
            }
        )
        return text
    }

    companion object {
        /** Скільки чекати першої відповіді потоку й скільки терпіти тишу потім. */
        private const val FIRST_MS = 10_000L
        private const val SILENCE_MS = 35_000L

        fun normalizeServer(s: String): String {
            var x = s.trim().trimEnd('/')
            if (x.isEmpty()) return x
            if (!x.startsWith("http://") && !x.startsWith("https://")) x = "https://$x"
            return x
        }
    }
}
