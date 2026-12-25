package ua.mafia.game

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Копія кімнати, яку сервер оновлює частинами.
 * Firebase спершу надсилає всю кімнату, а далі лише те, що змінилося: шлях і нове значення.
 */
class LiveTree {
    private var root: JsonElement = JsonNull

    fun <T> value(type: KSerializer<T>): T? =
        if (root is JsonNull) null else json.decodeFromJsonElement(type, root)

    fun room(): Room? = value(Room.serializer())

    /**
     * Подія потоку. [type]: put — замінити значення за шляхом, patch — замінити лише перелічені ключі.
     * Повертає true, якщо кімната могла змінитися.
     */
    fun apply(type: String, data: String): Boolean {
        if (type != "put" && type != "patch") return false
        val o = json.parseToJsonElement(data).jsonObject
        val path = parts(o["path"]?.jsonPrimitive?.content ?: "/")
        val value = o["data"] ?: JsonNull
        if (type == "put") root = set(root, path, value)
        // Ключ у patch сам може бути шляхом: "game/votes/abc"
        else (value as? JsonObject)?.forEach { (k, v) -> root = set(root, path + parts(k), v) }
        return true
    }

    private fun parts(p: String) = p.split('/').filter { it.isNotEmpty() }

    private fun set(node: JsonElement, path: List<String>, value: JsonElement): JsonElement {
        if (path.isEmpty()) return value
        val old = when (node) {
            is JsonObject -> node
            // Ключі 0, 1, 2… Firebase віддає масивом
            is JsonArray -> node.withIndex().filter { it.value !is JsonNull }.associate { it.index.toString() to it.value }
            else -> emptyMap()
        }
        val child = set(old[path[0]] ?: JsonNull, path.drop(1), value)
        val new = if (child is JsonNull) old - path[0] else old + (path[0] to child)
        // Порожніх вузлів у Firebase не існує
        return if (new.isEmpty()) JsonNull else JsonObject(new)
    }
}

/** Розбирає рядки text/event-stream. Повертає подію (тип, дані), коли вона завершилась. */
class EventLines {
    private var type = ""
    private val data = StringBuilder()

    fun line(l: String): Pair<String, String>? {
        when {
            l.isEmpty() -> {
                val e = if (type.isEmpty()) null else type to data.toString()
                type = ""; data.clear()
                return e
            }
            l.startsWith("event:") -> type = l.substring(6).trim()
            l.startsWith("data:") -> {
                if (data.isNotEmpty()) data.append('\n')
                data.append(l.substring(5).trim())
            }
        }
        return null
    }
}
