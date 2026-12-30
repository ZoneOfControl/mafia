package ua.mafia.game

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PracticeTest {
    /** Партія без жодного натискання гравця доходить до кінця: її рухають таймери й боти. */
    @Test fun idlePlayerStillSeesTheEnd() = repeat(200) { seed -> play(seed, active = false) }

    /** Гравець ходить, голосує й відповідає на всі питання. */
    @Test fun activePlayerFinishesGame() = repeat(200) { seed -> play(seed, active = true) }

    private fun play(seed: Int, active: Boolean) {
        val rnd = Random(seed)
        var t = 1_000_000L
        var r = Practice.start("me", "Аня", "", t, rnd)
        assertEquals(7, r.players.size)
        assertEquals(null, Logic.startError(r))
        var steps = 0
        while (r.game.inGame) {
            assertTrue(++steps < 20_000, "партія не закінчується, зерно $seed")
            t += 700
            val g = r.game
            if (active && g.alive("me") && "me" in Logic.actors(g) && !Logic.done(g, "me")) r = when (g.state) {
                State.NIGHT -> r.copy(game = g.copy(night = g.night + ("me" to Action(g.phase, Logic.nightTargets(g, "me").random(rnd), SKIP))))
                State.VOTE, State.REVOTE -> r.copy(game = g.copy(votes = g.votes + ("me" to Action(g.phase, SKIP))))
                else -> r.copy(game = g.copy(ready = g.ready + ("me" to g.phase)))
            }
            val was = r.game
            r = Practice.step(r, "me", t, rnd)
            if (was.state == State.NIGHT && was.round == 1 && r.game.state != State.NIGHT) assertTrue(r.game.alive("me"), "першої ночі гравець живий")
            assertTrue(r.chat.keys.toList() == r.chat.keys.sorted(), "чат за порядком")
        }
        assertEquals(State.OVER, r.game.state)
        assertTrue(r.chat.values.any { Practice.isBot(it.from) }, "боти розмовляють")
    }
}
