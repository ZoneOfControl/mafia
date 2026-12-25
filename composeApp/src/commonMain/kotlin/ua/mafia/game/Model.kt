package ua.mafia.game

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/** Сторона, за яку грає роль. */
enum class Team(val title: String) {
    TOWN("Мирні"), MAFIA("Мафія"), MANIAC("Маніяк")
}

/** Дія ролі вночі. */
enum class NightAct { NONE, KILL, CHECK_MAFIA, CHECK_SHERIFF_AND_KILL, HEAL, VISIT, KILL_SOLO, COMPARE, DEFEND, BLAST, WATCH }

enum class Role(
    val title: String,
    val team: Team,
    val act: NightAct,
    val about: String,
    /** Роль із платного набору «Розширені ролі» ([ROLES_PRODUCT]). */
    val paid: Boolean = false,
) {
    CIVILIAN("Мирний", Team.TOWN, NightAct.NONE,
        "Вночі спиш. Удень шукай мафію в чаті й голосуй проти неї."),
    MAFIA("Мафія", Team.MAFIA, NightAct.KILL,
        "Вночі разом з іншою мафією обираєш жертву (у вас свій таємний чат). Удень прикидайся мирним."),
    DON("Дон", Team.MAFIA, NightAct.CHECK_SHERIFF_AND_KILL,
        "Голова мафії. Голосуєш за жертву разом з мафією (при нічиїй вирішує твій голос) і щоночі шукаєш Шерифа."),
    SHERIFF("Шериф", Team.TOWN, NightAct.CHECK_MAFIA,
        "Щоночі перевіряєш одного гравця: мафія він чи ні. Дона бачиш як мафію, Маніяка — як не мафію."),
    DOCTOR("Лікар", Team.TOWN, NightAct.HEAL,
        "Щоночі лікуєш одного гравця: якщо в нього стріляли, він виживе. Двічі поспіль одного не можна, себе — лише раз за гру."),
    LOVER("Коханка", Team.TOWN, NightAct.VISIT,
        "Щоночі приходиш до гравця: цієї ночі його дія не спрацює, а вдень у нього алібі — за нього не можна голосувати. Двічі поспіль до одного не можна."),
    MANIAC("Маніяк", Team.MANIAC, NightAct.KILL_SOLO,
        "Граєш сам за себе: щоночі вбиваєш кого хочеш. Виграєш, якщо залишишся сам на сам з одним гравцем."),
    JOURNALIST("Журналіст", Team.TOWN, NightAct.COMPARE,
        "Щоночі обираєш двох гравців і дізнаєшся, чи грають вони за одну сторону."),

    // ---------- Розширені ролі (платний набір) ----------
    LAWYER("Адвокат", Team.MAFIA, NightAct.DEFEND,
        "Грає за мафію, але не вбиває. Щоночі береш під захист когось із мафії: якщо Шериф перевірить його цієї ночі, побачить «не мафія».", paid = true),
    SERGEANT("Сержант", Team.TOWN, NightAct.NONE,
        "Помічник Шерифа: бачиш результати всіх його перевірок. Коли Шериф загине, сам щоночі перевіряєш гравців.", paid = true),
    IMMORTAL("Безсмертний", Team.TOWN, NightAct.NONE,
        "Уночі тебе неможливо вбити: ні мафії, ні Маніяку. Вибути можеш лише через голосування вдень.", paid = true),
    KAMIKAZE("Камікадзе", Team.TOWN, NightAct.BLAST,
        "Один раз за гру вночі можеш піти на гравця. Якщо він мафія або Маніяк — гинете обоє, якщо ні — гинеш лише ти. Лікар від вибуху не рятує.", paid = true),
    WITNESS("Свідок", Team.TOWN, NightAct.WATCH,
        "Щоночі стежиш за одним гравцем і дізнаєшся, до кого він ходив уночі (або що нікуди не виходив).", paid = true),
    WEREWOLF("Перевертень", Team.TOWN, NightAct.NONE,
        "Починаєш за мирних. Якщо мафія спробує тебе вбити, ти не гинеш, а переходиш до мафії. Від Маніяка гинеш як усі.", paid = true),
    ;

    val isMafia get() = team == Team.MAFIA
}

object State {
    const val LOBBY = "lobby"
    const val NIGHT = "night"
    const val DAY = "day"
    const val VOTE = "vote"
    const val DEFENSE = "defense"
    const val REVOTE = "revote"
    const val OVER = "over"
}

const val SKIP = "-"
const val NOBODY = "NOBODY"
const val MIN_PLAYERS = 4
const val MAX_PLAYERS = 20

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Player(
    val name: String = "",
    val joined: Long = 0,
    /** Останній «пульс» гравця: застосунок оновлює його кожні кілька секунд. */
    val seen: Long = 0,
    /** Версія даних ([HIDDEN_V]): є лише в прихованих кімнатах, щоб старі версії гри туди не заходили. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val v: Int = 0,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Settings(
    /** Ведучий — людина (інакше веде застосунок). */
    val human: Boolean = false,
    val narratorId: String = "",
    /** Ролі рахуються самі від кількості гравців. */
    val auto: Boolean = true,
    val mafia: Int = 1,
    val don: Boolean = false,
    val sheriff: Boolean = true,
    val doctor: Boolean = true,
    val lover: Boolean = false,
    val maniac: Boolean = false,
    val journalist: Boolean = false,
    // Розширені ролі (платний набір; в авто-режимі вимкнені).
    val lawyer: Boolean = false,
    val sergeant: Boolean = false,
    val immortal: Boolean = false,
    val kamikaze: Boolean = false,
    val witness: Boolean = false,
    val werewolf: Boolean = false,
    /** Показувати роль загиблого. */
    val openRoles: Boolean = true,
    /** Оформлення кімнати (Look.key); порожнє — обирається за кодом кімнати. */
    val theme: String = "",
    val nightSec: Int = 45,
    val daySec: Int = 120,
    val voteSec: Int = 30,
    val defenseSec: Int = 40,
    /**
     * Прохання власника до ведучого в прихованій кімнаті («start:3», «lobby:7»; число — Game.rev).
     * Ролі роздає пристрій ведучого, щоб власник-гравець їх не дізнався.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val ask: String = "",
)

/** Нічна дія або голос гравця. phase — фаза, до якої вона належить (старі ігноруються). */
@Serializable
data class Action(
    val phase: String = "",
    val target: String = "",
    val target2: String = "",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Game(
    val state: String = State.LOBBY,
    val round: Int = 0,
    val phase: String = "",
    /** Час завершення фази (мс). */
    val phaseEnd: Long = 0,
    val roles: Map<String, String> = emptyMap(),
    /** Загиблі: id → номер дня/ночі, коли вибув. */
    val dead: Map<String, Int> = emptyMap(),
    val night: Map<String, Action> = emptyMap(),
    val votes: Map<String, Action> = emptyMap(),
    /** Готові завершити обговорення: id → фаза. */
    val ready: Map<String, String> = emptyMap(),
    /** Кандидати на переголосування. */
    val nominees: Map<String, Boolean> = emptyMap(),
    /** У кого сьогодні алібі від Коханки. */
    val alibi: String = "",
    val lastHeal: String = "",
    val selfHealUsed: Boolean = false,
    val lastVisit: String = "",
    /** Камікадзе вже пішов на свій вибух. */
    val blastUsed: Boolean = false,
    /** Головна новина, що показується на початку фази. */
    val news: String = "",
    /** Особисті результати перевірок: id → (ключ → текст). */
    val notes: Map<String, Map<String, String>> = emptyMap(),
    /** Публічний журнал: ключ (для сортування) → текст. */
    val log: Map<String, String> = emptyMap(),
    val winner: String = "",
    /** Номер запису гри; є лише в прихованих кімнатах (див. Hidden). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val rev: Int = 0,
    /** Шерифа вже немає. Заповнено, коли ролі інших невідомі; інакше видно з ролей. */
    @Transient
    val sheriffOut: Boolean? = null,
) {
    fun role(id: String): Role? = roles[id]?.let { r -> Role.entries.firstOrNull { it.name == r } }
    fun alive(id: String) = id in roles && id !in dead

    /** Що гравець робить цієї ночі: у Сержанта й Камікадзе це залежить від ходу гри. */
    fun actOf(id: String): NightAct {
        val r = role(id) ?: return NightAct.NONE
        return when (r) {
            Role.SERGEANT -> if (sheriffOut ?: aliveIds.none { role(it) == Role.SHERIFF }) NightAct.CHECK_MAFIA else NightAct.NONE
            Role.KAMIKAZE -> if (blastUsed) NightAct.NONE else NightAct.BLAST
            else -> r.act
        }
    }
    val aliveIds get() = roles.keys.filter { it !in dead }.sorted()
    val inGame get() = state != State.LOBBY && state != State.OVER
    val inLobby get() = state == State.LOBBY
}

@Serializable
data class Msg(
    val from: String = "",
    val name: String = "",
    val text: String = "",
    val t: Long = 0,
    /** Канал: all / mafia / dead / sys. */
    val ch: String = "all",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Room(
    val name: String = "",
    val host: String = "",
    val created: Long = 0,
    val players: Map<String, Player> = emptyMap(),
    val settings: Settings = Settings(),
    val game: Game = Game(),
    val chat: Map<String, Msg> = emptyMap(),
    /**
     * Захищена кімната: читають її лише гравці, а пише кожен тільки своє. Id гравця тут — його id входу (Auth.uid).
     * У звичайній кімнаті поля немає зовсім: старі правила бази його не пропустять.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val secure: Boolean = false,
    /** Прихована кімната: захищена, а ролі, нічні дії й таємні чати лежать окремо (див. Hidden). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val hidden: Boolean = false,
) {
    fun nameOf(id: String) = players[id]?.name?.ifBlank { null } ?: "Гравець"
    val narrator get() = if (settings.human) settings.narratorId.takeIf { it in players } ?: host else ""
    /** Хто отримає ролі: усі, крім ведучого-людини. */
    val rolePlayers get() = players.entries.sortedBy { it.value.joined }.map { it.key }.filter { it != narrator }
}

object Channel {
    const val ALL = "all"
    const val MAFIA = "mafia"
    const val DEAD = "dead"
    const val SYS = "sys"
}

val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}
