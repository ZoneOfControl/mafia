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
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

open class ServerError(msg: String) : Exception(msg)

/** Сервер не пускає: ми не маємо права, наприклад не гравець цієї захищеної кімнати. */
class Denied : ServerError("Сервер заборонив доступ. Перевір правила (Rules) у Firebase.")

/** Спільні налаштування гри на сервері (config): чи створювати захищені кімнати, чи ховати в них ролі й публічний ключ для входу. */
@kotlinx.serialization.Serializable
data class Config(val protect: Boolean = false, val hide: Boolean = false, val key: String = "")

/** Доступ до Firebase Realtime Database через REST API. */
class Repo(rawBase: String, private val token: (suspend (renew: Boolean) -> String)? = null) {
    val base: String = normalizeServer(rawBase)

    private fun url(path: String) = "$base/$path.json"

    /** Для запису: сервер не повертає записане назад — менше трафіку. */
    private fun writeUrl(path: String) = "${url(path)}?print=silent"

    /** Запит від імені гравця, якщо кімната захищена. Не пускають — можливо, вхід застарів: оновлюємо його й пробуємо ще раз. */
    private suspend fun <T> signed(url: String, block: suspend (String) -> T): T {
        val t = token ?: return block(url)
        val u = url + (if ('?' in url) "&" else "?") + "auth="
        val used = t(false)
        return try { block(u + used) } catch (e: Denied) {
            val renewed = t(true)
            if (renewed == used) throw e
            block(u + renewed)
        }
    }

    suspend fun config(): Config = try {
        val body = check(http.get(url("config"))).trim()
        if (body.isEmpty() || body == "null") Config() else json.decodeFromString(Config.serializer(), body)
    } catch (e: Denied) { Config() }      // правила ще не знають про config

    suspend fun isSecure(code: String): Boolean = check(http.get(url("rooms/$code/secure"))).trim() == "true"

    /** Чи прихована кімната. Старі правила бази про це поле не знають і не пускають — тоді й кімнат таких немає. */
    suspend fun isHidden(code: String): Boolean =
        try { check(http.get(url("rooms/$code/hidden"))).trim() == "true" } catch (e: Denied) { false }

    suspend fun watch(code: String, onAlive: () -> Unit, onRoom: suspend (Room?) -> Unit) =
        watchAt("rooms/$code", Room.serializer(), onAlive, onRoom)

    /**
     * Стежити за вузлом бази: [onValue] викликається одразу з усім вмістом, а потім після кожної зміни
     * (null — вузла немає). Сервер надсилає лише зміни. Працює, поки з'єднання живе; обрив — виняток.
     */
    suspend fun <V> watchAt(path: String, type: KSerializer<V>, onAlive: () -> Unit, onValue: suspend (V?) -> Unit) = signed(url(path)) { address ->
        http.prepareGet(address) {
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
                if (tree.apply(e.first, e.second)) onValue(tree.value(type))
            }
        }
    }

    private class Line(val text: String?)

    suspend fun getRoom(code: String): Room? = getAt("rooms/$code", Room.serializer())

    suspend fun <V> getAt(path: String, type: KSerializer<V>): V? {
        val body = signed(url(path)) { check(http.get(it)) }.trim()
        if (body.isEmpty() || body == "null") return null
        return json.decodeFromString(type, body)
    }

    /**
     * Таємна частина кімнати [r], яку дозволено читати гравцеві [me] (решта — порожня).
     * Відкрита й таємна частини пишуться одним запитом, тож тут вона не старша за [r].
     */
    suspend fun secrets(code: String, r: Room, me: String): Secrets {
        val at = "secrets/$code"
        return when (Hidden.access(r, Secrets(), me)) {
            Hidden.Access.NONE -> Secrets()
            Hidden.Access.ALL -> getAt(at, Secrets.serializer()) ?: Secrets()
            else -> {
                val v = getAt("$at/view/$me", View.serializer()) ?: return Secrets()
                val own = Secrets(view = mapOf(me to v))
                if (v.mafia) own.copy(team = getAt("$at/team", TeamBox.serializer()) ?: TeamBox())
                else own.copy(night = getAt("$at/night/$me", Action.serializer())?.let { mapOf(me to it) }.orEmpty())
            }
        }
    }

    suspend fun exists(code: String): Boolean =
        check(http.get(url("rooms/$code/created"))).trim().let { it.isNotEmpty() && it != "null" }

    /** Часткове оновлення: ключі — шляхи всередині кімнати ("game/votes/abc"), null — видалити. */
    suspend fun patch(code: String, changes: Map<String, JsonElement?>) = patchAt("rooms/$code", changes)

    /** Те саме від кореня бази: змінює відкриту й таємну частини кімнати разом — або все, або нічого. */
    suspend fun patchAll(changes: Map<String, JsonElement?>) = patchAt("", changes)

    private suspend fun patchAt(path: String, changes: Map<String, JsonElement?>) {
        val body = JsonObject(changes.mapValues { it.value ?: JsonNull }).toString()
        signed(writeUrl(path)) { check(http.patch(it) { contentType(ContentType.Application.Json); setBody(body) }) }
    }

    suspend fun putRoom(code: String, room: Room) {
        val body = json.encodeToString(Room.serializer(), room)
        signed(writeUrl("rooms/$code")) { check(http.put(it) { contentType(ContentType.Application.Json); setBody(body) }) }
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

    suspend fun deleteRoom(code: String, hidden: Boolean = false) {
        if (hidden) patchAll(mapOf("rooms/$code" to null, "secrets/$code" to null))
        else signed(url("rooms/$code")) { check(http.delete(it)) }
    }

    private suspend fun check(r: HttpResponse): String {
        val text = r.bodyAsText()
        if (r.status.value == 401 || r.status.value == 403) throw Denied()
        if (!r.status.isSuccess()) throw ServerError(
            when (r.status.value) {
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
