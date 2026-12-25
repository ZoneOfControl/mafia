package ua.mafia.game

import kotlin.random.Random

/** «1 гравець», «3 гравці», «5 гравців». */
fun playersText(n: Int) = "$n " + when {
    n % 100 in 11..14 -> "гравців"
    n % 10 == 1 -> "гравець"
    n % 10 in 2..4 -> "гравці"
    else -> "гравців"
}

/** Правила гри. Чисті функції: на вході кімната, на виході новий стан гри. */
object Logic {

    /** Набір ролей, який пропонується для такої кількості гравців. */
    fun defaults(n: Int, settings: Settings = Settings()): Settings {
        // Авто-набір — лише класичні ролі; розширені власник вмикає сам.
        val base = settings.copy(lawyer = false, sergeant = false, immortal = false, kamikaze = false, witness = false, werewolf = false)
        return when {
        n <= 5 -> base.copy(mafia = 1, don = false, sheriff = true, doctor = true, lover = false, maniac = false, journalist = false)
        n <= 7 -> base.copy(mafia = 1, don = true, sheriff = true, doctor = true, lover = false, maniac = false, journalist = false)
        n <= 9 -> base.copy(mafia = 1, don = true, sheriff = true, doctor = true, lover = true, maniac = false, journalist = false)
        n <= 11 -> base.copy(mafia = 2, don = true, sheriff = true, doctor = true, lover = true, maniac = false, journalist = true)
        n <= 14 -> base.copy(mafia = 2, don = true, sheriff = true, doctor = true, lover = true, maniac = true, journalist = true)
        else -> base.copy(mafia = 3, don = true, sheriff = true, doctor = true, lover = true, maniac = true, journalist = true)
        }
    }

    /** Чи ввімкнено в налаштуваннях хоч одну роль із платного набору. */
    fun usesPaidRoles(s: Settings) = roleList(s, 0).any { it.paid }

    /** Налаштування з урахуванням «авто». */
    fun effective(room: Room): Settings =
        if (room.settings.auto) defaults(room.rolePlayers.size, room.settings) else room.settings

    fun roleList(s: Settings, n: Int): List<Role> {
        val list = mutableListOf<Role>()
        repeat(s.mafia.coerceAtLeast(0)) { list += Role.MAFIA }
        if (s.don) list += Role.DON
        if (s.sheriff) list += Role.SHERIFF
        if (s.doctor) list += Role.DOCTOR
        if (s.lover) list += Role.LOVER
        if (s.maniac) list += Role.MANIAC
        if (s.journalist) list += Role.JOURNALIST
        if (s.lawyer) list += Role.LAWYER
        if (s.sergeant) list += Role.SERGEANT
        if (s.immortal) list += Role.IMMORTAL
        if (s.kamikaze) list += Role.KAMIKAZE
        if (s.witness) list += Role.WITNESS
        if (s.werewolf) list += Role.WEREWOLF
        while (list.size < n) list += Role.CIVILIAN
        return list
    }

    /** Чому не можна почати гру (або null, якщо можна). */
    fun startError(room: Room): String? {
        val n = room.rolePlayers.size
        val s = effective(room)
        val killers = s.mafia.coerceAtLeast(0) + (if (s.don) 1 else 0)
        val mafiaTeam = killers + (if (s.lawyer) 1 else 0)
        val specials = roleList(s, 0).size
        return when {
            n < MIN_PLAYERS -> "Потрібно щонайменше $MIN_PLAYERS гравці${if (s.human) " (крім ведучого)" else ""}."
            n > MAX_PLAYERS -> "Забагато гравців: максимум $MAX_PLAYERS."
            killers == 0 -> "Потрібна хоча б одна мафія" + (if (s.lawyer) " (Адвокат сам не вбиває)." else ".")
            mafiaTeam * 2 >= n -> "Забагато мафії: її має бути менше половини гравців."
            specials > n -> "Ролей більше, ніж гравців. Вимкни якусь роль."
            else -> null
        }
    }

    fun start(room: Room, now: Long, rnd: Random = Random.Default): Game {
        val ids = room.rolePlayers.shuffled(rnd)
        val roles = roleList(effective(room), ids.size).shuffled(rnd)
        val g = Game(roles = ids.zip(roles).associate { (id, r) -> id to r.name })
        return toNight(room.copy(game = g), g, 1, now, "Гра почалась. Настала перша ніч: місто засинає, прокидається мафія.")
    }

    // ---------- Фази ----------

    private fun timeOf(room: Room, state: String): Int {
        val s = room.settings
        return when (state) {
            State.NIGHT -> s.nightSec
            State.DAY -> s.daySec
            State.VOTE, State.REVOTE -> s.voteSec
            State.DEFENSE -> s.defenseSec
            else -> 0
        }
    }

    private fun Game.phaseOf(room: Room, state: String, round: Int, now: Long, news: String) = copy(
        state = state,
        round = round,
        phase = "$state-$round",
        phaseEnd = now + timeOf(room, state) * 1000L,
        night = emptyMap(),
        votes = emptyMap(),
        ready = emptyMap(),
        news = news,
    ).logged(news)

    private fun Game.logged(text: String): Game =
        copy(log = log + (logKey(log.size) to text))

    private fun logKey(i: Int) = i.toString().padStart(4, '0')

    private fun toNight(room: Room, g: Game, round: Int, now: Long, news: String) =
        g.copy(nominees = emptyMap(), alibi = "").phaseOf(room, State.NIGHT, round, now, news)

    /** Хто має щось зробити в поточній фазі. */
    fun actors(g: Game): List<String> = when (g.state) {
        State.NIGHT -> g.aliveIds.filter { g.actOf(it) != NightAct.NONE }
        State.DAY, State.VOTE, State.REVOTE -> g.aliveIds
        State.DEFENSE -> g.nominees.keys.filter { g.alive(it) }
        else -> emptyList()
    }

    /** Чи зробив гравець свій хід у цій фазі. */
    fun done(g: Game, id: String): Boolean = when (g.state) {
        State.NIGHT -> g.night[id]?.let { a ->
            a.phase == g.phase && a.target.isNotBlank() &&
                (g.actOf(id) !in setOf(NightAct.CHECK_SHERIFF_AND_KILL, NightAct.COMPARE) || a.target2.isNotBlank())
        } ?: false
        State.VOTE, State.REVOTE -> g.votes[id]?.phase == g.phase
        State.DAY, State.DEFENSE -> g.ready[id] == g.phase
        else -> true
    }

    fun allDone(g: Game) = actors(g).all { done(g, it) }

    /** Чи час переходити до наступної фази (лише коли веде застосунок). */
    fun shouldAdvance(room: Room, now: Long): Boolean {
        val g = room.game
        if (!g.inGame) return false
        if (winner(g).isNotEmpty()) return true
        if (room.settings.human) return false
        return now >= g.phaseEnd || allDone(g)
    }

    /** Наступна фаза. */
    fun advance(room: Room, now: Long, rnd: Random = Random.Default): Game {
        val g = room.game
        winner(g).takeIf { it.isNotEmpty() && g.inGame }?.let { return finish(g, it, now) }
        val next = when (g.state) {
            State.NIGHT -> resolveNight(room, now, rnd)
            State.DAY -> g.phaseOf(room, State.VOTE, g.round, now,
                "Голосування: кого місто вижене?" + (g.alibi.takeIf { g.alive(it) }?.let { " У ${room.nameOf(it)} алібі." } ?: ""))
            State.VOTE -> resolveVote(room, now, revote = false)
            State.DEFENSE -> g.phaseOf(room, State.REVOTE, g.round, now,
                "Переголосування між: ${g.nominees.keys.sorted().joinToString { room.nameOf(it) }}.")
            State.REVOTE -> resolveVote(room, now, revote = true)
            else -> return g
        }
        val w = winner(next)
        return if (w.isNotEmpty() && next.state != State.OVER) finish(next, w, now) else next
    }

    // ---------- Ніч ----------

    private fun resolveNight(room: Room, now: Long, rnd: Random): Game {
        val g = room.game
        val r = g.round
        val acts = g.night.filter { (id, a) -> a.phase == g.phase && g.alive(id) && a.target.isNotBlank() }
        fun byRole(role: Role) = acts.entries.firstOrNull { g.role(it.key) == role }

        val notes = g.notes.mapValues { it.value }.toMutableMap()
        fun note(id: String, text: String) {
            notes[id] = (notes[id] ?: emptyMap()) + ("n${r.toString().padStart(3, '0')}" to text)
        }

        // Коханка ходить першою і блокує дію того, до кого прийшла.
        val visit = byRole(Role.LOVER)?.value?.target?.takeIf { g.alive(it) } ?: ""
        if (visit.isNotEmpty()) note(visit, "Ніч $r: до тебе приходила Коханка — твоя дія цієї ночі не спрацювала, зате вдень у тебе алібі.")
        fun works(id: String) = id != visit

        // Мафія: більшість голосів, при нічиїй — вибір Дона, інакше жереб.
        val killActs = setOf(NightAct.KILL, NightAct.CHECK_SHERIFF_AND_KILL)
        val mafiaVotes = acts.filter { (id, a) -> g.actOf(id) in killActs && works(id) && g.alive(a.target) }
        val counts = mafiaVotes.values.groupingBy { it.target }.eachCount()
        val top = counts.values.maxOrNull() ?: 0
        val leaders = counts.filterValues { it == top }.keys.sorted()
        val donChoice = mafiaVotes.entries.firstOrNull { g.role(it.key) == Role.DON }?.value?.target
        val mafiaKill = when {
            leaders.isEmpty() -> ""
            leaders.size == 1 -> leaders.first()
            donChoice in leaders -> donChoice!!
            else -> leaders.random(rnd)
        }

        // Лікар.
        val doc = byRole(Role.DOCTOR)
        val heal = doc?.takeIf { works(it.key) }?.value?.target?.takeIf { g.alive(it) } ?: ""
        val selfHeal = doc != null && heal == doc.key

        // Маніяк.
        val maniacKill = byRole(Role.MANIAC)?.takeIf { works(it.key) }?.value?.target?.takeIf { g.alive(it) } ?: ""

        // Адвокат: його підзахисний цієї ночі для Шерифа «не мафія».
        val defended = byRole(Role.LAWYER)?.takeIf { works(it.key) }?.value?.target ?: ""

        // Перевірки: Шериф, а після його загибелі — Сержант. Сержант бачить і перевірки Шерифа.
        val sergeant = g.aliveIds.firstOrNull { g.role(it) == Role.SERGEANT }
        acts.filter { (id, _) -> g.actOf(id) == NightAct.CHECK_MAFIA }.forEach { (id, a) ->
            if (!works(id)) return@forEach
            val t = g.role(a.target)
            val res = "${room.nameOf(a.target)} — " + if (t?.isMafia == true && a.target != defended) "МАФІЯ." else "не мафія."
            note(id, "Ніч $r: $res")
            if (g.role(id) == Role.SHERIFF && sergeant != null) note(sergeant, "Ніч $r: Шериф перевірив гравця: $res")
        }
        byRole(Role.DON)?.let { (id, a) ->
            if (!works(id) || a.target2.isBlank() || a.target2 == SKIP) return@let
            note(id, "Ніч $r: ${room.nameOf(a.target2)} — " + if (g.role(a.target2) == Role.SHERIFF) "ШЕРИФ." else "не Шериф.")
        }
        byRole(Role.JOURNALIST)?.let { (id, a) ->
            if (!works(id) || a.target2.isBlank()) return@let
            val same = g.role(a.target)?.team == g.role(a.target2)?.team
            note(id, "Ніч $r: ${room.nameOf(a.target)} і ${room.nameOf(a.target2)} — " +
                if (same) "грають за одну сторону." else "грають за різні сторони.")
        }

        // Свідок: до кого ходив гравець, за яким він стежив.
        byRole(Role.WITNESS)?.let { (id, a) ->
            if (!works(id) || !g.alive(a.target)) return@let
            val seen = acts[a.target]?.takeIf { g.actOf(a.target) != NightAct.NONE }
            val went = listOfNotNull(seen?.target, seen?.target2).filter { it.isNotBlank() && it != SKIP }.distinct()
            note(id, "Ніч $r: ${room.nameOf(a.target)} — " +
                if (went.isEmpty()) "нікуди не виходив(ла)." else "ходив(ла) до ${went.joinToString(" і ") { room.nameOf(it) }}.")
        }

        // Камікадзе: один вибух за гру. Злочинця (мафію чи Маніяка) забирає з собою, інакше гине сам.
        val kamikaze = byRole(Role.KAMIKAZE)?.takeIf { (id, a) -> g.actOf(id) == NightAct.BLAST && works(id) && a.target != SKIP && g.alive(a.target) }
        val blast = kamikaze?.let { (id, a) ->
            if (g.role(a.target)?.isMafia == true || g.role(a.target) == Role.MANIAC) listOf(id, a.target) else listOf(id)
        }.orEmpty()

        // Безсмертного вночі не вбити; Перевертень від пострілу мафії переходить до неї.
        val roles = g.roles.toMutableMap()
        fun survives(id: String, byMafia: Boolean): Boolean = when {
            id.isEmpty() || id == heal -> true
            g.role(id) == Role.IMMORTAL -> { note(id, "Ніч $r: на тебе напали, але ти безсмертний — і вижив(ла)."); true }
            byMafia && g.role(id) == Role.WEREWOLF -> {
                roles[id] = Role.MAFIA.name
                note(id, "Ніч $r: мафія прийшла по тебе, але ти Перевертень. Тепер ти — мафія: пиши своїм у таємний чат.")
                g.aliveIds.filter { g.role(it)?.isMafia == true }.forEach { m ->
                    note(m, "Ніч $r: ${room.nameOf(id)} виявився(лась) Перевертнем і тепер грає за мафію.")
                }
                true
            }
            else -> false
        }
        val shot = listOfNotNull(mafiaKill.takeUnless { survives(it, byMafia = true) }, maniacKill.takeUnless { survives(it, byMafia = false) })
        val victims = (shot + blast).filter { it.isNotEmpty() }.distinct().filter { g.alive(it) }
        val dead = g.dead + victims.associateWith { r }
        val news = if (victims.isEmpty()) "Ранок. Цієї ночі ніхто не загинув."
        else "Ранок. Цієї ночі " + (if (victims.size == 1) "загинув(ла) " else "загинули ") +
            victims.joinToString { who(room, it) } + "."

        return g.copy(
            roles = roles,
            dead = dead,
            notes = notes,
            blastUsed = g.blastUsed || kamikaze != null,
            lastHeal = heal,
            selfHealUsed = g.selfHealUsed || selfHeal,
            lastVisit = visit,
            alibi = visit.takeIf { it !in dead } ?: "",
        ).phaseOf(room, State.DAY, r, now, news)
    }

    /** Ім'я гравця й роль, якщо ролі загиблих відкриті. */
    fun who(room: Room, id: String): String {
        val n = room.nameOf(id)
        val role = room.game.role(id)
        return if (room.settings.openRoles && role != null) "$n (${role.title})" else n
    }

    /** Кого можна обрати вночі (для перевірки інтерфейсом і тестів). */
    fun nightTargets(g: Game, id: String): List<String> {
        if (g.role(id) == null) return emptyList()
        val alive = g.aliveIds
        return when (g.actOf(id)) {
            NightAct.NONE -> emptyList()
            NightAct.KILL, NightAct.CHECK_SHERIFF_AND_KILL -> alive.filter { g.role(it)?.isMafia != true }
            NightAct.HEAL -> alive.filter { it != g.lastHeal && !(it == id && g.selfHealUsed) }
            NightAct.VISIT -> alive.filter { it != id && it != g.lastVisit }
            NightAct.DEFEND -> alive.filter { g.role(it)?.isMafia == true }
            NightAct.CHECK_MAFIA, NightAct.COMPARE, NightAct.KILL_SOLO, NightAct.BLAST, NightAct.WATCH -> alive.filter { it != id }
        }
    }

    /** Кого Дон може перевірити на Шерифа. */
    fun donTargets(g: Game, id: String) = g.aliveIds.filter { it != id && g.role(it)?.isMafia != true }

    // ---------- Голосування ----------

    fun candidates(g: Game): List<String> = when (g.state) {
        State.REVOTE, State.DEFENSE -> g.nominees.keys.filter { g.alive(it) }.sorted()
        else -> g.aliveIds.filter { it != g.alibi }
    }

    data class Tally(val counts: Map<String, Int>, val skip: Int, val out: String?, val tie: List<String>)

    fun tally(g: Game): Tally {
        val cand = candidates(g).toSet()
        val voters = g.aliveIds
        val valid = voters.mapNotNull { v -> g.votes[v]?.takeIf { it.phase == g.phase }?.target?.takeIf { it in cand } }
        val counts = valid.groupingBy { it }.eachCount()
        val skip = voters.size - valid.size
        val top = counts.values.maxOrNull() ?: 0
        val leaders = counts.filterValues { it == top }.keys.sorted()
        return when {
            top == 0 || skip >= top -> Tally(counts, skip, null, emptyList())
            leaders.size == 1 -> Tally(counts, skip, leaders.first(), emptyList())
            else -> Tally(counts, skip, null, leaders)
        }
    }

    private fun resolveVote(room: Room, now: Long, revote: Boolean): Game {
        val g = room.game
        val t = tally(g)
        val summary = t.counts.entries.sortedByDescending { it.value }
            .joinToString { "${room.nameOf(it.key)} — ${it.value}" }
            .let { if (it.isEmpty()) "" else " Голоси: $it" + (if (t.skip > 0) ", утрималось — ${t.skip}." else ".") }
        return when {
            t.out != null -> {
                val after = g.copy(dead = g.dead + (t.out to g.round))
                val text = "Місто вирішило: ${who(room.copy(game = after), t.out)} іде з гри.$summary"
                if (winner(after).isNotEmpty()) after.logged(text).copy(news = text)
                else toNight(room, after, g.round + 1, now, "$text Настає ніч.")
            }
            t.tie.isNotEmpty() && !revote -> g.copy(nominees = t.tie.associateWith { true })
                .phaseOf(room, State.DEFENSE, g.round, now,
                    "Нічия між ${t.tie.joinToString { room.nameOf(it) }}.$summary Слово для захисту, потім переголосування.")
            else -> toNight(room, g, g.round + 1, now,
                (if (t.tie.isNotEmpty()) "Знову нічия — сьогодні ніхто не йде." else "Місто нікого не вигнало.") + "$summary Настає ніч.")
        }
    }

    // ---------- Кінець гри ----------

    fun winner(g: Game): String {
        if (g.roles.isEmpty() || g.state == State.LOBBY) return ""
        if (g.state == State.OVER) return g.winner
        val alive = g.aliveIds
        val m = alive.count { g.role(it)?.isMafia == true }
        val maniac = alive.any { g.role(it) == Role.MANIAC }
        return when {
            alive.isEmpty() -> NOBODY
            m == 0 && !maniac -> Team.TOWN.name
            maniac && m == 0 && alive.size <= 2 -> Team.MANIAC.name
            !maniac && m * 2 >= alive.size -> Team.MAFIA.name
            maniac && m > 0 && alive.size == 2 -> NOBODY
            g.round > 40 -> NOBODY
            else -> ""
        }
    }

    fun winnerText(w: String) = when (w) {
        Team.TOWN.name -> "Перемогли мирні! Усю мафію знайдено."
        Team.MAFIA.name -> "Перемогла мафія! Місто тепер належить їй."
        Team.MANIAC.name -> "Переміг Маніяк!"
        else -> "Нічия: переможців немає."
    }

    private fun finish(g: Game, w: String, now: Long): Game {
        val text = winnerText(w)
        return g.copy(state = State.OVER, phase = "over", phaseEnd = now, winner = w, news = text).logged(text)
    }

    /** Ведучий-людина вручну прибирає гравця з гри або повертає його. */
    fun toggleDead(room: Room, id: String): Game {
        val g = room.game
        if (id !in g.roles) return g
        return if (id in g.dead) g.copy(dead = g.dead - id).logged("Ведучий повернув у гру: ${room.nameOf(id)}.")
        else g.copy(dead = g.dead + (id to g.round)).logged("Ведучий вивів з гри: ${who(room, id)}.")
    }

    /** Гравець сам вийшов посеред гри. */
    fun left(room: Room, id: String): Game {
        val g = room.game
        if (!g.inGame || !g.alive(id)) return g
        val after = g.copy(dead = g.dead + (id to g.round))
        return after.logged("${who(room.copy(game = after), id)} покинув(ла) гру.")
    }
}
