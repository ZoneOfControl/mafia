package ua.mafia.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveTest {
    private val full = json.encodeToString(Room.serializer(), Room(
        name = "Кімната", host = "a", created = 1,
        players = mapOf("a" to Player("Аня", 1, 1), "b" to Player("Богдан", 2, 2)),
    ))

    private fun tree() = LiveTree().apply { assertTrue(apply("put", """{"path":"/","data":$full}""")) }

    @Test fun smallChangesApply() {
        val t = tree()
        t.apply("put", """{"path":"/players/b/seen","data":77}""")
        t.apply("patch", """{"path":"/","data":{"game/votes/b":{"phase":"vote-1","target":"a"},"host":"b"}}""")
        t.apply("patch", """{"path":"/chat","data":{"001_x":{"text":"Привіт","t":5,"ch":"all"}}}""")
        val r = t.room()!!
        assertEquals(77, r.players["b"]!!.seen)
        assertEquals("a", r.game.votes["b"]!!.target)
        assertEquals("b", r.host)
        assertEquals("Привіт", r.chat["001_x"]!!.text)
        assertEquals("Кімната", r.name)
    }

    @Test fun nullRemoves() {
        val t = tree()
        t.apply("patch", """{"path":"/","data":{"players/b":null}}""")
        assertEquals(setOf("a"), t.room()!!.players.keys)
        t.apply("put", """{"path":"/","data":null}""")
        assertNull(t.room())
    }

    @Test fun keepAliveChangesNothing() = assertFalse(tree().apply("keep-alive", "null"))

    @Test fun linesBecomeEvents() {
        val p = EventLines()
        assertNull(p.line("event: put"))
        assertNull(p.line("data: {\"path\":\"/\",\"data\":null}"))
        assertEquals("put" to "{\"path\":\"/\",\"data\":null}", p.line(""))
        assertNull(p.line(""))
    }

    @Test fun spectatorSeesNoSecrets() {
        val g = Game(state = State.NIGHT, phase = "night-1", roles = mapOf("a" to "MAFIA", "b" to "CIVILIAN", "d" to "DOCTOR"), dead = mapOf("d" to 1))
        val r = Room(host = "a", players = listOf("a", "b", "c", "d").associateWith { Player(it) }, game = g)
        assertFalse(r.canSeeRole("c", "a"))
        assertTrue(r.canSeeRole("c", "d"))                       // роль загиблого місто вже знає
        assertFalse(r.omniscient("c"))
        assertEquals(listOf(Channel.ALL), r.readable("c"))
        assertTrue(r.writable("c", Channel.ALL) != null && r.writable("c", Channel.DEAD) != null)
        assertTrue(r.omniscient("d") && r.canSeeRole("d", "a"))  // загиблий бачить усе, як і раніше
        assertTrue(r.copy(game = g.copy(state = State.OVER)).canSeeRole("c", "a"))
    }
}
