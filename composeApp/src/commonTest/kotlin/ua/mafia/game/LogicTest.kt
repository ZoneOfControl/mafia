package ua.mafia.game

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogicTest {
    private fun room(n: Int, s: Settings = Settings()): Room {
        val players = (1..n).associate { "p$it" to Player(name = "Гравець $it", joined = it.toLong()) }
        return Room(host = "p1", players = players, settings = s)
    }

    /** Кімната з наперед заданими ролями в нічній фазі першого раунду. */
    private fun game(vararg roles: Pair<String, Role>, s: Settings = Settings(auto = false)): Room {
        val r = room(roles.size, s)
        val ids = r.players.keys.sorted()
        val g = Game(state = State.NIGHT, round = 1, phase = "night-1", phaseEnd = 100,
            roles = roles.associate { (id, role) -> id to role.name })
        check(ids.containsAll(g.roles.keys))
        return r.copy(game = g)
    }

    private fun Room.act(id: String, t: String, t2: String = "") =
        copy(game = game.copy(night = game.night + (id to Action(game.phase, t, t2))))

    private fun Room.vote(id: String, t: String) =
        copy(game = game.copy(votes = game.votes + (id to Action(game.phase, t))))

    private fun Room.next(now: Long = 1000) = copy(game = Logic.advance(this, now, Random(1)))

    @Test fun defaultsKeepMafiaUnderHalf() {
        for (n in MIN_PLAYERS..MAX_PLAYERS) {
            val r = room(n)
            assertNull(Logic.startError(r), "n=$n")
            val roles = Logic.roleList(Logic.effective(r), n)
            assertEquals(n, roles.size)
            assertTrue(roles.count { it.isMafia } * 2 < n)
        }
    }

    @Test fun startErrors() {
        assertNotNull(Logic.startError(room(3)))
        assertNotNull(Logic.startError(room(4, Settings(auto = false, mafia = 2))))
        assertNotNull(Logic.startError(room(4, Settings(auto = false, mafia = 1, lover = true, maniac = true, journalist = true))))
    }

    @Test fun humanNarratorGetsNoRole() {
        val r = room(5, Settings(human = true, narratorId = "p2"))
        val g = Logic.start(r, 0, Random(3))
        assertEquals(4, g.roles.size)
        assertTrue("p2" !in g.roles)
        assertEquals(State.NIGHT, g.state)
    }

    @Test fun mafiaKillsAndDoctorSaves() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.DOCTOR, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN, "p5" to Role.SHERIFF)
        r = r.act("p1", "p3").act("p2", "p3").act("p5", "p1").next()
        assertEquals(State.DAY, r.game.state)
        assertTrue(r.game.dead.isEmpty())
        assertTrue(r.game.notes["p5"]!!.values.first().contains("МАФІЯ"))
        assertEquals("p3", r.game.lastHeal)
        // наступна ніч: лікар не може лікувати p3 вдруге
        assertTrue("p3" !in Logic.nightTargets(r.game.copy(state = State.NIGHT), "p2"))
    }

    @Test fun mafiaKillWorks() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.DOCTOR, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN, "p5" to Role.CIVILIAN)
        r = r.act("p1", "p4").act("p2", "p2").next()
        assertEquals(mapOf("p4" to 1), r.game.dead)
        assertTrue(r.game.selfHealUsed)
        assertTrue(r.game.news.contains("Гравець 4"))
    }

    @Test fun donBreaksMafiaTie() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.DON, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.SHERIFF, "p7" to Role.CIVILIAN)
        r = r.act("p1", "p3").act("p2", "p4", "p6").next()
        assertEquals(setOf("p4"), r.game.dead.keys)
        assertTrue(r.game.notes["p2"]!!.values.first().contains("ШЕРИФ"))
    }

    @Test fun loverBlocksAndGivesAlibi() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.LOVER, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN)
        r = r.act("p1", "p3").act("p2", "p1").next()
        assertTrue(r.game.dead.isEmpty(), "мафію заблоковано")
        assertEquals("p1", r.game.alibi)
        r = r.next() // до голосування
        assertEquals(State.VOTE, r.game.state)
        assertTrue("p1" !in Logic.candidates(r.game))
    }

    @Test fun maniacAndJournalist() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.MANIAC, "p3" to Role.JOURNALIST, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN)
        r = r.act("p1", "p4").act("p2", "p5").act("p3", "p1", "p2").next()
        assertEquals(setOf("p4", "p5"), r.game.dead.keys)
        assertTrue(r.game.notes["p3"]!!.values.first().contains("різні"))
    }

    @Test fun voteTieThenDefenseThenRevote() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.CIVILIAN, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN, "p5" to Role.CIVILIAN)
        r = r.next() // ніч без дій
        r = r.next() // день → голосування
        assertEquals(State.VOTE, r.game.state)
        r = r.vote("p1", "p2").vote("p2", "p1").vote("p3", "p1").vote("p4", "p2").next()
        assertEquals(State.DEFENSE, r.game.state)
        assertEquals(setOf("p1", "p2"), r.game.nominees.keys)
        r = r.next()
        assertEquals(State.REVOTE, r.game.state)
        r = r.vote("p2", "p1").vote("p3", "p1").vote("p4", "p1").vote("p5", "p3").next()
        // p1 — мафія, вигнали → перемога мирних
        assertEquals(State.OVER, r.game.state)
        assertEquals(Team.TOWN.name, r.game.winner)
    }

    @Test fun skipBeatsSmallVote() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.CIVILIAN, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN, "p5" to Role.CIVILIAN)
        r = r.next().next()
        r = r.vote("p1", "p2").next()
        assertEquals(State.NIGHT, r.game.state)
        assertEquals(2, r.game.round)
        assertTrue(r.game.dead.isEmpty())
    }

    @Test fun mafiaWinsAtParity() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.CIVILIAN, "p3" to Role.CIVILIAN, "p4" to Role.DOCTOR)
        r = r.act("p1", "p2").next()
        // 1 мафія проти 2 — гра триває
        assertEquals(State.DAY, r.game.state)
        r = r.next()
        r = r.vote("p1", "p3").vote("p3", "p4").vote("p4", "p3").next()
        assertEquals(State.OVER, r.game.state)
        assertEquals(Team.MAFIA.name, r.game.winner)
    }

    @Test fun maniacWinsOneOnOne() {
        val g = Game(state = State.DAY, round = 3, roles = mapOf("a" to "MANIAC", "b" to "CIVILIAN", "c" to "MAFIA"), dead = mapOf("c" to 2))
        assertEquals(Team.MANIAC.name, Logic.winner(g))
    }

    @Test fun autoAdvanceWhenEveryoneActed() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.CIVILIAN, "p3" to Role.CIVILIAN, "p4" to Role.SHERIFF)
        assertTrue(!Logic.shouldAdvance(r, 50))
        r = r.act("p1", "p2")
        assertTrue(!Logic.shouldAdvance(r, 50))
        r = r.act("p4", "p1")
        assertTrue(Logic.shouldAdvance(r, 50))
        // ведучий-людина: сам застосунок фази не перемикає
        assertTrue(!Logic.shouldAdvance(r.copy(settings = r.settings.copy(human = true)), 5000))
    }

    @Test fun staleActionsIgnored() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.CIVILIAN, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN, "p5" to Role.CIVILIAN)
        r = r.copy(game = r.game.copy(night = mapOf("p1" to Action("night-0", "p2")))).next()
        assertTrue(r.game.dead.isEmpty())
    }

    @Test fun serializationRoundTrip() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.CIVILIAN, "p3" to Role.CIVILIAN, "p4" to Role.SHERIFF)
        r = r.act("p1", "p2").act("p4", "p1").next()
        val text = json.encodeToString(Room.serializer(), r)
        assertEquals(r, json.decodeFromString(Room.serializer(), text))
        // Firebase прибирає порожні поля — має читатись і так
        assertEquals(Room(), json.decodeFromString(Room.serializer(), "{}"))
    }

    // ---------- Розширені ролі ----------

    @Test fun autoNeverUsesPaidRoles() {
        val s = Settings(lawyer = true, sergeant = true, immortal = true, kamikaze = true, witness = true, werewolf = true)
        for (n in MIN_PLAYERS..MAX_PLAYERS) assertTrue(Logic.roleList(Logic.effective(room(n, s)), n).none { it.paid }, "n=$n")
        assertTrue(Logic.usesPaidRoles(s.copy(auto = false)))
    }

    @Test fun lawyerAloneIsNotEnoughMafia() {
        assertNotNull(Logic.startError(room(6, Settings(auto = false, mafia = 0, lawyer = true))))
        assertNull(Logic.startError(room(6, Settings(auto = false, mafia = 1, lawyer = true))))
    }

    @Test fun lawyerHidesMafiaFromSheriffAndDoesNotVoteToKill() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.LAWYER, "p3" to Role.SHERIFF, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN, "p7" to Role.CIVILIAN)
        assertEquals(setOf("p1", "p2"), Logic.nightTargets(r.game, "p2").toSet())
        r = r.act("p1", "p4").act("p2", "p1").act("p3", "p1").next()
        assertEquals(setOf("p4"), r.game.dead.keys)
        assertTrue(r.game.notes["p3"]!!.values.first().contains("не мафія"))
    }

    @Test fun sergeantSeesChecksAndTakesOver() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.SHERIFF, "p3" to Role.SERGEANT, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN)
        assertEquals(NightAct.NONE, r.game.actOf("p3"))
        r = r.act("p1", "p2").act("p2", "p1").next()
        assertTrue("p2" in r.game.dead)
        assertTrue(r.game.notes["p3"]!!.values.first().contains("МАФІЯ"))
        assertEquals(NightAct.CHECK_MAFIA, r.game.actOf("p3"))
        assertTrue("p3" in Logic.actors(r.game.copy(state = State.NIGHT)))
    }

    @Test fun immortalSurvivesNight() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.MANIAC, "p3" to Role.IMMORTAL, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN)
        r = r.act("p1", "p3").act("p2", "p3").next()
        assertTrue(r.game.dead.isEmpty())
        assertTrue(r.game.notes["p3"]!!.isNotEmpty())
    }

    @Test fun kamikazeTakesMafiaOnce() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.MAFIA, "p3" to Role.KAMIKAZE, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN, "p7" to Role.CIVILIAN)
        r = r.act("p1", "p4").act("p2", "p4").act("p3", "p1").next()
        assertEquals(setOf("p1", "p3", "p4"), r.game.dead.keys)
        assertTrue(r.game.blastUsed)
    }

    @Test fun kamikazeMissesAndWaits() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.KAMIKAZE, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN)
        r = r.act("p2", SKIP).next()
        assertTrue(r.game.dead.isEmpty())
        assertTrue(!r.game.blastUsed)
        r = r.next().next() // голосування без голосів → ніч 2
        assertEquals(State.NIGHT, r.game.state)
        r = r.act("p2", "p3").next()
        assertEquals(setOf("p2"), r.game.dead.keys)
    }

    @Test fun witnessSeesVisit() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.WITNESS, "p3" to Role.CIVILIAN, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN)
        r = r.act("p1", "p4").act("p2", "p1").next()
        assertTrue(r.game.notes["p2"]!!.values.first().contains("Гравець 4"))
    }

    @Test fun werewolfJoinsMafia() {
        var r = game("p1" to Role.MAFIA, "p2" to Role.WEREWOLF, "p3" to Role.SHERIFF, "p4" to Role.CIVILIAN,
            "p5" to Role.CIVILIAN, "p6" to Role.CIVILIAN, "p7" to Role.CIVILIAN)
        r = r.act("p1", "p2").act("p3", "p2").next()
        assertTrue(r.game.dead.isEmpty())
        assertEquals(Role.MAFIA, r.game.role("p2"))
        // Шериф перевіряв ще до переходу — бачив «не мафія»
        assertTrue(r.game.notes["p3"]!!.values.first().contains("не мафія"))
        assertTrue(r.game.notes["p1"]!!.isNotEmpty())
    }
}
