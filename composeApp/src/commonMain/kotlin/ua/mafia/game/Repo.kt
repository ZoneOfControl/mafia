package ua.mafia.game

import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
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
        check(http.patch(url("rooms/$code")) { contentType(ContentType.Application.Json); setBody(body) })
    }

    suspend fun putRoom(code: String, room: Room) {
        val body = json.encodeToString(Room.serializer(), room)
        check(http.put(url("rooms/$code")) { contentType(ContentType.Application.Json); setBody(body) })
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
        fun normalizeServer(s: String): String {
            var x = s.trim().trimEnd('/')
            if (x.isEmpty()) return x
            if (!x.startsWith("http://") && !x.startsWith("https://")) x = "https://$x"
            return x
        }
    }
}
