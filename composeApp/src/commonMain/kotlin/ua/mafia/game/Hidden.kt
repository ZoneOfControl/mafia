package ua.mafia.game

import kotlinx.serialization.Serializable

/**
 * Приховані кімнати. У них сервер віддає кожному лише те, що він має знати.
 *
 * Відкрита частина (rooms/КОД) доступна всім гравцям, а ролі в ній замінено на [UNKNOWN]. Таємна лежить окремо:
 *
 *     secrets/КОД/state       — усі ролі й результати; читає той, хто веде гру
 *     secrets/КОД/view/ID     — що знає один гравець; читає лише він
 *     secrets/КОД/night/ID    — нічна дія гравця не з мафії
 *     secrets/КОД/team/night  — нічні дії мафії; читає мафія
 *     secrets/КОД/team/chat   — чат мафії; читає мафія
 *     secrets/КОД/grave       — чат вибулих
 *
 * Усе це разом читають той, хто веде гру ([boss]), і вибулі. Права описано у firebase-rules.json.
 */
const val UNKNOWN = "?"

/** З якої версії даних гравець може зайти в приховану кімнату (Player.v). Старі версії гри поля не мають. */
const val HIDDEN_V = 2

/** Таємна частина гри. [rev] збігається з Game.rev тієї відкритої частини, з якою її записано. */
@Serializable
data class Truth(
    val rev: Int = 0,
    val roles: Map<String, String> = emptyMap(),
    val notes: Map<String, Map<String, String>> = emptyMap(),
    val lastHeal: String = "",
    val selfHealUsed: Boolean = false,
    val lastVisit: String = "",
    val blastUsed: Boolean = false,
)

/** Що знає один гравець. */
@Serializable
data class View(
    val rev: Int = 0,
    /** Ролі, які він бачить: свою, а мафія — ще й своїх. */
    val roles: Map<String, String> = emptyMap(),
    val notes: Map<String, String> = emptyMap(),
    /** Пускає до чату й нічних дій мафії. */
    val mafia: Boolean = false,
    /** Для Сержанта: Шерифа вже немає, тепер перевіряє він. */
    val sheriffOut: Boolean = false,
    val lastHeal: String = "",
    val selfHealUsed: Boolean = false,
    val lastVisit: String = "",
    val blastUsed: Boolean = false,
)

@Serializable
data class TeamBox(
    val night: Map<String, Action> = emptyMap(),
    val chat: Map<String, Msg> = emptyMap(),
)

/** Таємна частина кімнати — уся або та, до якої мене пускають. */
@Serializable
data class Secrets(
    val state: Truth? = null,
    val view: Map<String, View> = emptyMap(),
    val night: Map<String, Action> = emptyMap(),
    val team: TeamBox = TeamBox(),
    val grave: Map<String, Msg> = emptyMap(),
)

object Hidden {
    /** Що я можу читати: нічого таємного, лише своє, своє й мафію, усе. */
    enum class Access { NONE, OWN, TEAM, ALL }

    /** Хто веде гру: ведучий-людина, а якщо його немає — власник кімнати. */
    fun boss(r: Room) = if (r.settings.human && r.settings.narratorId in r.players) r.settings.narratorId else r.host

    /** [r] — відкрита частина кімнати. */
    fun access(r: Room, s: Secrets, me: String): Access {
        val g = r.game
        return when {
            !g.inGame -> Access.NONE
            boss(r) == me || me in g.dead && me in g.roles -> Access.ALL
            me !in g.roles -> Access.NONE
            s.view[me]?.mafia == true -> Access.TEAM
            else -> Access.OWN
        }
    }

    /** Чи відповідає таємна частина відкритій: лише тоді можна рухати гру. */
    fun synced(r: Room, s: Secrets) = !r.game.inGame || s.state?.rev == r.game.rev

    /** Відкрита частина гри: без нічних дій, нотаток і ролей, яких місто ще не знає. */
    fun open(r: Room, g: Game): Game {
        // Партію закінчено — таємниць більше немає
        if (g.state == State.OVER) return g.copy(night = emptyMap())
        return g.copy(
            roles = g.roles.mapValues { (id, role) -> if (id in g.dead && r.settings.openRoles) role else UNKNOWN },
            night = emptyMap(), notes = emptyMap(),
            lastHeal = "", selfHealUsed = false, lastVisit = "", blastUsed = false,
        )
    }

    fun truth(g: Game) = Truth(g.rev, g.roles, g.notes, g.lastHeal, g.selfHealUsed, g.lastVisit, g.blastUsed)

    fun views(r: Room, g: Game): Map<String, View> {
        val full = r.copy(game = g)
        return g.roles.keys.associateWith { id ->
            val role = g.role(id)
            View(
                rev = g.rev,
                roles = g.roles.filterKeys { full.canSeeRole(id, it) },
                notes = g.notes[id].orEmpty(),
                mafia = role?.isMafia == true,
                sheriffOut = role == Role.SERGEANT && g.aliveIds.none { g.role(it) == Role.SHERIFF },
                lastHeal = g.lastHeal.takeIf { role == Role.DOCTOR } ?: "",
                selfHealUsed = role == Role.DOCTOR && g.selfHealUsed,
                lastVisit = g.lastVisit.takeIf { role == Role.LOVER } ?: "",
                blastUsed = role == Role.KAMIKAZE && g.blastUsed,
            )
        }
    }

    /** Кімната такою, як її має бачити [me]: відкрита частина плюс доступне таємне. */
    fun merge(r: Room, s: Secrets, me: String): Room {
        val g = r.game
        return when (access(r, s, me)) {
            Access.NONE -> r
            Access.ALL -> {
                val t = s.state
                r.copy(
                    game = if (t == null) g else g.copy(
                        roles = g.roles + t.roles.filterKeys { it in g.roles }, notes = t.notes, night = s.night + s.team.night,
                        lastHeal = t.lastHeal, selfHealUsed = t.selfHealUsed, lastVisit = t.lastVisit, blastUsed = t.blastUsed,
                    ),
                    chat = r.chat + s.team.chat + s.grave,
                )
            }
            else -> {
                val v = s.view[me] ?: return r
                r.copy(
                    game = g.copy(
                        roles = g.roles + v.roles.filterKeys { it in g.roles }, notes = mapOf(me to v.notes), night = s.night + s.team.night,
                        lastHeal = v.lastHeal, selfHealUsed = v.selfHealUsed, lastVisit = v.lastVisit, blastUsed = v.blastUsed,
                        sheriffOut = v.sheriffOut,
                    ),
                    chat = r.chat + s.team.chat,
                )
            }
        }
    }

    /** Де лежить повідомлення каналу (шлях від кореня бази). */
    fun chatPath(code: String, ch: String, key: String) = when (ch) {
        Channel.MAFIA -> "secrets/$code/team/chat/$key"
        Channel.DEAD -> "secrets/$code/grave/$key"
        else -> "rooms/$code/chat/$key"
    }
}
