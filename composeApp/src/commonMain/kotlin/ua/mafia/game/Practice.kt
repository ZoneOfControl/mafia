package ua.mafia.game

import kotlin.random.Random

/**
 * Тренування з ботами: партія живе лише на цьому пристрої, без сервера й без інтернету.
 * Потрібна тим, хто відкрив гру сам і хоче її спробувати, перш ніж кликати друзів.
 */
object Practice {
    private val NAMES = listOf("Олена", "Тарас", "Марко", "Софія", "Богдан", "Ірина", "Назар", "Дарина", "Юрко", "Соломія")
    const val BOTS = 6
    /** Скільки фаза триває, перш ніж боти почнуть діяти: щоб гравець устиг прочитати новину. */
    private const val PAUSE_MS = 2_500L
    /** Скільки боти обговорюють день, перш ніж погодитися голосувати. */
    private const val TALK_MS = 9_000L
    private const val LINES = 3

    private val TALK = listOf(
        "Я мирний житель. Хто що помітив?",
        "Мені не подобається, як мовчить %s.",
        "%s, а ти хто?",
        "Поки не бачу мафії, але до %s є питання.",
        "Не поспішаймо, подумаймо спокійно.",
        "Здається, %s щось приховує.",
        "Голосуймо разом, інакше мафія переможе.",
    )

    fun isBot(id: String) = id.startsWith("bot")

    /** Кімната з ботами, де партія вже почалася. */
    fun start(me: String, name: String, theme: String, now: Long, rnd: Random = Random.Default): Room {
        val bots = NAMES.filter { !it.equals(name, ignoreCase = true) }.shuffled(rnd).take(BOTS)
        // Боти завжди на зв'язку, тому їхній «пульс» — у далекому майбутньому
        val players = mapOf(me to Player(name = name, joined = now, seen = now)) +
            bots.mapIndexed { i, n -> "bot$i" to Player(name = n, joined = now + 1 + i, seen = Long.MAX_VALUE) }
        val r = Room(name = "Тренування", host = me, created = now, players = players,
            settings = Settings(narratorId = me, theme = theme, nightSec = 60, voteSec = 60))
        return withNews(r, Logic.start(r, now, rnd), now)
    }

    /** Один крок: наступна фаза, якщо всі походили, або хід чи репліка одного з ботів. */
    fun step(r: Room, me: String, now: Long, rnd: Random = Random.Default): Room {
        val g = r.game
        if (!g.inGame) return r
        if (Logic.shouldAdvance(r, now)) return withNews(r, Logic.advance(r, now, rnd), now)
        val began = g.phaseEnd - phaseSec(r) * 1000L
        if (now - began < PAUSE_MS) return r
        if (g.state == State.DAY && now - began < TALK_MS) return talk(r, me, now, began, rnd)
        val id = Logic.actors(g).filter { isBot(it) && !Logic.done(g, it) }.randomOrNull(rnd) ?: return r
        return when (g.state) {
            State.NIGHT -> nightMove(r, id, me, now, rnd)?.let { r.copy(game = g.copy(night = g.night + (id to it))) } ?: r
            State.VOTE, State.REVOTE -> r.copy(game = g.copy(votes = g.votes + (id to Action(g.phase, voteFor(r, id, me, rnd)))))
            else -> r.copy(game = g.copy(ready = g.ready + (id to g.phase)))
        }
    }

    /** Підказка для новачка: що робити просто зараз. */
    fun tip(g: Game, me: String): String {
        val mafia = g.role(me)?.isMafia == true
        val done = me in Logic.actors(g) && Logic.done(g, me)
        return when {
            g.state == State.OVER -> "Партію закінчено. Нижче видно, хто ким був. Можна зіграти ще раз або покликати друзів."
            !g.alive(me) -> "Ти вибув(ла), тож натискати нічого не треба. Тепер ти бачиш усі ролі, а боти дограють самі."
            g.state == State.NIGHT -> when {
                g.actOf(me) == NightAct.NONE -> "Уночі твоя роль спить. Нічого не натискай, ранок настане за кілька секунд."
                done -> "Хід зроблено. Чекай ранку: боти закінчують свої ходи."
                else -> when (g.actOf(me)) {
                    NightAct.KILL -> "Ти мафія. Натисни нижче на того, кого хочеш прибрати."
                    NightAct.CHECK_SHERIFF_AND_KILL -> "Ти Дон, головний у мафії. Нижче обери двох: кого прибрати й кого перевірити, чи це не Шериф."
                    NightAct.HEAL -> "Ти Лікар. Натисни нижче на того, кого хочеш урятувати цієї ночі. Можна й на себе."
                    NightAct.CHECK_MAFIA -> "Ти Шериф. Натисни нижче на гравця, і вранці дізнаєшся, чи він мафія."
                    else -> "Натисни нижче на гравця, до якого йде твоя роль."
                }
            }
            g.state == State.DAY -> if (done) "Чекай: зараз почнеться голосування."
                else "Прочитай чат: боти пишуть, кого підозрюють. " +
                    (if (mafia) "Ти мафія, тож не видай себе. " else "Можеш написати ім'я підозрюваного, боти прислухаються. ") +
                    "Потім натисни «Готовий(а) до голосування»."
            g.state == State.VOTE || g.state == State.REVOTE -> when {
                done -> "Голос зараховано. Чекай, поки проголосують боти."
                mafia -> "Натисни нижче на того, кого хочеш вигнати. Твоя ціль — прибрати мирних."
                else -> "Натисни нижче на того, кого вважаєш мафією. Хто набере найбільше голосів, той вибуде."
            }
            me in g.nominees && !done -> "Проти тебе багато голосів. Напиши щось у чат на свій захист і натисни кнопку нижче."
            else -> "Нічия. Підозрювані захищаються, за мить голосуємо ще раз."
        }
    }

    private fun phaseSec(r: Room) = when (r.game.state) {
        State.NIGHT -> r.settings.nightSec
        State.DAY -> r.settings.daySec
        State.DEFENSE -> r.settings.defenseSec
        else -> r.settings.voteSec
    }

    private fun withNews(r: Room, g: Game, now: Long) =
        say(r.copy(game = g), Msg(text = g.news, t = now, ch = Channel.SYS))

    private fun say(r: Room, m: Msg) =
        r.copy(chat = r.chat + (m.t.toString().padStart(14, '0') + "_" + r.chat.size.toString().padStart(4, '0') to m))

    /** null — ще рано: бот-мафія чекає, кого обере гравець-мафія. */
    private fun nightMove(r: Room, id: String, me: String, now: Long, rnd: Random): Action? {
        val g = r.game
        val targets = Logic.nightTargets(g, id)
        val act = g.actOf(id)
        val target = when (act) {
            NightAct.KILL, NightAct.CHECK_SHERIFF_AND_KILL -> {
                val mine = g.night[me]?.takeIf { it.phase == g.phase }?.target.orEmpty()
                if (g.alive(me) && g.role(me)?.isMafia == true && mine.isEmpty()) {
                    if (now < g.phaseEnd - 10_000) return null
                }
                // Першої ночі гравця не чіпаємо: інакше знайомство з грою скінчиться, не почавшись
                if (mine in targets) mine else targets.filter { it != me || g.round > 1 }.randomOrNull(rnd)
            }
            else -> targets.randomOrNull(rnd)
        } ?: SKIP
        val second = when (act) {
            NightAct.CHECK_SHERIFF_AND_KILL -> Logic.donTargets(g, id).randomOrNull(rnd) ?: SKIP
            NightAct.COMPARE -> targets.filter { it != target }.randomOrNull(rnd) ?: SKIP
            else -> ""
        }
        return Action(g.phase, target, second)
    }

    /** Жива мафія, яку вже знайшов живий бот-Шериф. */
    private fun found(r: Room): Pair<String, String>? {
        val g = r.game
        val sheriff = g.aliveIds.firstOrNull { isBot(it) && g.role(it) == Role.SHERIFF } ?: return null
        val notes = g.notes[sheriff]?.values.orEmpty()
        val bad = g.aliveIds.firstOrNull { id -> notes.any { it.endsWith(": ${r.nameOf(id)} — МАФІЯ.") } } ?: return null
        return sheriff to bad
    }

    /** Кого сьогодні назвав у чаті гравець. Без останньої літери: ім'я могли провідміняти. */
    private fun named(r: Room, me: String): String? {
        val began = r.game.phaseEnd - (phaseSec(r) + r.settings.daySec) * 1000L
        val text = r.chat.values.filter { it.from == me && it.ch == Channel.ALL && it.t >= began }.maxByOrNull { it.t }?.text?.lowercase() ?: return null
        return r.game.aliveIds.firstOrNull { isBot(it) && r.nameOf(it).lowercase().dropLast(1) in text }
    }

    private fun voteFor(r: Room, id: String, me: String, rnd: Random): String {
        val g = r.game
        val mafia = g.role(id)?.isMafia == true
        val can = Logic.candidates(g).filter { it != id && !(mafia && g.role(it)?.isMafia == true) }
        val known = found(r)?.second
        val hint = named(r, me)
        val leader = Logic.tally(g).counts.maxByOrNull { it.value }?.key
        return when {
            known in can -> known!!
            hint in can && rnd.nextInt(10) < 7 -> hint!!
            leader in can && rnd.nextBoolean() -> leader!!
            rnd.nextInt(10) == 0 -> SKIP
            else -> can.randomOrNull(rnd) ?: SKIP
        }
    }

    private fun talk(r: Room, me: String, now: Long, began: Long, rnd: Random): Room {
        val g = r.game
        val said = r.chat.values.filter { isBot(it.from) && it.t >= began }
        if (said.size >= LINES || (said.isNotEmpty() || now - began < TALK_MS / 2) && rnd.nextInt(3) != 0) return r
        val (sheriff, bad) = found(r) ?: (null to null)
        if (sheriff != null && said.none { it.from == sheriff })
            return say(r, Msg(sheriff, r.nameOf(sheriff), "Я Шериф. Уночі я дізнався правду: ${r.nameOf(bad!!)} — мафія!", now, Channel.ALL))
        val id = g.aliveIds.filter { b -> isBot(b) && said.none { it.from == b } }.randomOrNull(rnd) ?: return r
        val about = g.aliveIds.filter { it != id && !(g.role(id)?.isMafia == true && g.role(it)?.isMafia == true) }.randomOrNull(rnd) ?: me
        val line = TALK.filter { t -> said.none { s -> s.text == t } }.random(rnd).replace("%s", r.nameOf(about))
        return say(r, Msg(id, r.nameOf(id), line, now, Channel.ALL))
    }
}
