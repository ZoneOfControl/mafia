package ua.mafia.game

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HiddenTest {
    private val roles = mapOf(
        "maf" to Role.MAFIA, "don" to Role.DON, "she" to Role.SHERIFF, "ser" to Role.SERGEANT,
        "doc" to Role.DOCTOR, "lov" to Role.LOVER, "civ" to Role.CIVILIAN,
    )
    private val room = Room(host = "civ", created = 1, secure = true, hidden = true,
        players = roles.keys.associateWith { Player(name = it, joined = 1, v = HIDDEN_V) } + ("eye" to Player(name = "eye", joined = 9, v = HIDDEN_V)))
    private val game = Game(
        state = State.NIGHT, round = 2, phase = "night-2", rev = 5, roles = roles.mapValues { it.value.name },
        night = mapOf("maf" to Action("night-2", "civ")), notes = mapOf("she" to mapOf("n001" to "maf — МАФІЯ.")),
        lastHeal = "doc", selfHealUsed = true, lastVisit = "civ",
    )

    private fun secrets(g: Game) = Secrets(Hidden.truth(g), Hidden.views(room, g),
        team = TeamBox(g.night, mapOf("k" to Msg(from = "maf", text = "таємно", ch = Channel.MAFIA))))
    /** Те, що сервер віддасть гравцеві. */
    private fun given(g: Game, me: String): Secrets {
        val s = secrets(g)
        val own = Secrets(view = s.view.filterKeys { it == me })
        return when (Hidden.access(room.copy(game = Hidden.open(room, g)), own, me)) {
            Hidden.Access.ALL -> s
            Hidden.Access.TEAM -> own.copy(team = s.team)
            else -> own
        }
    }
    private fun seen(g: Game, me: String) = Hidden.merge(room.copy(game = Hidden.open(room, g)), given(g, me), me)

    @Test fun openPartHasNoSecrets() {
        val text = json.encodeToString(Game.serializer(), Hidden.open(room, game))
        Role.entries.forEach { assertFalse("\"${it.name}\"" in text, it.name) }
        assertFalse("МАФІЯ" in text)
        assertEquals(emptyMap(), Hidden.open(room, game).night)
        assertEquals("", Hidden.open(room, game).lastHeal)
        assertEquals(roles.keys, Hidden.open(room, game).roles.keys)
    }

    @Test fun deadRoleIsOpenOnlyIfRoomSaysSo() {
        val g = game.copy(dead = mapOf("don" to 1))
        assertEquals(Role.DON.name, Hidden.open(room, g).roles["don"])
        assertEquals(UNKNOWN, Hidden.open(room.copy(settings = Settings(openRoles = false)), g).roles["don"])
    }

    @Test fun everyoneSeesOnlyTheirOwn() {
        assertEquals(setOf("she"), seen(game, "she").game.let { g -> g.roles.keys.filter { g.role(it) != null }.toSet() })
        assertEquals(setOf("maf", "don"), seen(game, "don").game.let { g -> g.roles.keys.filter { g.role(it) != null }.toSet() })
        assertEquals("maf — МАФІЯ.", seen(game, "she").game.notes["she"]?.get("n001"))
        assertEquals(null, seen(game, "doc").game.notes["she"])
        assertTrue(seen(game, "doc").chat.isEmpty())
        assertEquals("таємно", seen(game, "don").chat["k"]?.text)
        assertEquals("civ", seen(game, "don").game.night["maf"]?.target)
        assertEquals(null, seen(game, "eye").game.role("eye"))
    }

    @Test fun rulesWorkOnPartialKnowledge() {
        // Кожен гравець має ті самі варіанти ходу, що й за повного знання
        val sheriffDead = game.copy(dead = mapOf("she" to 1))
        for (g in listOf(game, sheriffDead)) for (id in g.aliveIds) {
            assertEquals(g.actOf(id), seen(g, id).game.actOf(id), id)
            assertEquals(Logic.nightTargets(g, id), Logic.nightTargets(seen(g, id).game, id), id)
        }
        assertEquals(NightAct.CHECK_MAFIA, seen(sheriffDead, "ser").game.actOf("ser"))
    }

    @Test fun hostAndDeadKnowEverything() {
        assertEquals(game.roles, seen(game, "civ").game.roles)
        assertEquals(game.roles, seen(game.copy(dead = mapOf("doc" to 1)), "doc").game.roles)
    }

    @Test fun narratorLeadsInsteadOfHost() {
        val r = room.copy(settings = Settings(human = true, narratorId = "eye"), game = Hidden.open(room, game))
        assertEquals("eye", Hidden.boss(r))
        assertEquals(Hidden.Access.OWN, Hidden.access(r, Secrets(), "civ"))
        assertEquals(Hidden.Access.ALL, Hidden.access(r, Secrets(), "eye"))
        assertEquals("civ", Hidden.boss(r.copy(players = r.players - "eye")))
    }

    @Test fun nothingIsHiddenAfterTheEnd() {
        val over = game.copy(state = State.OVER, winner = Team.TOWN.name)
        assertEquals(over.roles, Hidden.open(room, over).roles)
        assertEquals(over.notes, Hidden.open(room, over).notes)
    }

    @Test fun ordinaryRoomHasNoNewFields() {
        // Правила, опубліковані для 1.8.2, відхиляють невідомі поля гравця й кімнати
        val r = Room(host = "a", created = 1, players = mapOf("a" to Player("a", 1, 1)), game = Logic.start(
            Room(host = "a", players = (1..5).associate { "p$it" to Player("p$it", it.toLong()) }), 0, Random(1)))
        val text = json.encodeToString(Room.serializer(), r)
        listOf("\"hidden\"", "\"v\"", "\"rev\"", "\"ask\"", "sheriffOut").forEach { assertFalse(it in text, it) }
    }
}
