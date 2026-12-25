package ua.mafia.game

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals

class StartTest {
    private class Memory(vararg saved: Pair<String, String>) : Platform {
        val data = mutableMapOf(*saved)
        override val updateKey: String? = null
        override val label = "тест"
        override fun load(key: String) = data[key]
        override fun save(key: String, value: String?) { if (value == null) data.remove(key) else data[key] = value }
        override fun share(text: String): String? = null
        override fun startRoom() = "12345"
    }

    /** Гравець зі збереженим іменем відкриває посилання-запрошення: раніше веб-версія на цьому падала. */
    @Test fun inviteLinkWithSavedNameStarts() {
        val scope = CoroutineScope(Job().apply { cancel() } + Dispatchers.Default)
        assertEquals("12345", GameViewModel(Memory("name" to "Аня", "terms" to TERMS_VERSION), scope).joinCode)
        assertEquals("12345", GameViewModel(Memory("name" to "Аня"), scope).joinCode)
        scope.cancel()
    }
}
