package ua.mafia.game

import kotlin.test.Test
import kotlin.test.assertEquals

class ChatTest {
    @Test fun mafiaDraftKeepsMafiaChat() {
        assertEquals(Channel.MAFIA, nextChannel(Channel.MAFIA, Channel.ALL, "вбиваємо Олю", canWrite = true))
    }

    @Test fun otherwiseChatFollowsPhase() {
        assertEquals(Channel.ALL, nextChannel(Channel.MAFIA, Channel.ALL, "", canWrite = true))
        assertEquals(Channel.MAFIA, nextChannel(Channel.ALL, Channel.MAFIA, "чернетка", canWrite = true))
        assertEquals(Channel.DEAD, nextChannel(Channel.MAFIA, Channel.DEAD, "чернетка", canWrite = false))
    }

    @Test fun playersPlural() {
        assertEquals(listOf("1 гравець", "4 гравці", "5 гравців", "12 гравців", "21 гравець"), listOf(1, 4, 5, 12, 21).map(::playersText))
    }
}
