package ua.mafia.game

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Те, що відрізняється між Android, Mac і браузером. Решта коду спільна. */
interface Platform {
    /** Ключ у version.json з посиланням на оновлення (null — оновлювати не треба, як у вебі). */
    val updateKey: String?
    val updateLabel: String get() = "Оновити"
    val isWeb: Boolean get() = false
    /** Назва платформи для відгуку («Android», «Mac», «веб»). */
    val label: String
    /** Сторінка гри в магазині застосунків, щоб поставити оцінку (null — немає). */
    val storeUrl: String? get() = null
    /** Покупки в застосунку: лише Android (Google Play). */
    val store: Store? get() = null

    fun load(key: String): String?
    fun save(key: String, value: String?)

    /** Поділитися запрошенням. Повертає повідомлення для гравця або null. */
    fun share(text: String): String?

    fun sound(s: Sound) {}

    /** Відкрити посилання в браузері. */
    fun openUrl(url: String) {}

    /** Код кімнати, з яким відкрили застосунок (посилання-запрошення у вебі). */
    fun startRoom(): String? = null

    /** Подія для аналітики («створив кімнату», «почав партію»…). На Mac, у вебі й без Firebase — нічого. */
    fun track(event: String, params: Map<String, Any> = emptyMap()) {}

    /** Встановити оновлення. Повертає текст для гравця або null. */
    suspend fun install(info: UpdateInfo, progress: (Float) -> Unit): String? = null
}

enum class Sound { NIGHT, DAY, VOTE, DEATH, TURN, WIN }

data class UpdateInfo(val versionCode: Int, val versionName: String, val url: String, val notes: String)

const val REPO_URL = "https://github.com/ZoneOfControl/mafia"
const val WEB_URL = "https://zoneofcontrol.github.io/mafia/"
/** Особисті повідомлення автора в Telegram (запрошення в бета-тест, промокоди за донат). */
const val AUTHOR_TG = "https://t.me/bletchtopridumat"
/** Банка для донатів за нуарні теми (Mac і веб). Порожньо — кнопки «Задонатити» немає. */
const val DONATE_URL = "https://send.monobank.ua/jar/2YHENoyBc6"
const val PRIVACY_URL = "https://zoneofcontrol.github.io/mafia/privacy.html"

/** Рушій HTTP для платформи (явно, без пошуку через ServiceLoader — щоб R8 нічого не зламав). */
expect fun httpClient(block: io.ktor.client.HttpClientConfig<*>.() -> Unit): HttpClient

val http = httpClient {
    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        requestTimeoutMillis = 20_000
    }
    expectSuccess = false
}

/** Перевірка оновлень: читає version.json з GitHub. */
object UpdateCheck {
    const val VERSION_URL = "https://raw.githubusercontent.com/ZoneOfControl/mafia/main/update/version.json"

    suspend fun check(pf: Platform): UpdateInfo? {
        val key = pf.updateKey ?: return null
        val r = http.get("$VERSION_URL?t=${now() / 60000}") { header("Cache-Control", "no-cache") }
        if (!r.status.isSuccess()) return null
        val o = json.parseToJsonElement(r.bodyAsText()).jsonObject
        fun s(k: String) = o[k]?.jsonPrimitive?.content ?: ""
        val info = UpdateInfo(
            versionCode = o["versionCode"]?.jsonPrimitive?.intOrNull ?: 0,
            versionName = s("versionName"),
            url = s(key),
            notes = s("notes"),
        )
        return if (info.versionCode > BuildInfo.VERSION_CODE && info.url.isNotBlank()) info else null
    }
}

/** Поточний час у мс (однаково на всіх платформах). */
fun now(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

/** Ноти сигналу: частота (Гц, 0 — пауза) і тривалість (мс). */
val Sound.notes: List<Pair<Int, Int>> get() = when (this) {
    Sound.NIGHT -> listOf(523 to 160, 392 to 160, 330 to 160, 262 to 360)
    Sound.DAY -> listOf(523 to 120, 659 to 120, 784 to 220)
    Sound.VOTE -> listOf(880 to 110, 0 to 60, 880 to 160)
    Sound.DEATH -> listOf(392 to 220, 311 to 220, 233 to 420)
    Sound.TURN -> listOf(988 to 90, 1319 to 140)
    Sound.WIN -> listOf(523 to 120, 659 to 120, 784 to 120, 1047 to 360)
}
