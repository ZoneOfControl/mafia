package ua.mafia.game

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role as A11yRole
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private fun phaseTitle(g: Game) = when (g.state) {
    State.NIGHT -> "Ніч ${g.round}"
    State.DAY -> "День ${g.round}"
    State.VOTE -> "Голосування · день ${g.round}"
    State.DEFENSE -> "Захист · день ${g.round}"
    State.REVOTE -> "Друге голосування · день ${g.round}"
    else -> "Гра закінчена"
}

private fun phaseIcon(g: Game): ImageVector = when (g.state) {
    State.NIGHT -> Icons.Filled.Bedtime
    State.DAY -> Icons.Filled.WbSunny
    State.VOTE, State.REVOTE -> Icons.Filled.HowToVote
    State.DEFENSE -> Icons.Filled.Shield
    else -> Icons.Filled.EmojiEvents
}

private fun nextLabel(g: Game) = when (g.state) {
    State.NIGHT -> "Настає ранок"
    State.DAY -> "До голосування"
    State.VOTE, State.REVOTE -> "Підрахувати голоси"
    State.DEFENSE -> "Переголосування"
    else -> "Далі"
}

@Composable
fun GameScreen(vm: GameViewModel, r: Room) {
    val g = r.game
    RoomFrame(header = {
        RoomTopBar(vm, r, phaseTitle(g), if (vm.practice) "Тренування з ботами" else "Кімната ${vm.code} · ${r.name}") {
            if (g.inGame) TimerChip(g.phaseEnd - vm.clock, r.settings.human)
        }
    }, body = { TwoPane(r, vm.myId, "Гра", main = { GameMain(vm, r) }, chat = { Chat(vm, r) }) })
}

@Composable
private fun TimerChip(leftMs: Long, soft: Boolean) {
    val s = (leftMs / 1000).coerceAtLeast(0)
    ThemedTimer("${s / 60}:${(s % 60).toString().padStart(2, '0')}", urgent = s <= 10 && !soft, soft = soft)
}

@Composable
private fun GameMain(vm: GameViewModel, r: Room) {
    val g = r.game
    val me = vm.myId
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (vm.practice) TipCard(Practice.tip(g, me))
        NewsCard(g)
        if (g.state == State.OVER) OverCard(vm, r)
        else {
            MyRoleCard(vm, r)
            if (vm.isNarrator) NarratorCard(vm, r)
            else if (g.alive(me)) ActionCard(vm, r)
        }
        NotesCard(r, me)
        PlayersCard(vm, r)
        Spacer(Modifier.height(8.dp))
    }
}

/** Гра з ботами: що робити зараз. */
@Composable
private fun TipCard(text: String) = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = Palette.gold.copy(alpha = .16f)) {
    Row(Modifier.padding(12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Lightbulb, null, tint = Palette.gold)
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Що робити зараз", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun NewsCard(g: Game) {
    if (g.news.isBlank()) return
    ThemedSection(accent = true) {
        // Новини фази (хто загинув, хто переміг) зачитуються програмою читання з екрана самі
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            Icon(phaseIcon(g), null, tint = Palette.gold)
            Spacer(Modifier.width(12.dp))
            Text(g.news, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun MyRoleCard(vm: GameViewModel, r: Room) {
    val g = r.game
    val me = vm.myId
    val role = g.role(me)
    var open by remember { mutableStateOf(false) }
    SectionCard(Modifier.clickable(onClickLabel = if (open) "Сховати опис ролі" else "Прочитати опис ролі") { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (icon, color, title) = when {
                vm.isNarrator -> Triple(Icons.Filled.RecordVoiceOver, Palette.gold, "Ти ведучий")
                role == null -> Triple(Icons.Filled.Visibility, Palette.muted, "Ти глядач — гратимеш з наступної партії")
                else -> Triple(role.icon, role.color, "Твоя роль: ${role.title}")
            }
            Icon(icon, null, tint = color, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = color, style = MaterialTheme.typography.titleMedium)
                if (role != null && !g.alive(me)) Text("Ти вибув(ла). Тепер бачиш усі ролі.", color = Palette.muted, style = MaterialTheme.typography.bodySmall)
                else if (role != null) Text("Натисни, щоб ${if (open) "сховати" else "прочитати"} опис", color = Palette.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        AnimatedVisibility(open && role != null) {
            Text(role?.about ?: "", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
        if (role?.isMafia == true) {
            val team = g.roles.keys.filter { it != me && g.role(it)?.isMafia == true }
            if (team.isNotEmpty()) Text(
                "Твоя команда: " + team.joinToString { "${r.nameOf(it)} (${g.role(it)!!.title})" + if (!g.alive(it)) " — вибув" else "" },
                Modifier.padding(top = 8.dp), color = Palette.red, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Рядок-кнопка вибору гравця. */
@Composable
private fun Choice(r: Room, id: String, selected: Boolean, onClick: () -> Unit, extra: String = "", accent: Color = Palette.gold) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).heightIn(min = 48.dp).choiceDecor(selected, accent)
            .selectable(selected, role = A11yRole.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      CompositionLocalProvider(LocalContentColor provides choiceInk(selected)) {
        if (id == SKIP) Icon(Icons.Filled.SkipNext, null, Modifier.size(28.dp), tint = Palette.muted) else Avatar(r.nameOf(id), id, 28.dp)
        Spacer(Modifier.width(10.dp))
        Text(if (id == SKIP) "Утриматись" else r.nameOf(id), Modifier.weight(1f), fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        if (extra.isNotEmpty()) Text(extra, color = Palette.muted, style = MaterialTheme.typography.bodySmall)
        if (selected) { Spacer(Modifier.width(6.dp)); Icon(Icons.Filled.Check, null, tint = if (LookState.look == Look.CINEMA) Color(0xFF9A1C22) else accent) }
      }
    }
}

@Composable
private fun Hint(text: String) = Text(text, color = Palette.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 6.dp))

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))

@Composable
private fun ActionCard(vm: GameViewModel, r: Room) {
    val g = r.game
    val me = vm.myId
    val role = g.role(me) ?: return
    val mine = g.night[me]?.takeIf { it.phase == g.phase }
    SectionCard {
        when (g.state) {
            State.NIGHT -> when (g.actOf(me)) {
                NightAct.NONE -> {
                    Title("Ніч. Ти спиш…")
                    Hint(when (role) {
                        Role.SERGEANT -> "Поки Шериф живий, ти бачиш результати його перевірок. Загине — перевірятимеш сам."
                        Role.IMMORTAL -> "Уночі тебе не вбити. Чекай ранку — і шукай мафію вдень."
                        Role.WEREWOLF -> "Ти спиш. Якщо мафія прийде по тебе — перейдеш на її бік."
                        Role.KAMIKAZE -> "Свій вибух ти вже використав(ла). Тепер допомагай місту вдень."
                        else -> "Мирні вночі нічого не роблять. Чекай ранку — і уважно читай, хто що каже вдень."
                    })
                }
                NightAct.BLAST -> {
                    Title("Піти на вибух?")
                    Hint("Лише раз за гру. Якщо гравець — мафія або Маніяк, гинете обоє. Якщо ні — гинеш лише ти.")
                    (Logic.nightTargets(g, me) + SKIP).forEach { id ->
                        Choice(r, id, mine?.target == id, { vm.nightAct(id) }, accent = Palette.red)
                    }
                }
                NightAct.KILL, NightAct.CHECK_SHERIFF_AND_KILL -> {
                    Title(if (role == Role.DON) "Кого вбиває мафія?" else "Обери жертву")
                    Hint("Мафія голосує разом у своєму чаті. Перемагає більшість" + (if (g.roles.values.any { it == Role.DON.name }) ", при нічиїй — вибір Дона." else "."))
                    val mafiaVotes = g.night.filter { (id, a) -> a.phase == g.phase && g.alive(id) && g.role(id)?.isMafia == true }
                    Logic.nightTargets(g, me).forEach { id ->
                        val who = mafiaVotes.filter { it.value.target == id }.keys.map { r.nameOf(it) }
                        Choice(r, id, mine?.target == id, { vm.nightAct(id, mine?.target2 ?: "") }, who.joinToString(), Palette.red)
                    }
                    if (role == Role.DON) {
                        Spacer(Modifier.height(10.dp))
                        Title("Кого перевірити на Шерифа?")
                        (Logic.donTargets(g, me) + SKIP).forEach { id ->
                            Choice(r, id, mine?.target2 == id, { vm.nightAct(mine?.target ?: "", id) })
                        }
                    }
                }
                NightAct.COMPARE -> {
                    Title("Порівняй двох гравців")
                    Hint("Дізнаєшся, чи грають вони за одну сторону. Обери двох різних.")
                    val opts = Logic.nightTargets(g, me)
                    Text("Перший:", color = Palette.muted)
                    opts.forEach { id -> Choice(r, id, mine?.target == id, { vm.nightAct(id, (mine?.target2 ?: "").takeIf { it != id } ?: "") }) }
                    Spacer(Modifier.height(8.dp))
                    Text("Другий:", color = Palette.muted)
                    opts.filter { it != mine?.target }.forEach { id -> Choice(r, id, mine?.target2 == id, { vm.nightAct(mine?.target ?: "", id) }) }
                }
                else -> {
                    Title(when (g.actOf(me)) {
                        NightAct.CHECK_MAFIA -> "Кого перевірити?"
                        NightAct.HEAL -> "Кого лікувати?"
                        NightAct.VISIT -> "До кого піти?"
                        NightAct.DEFEND -> "Кого з мафії захистити?"
                        NightAct.WATCH -> "За ким стежити?"
                        else -> "Кого вбити?"
                    })
                    when (g.actOf(me)) {
                        NightAct.DEFEND -> Hint("Якщо Шериф перевірить цього гравця цієї ночі, побачить «не мафія».")
                        NightAct.WATCH -> Hint("Вранці дізнаєшся, до кого він ходив уночі.")
                        NightAct.CHECK_MAFIA -> if (role == Role.SERGEANT) Hint("Шерифа більше немає — тепер перевіряєш ти.")
                        NightAct.HEAL -> Hint("Одного гравця двічі поспіль лікувати не можна, себе — лише раз за гру.")
                        NightAct.VISIT -> Hint("Його дія цієї ночі не спрацює, а вдень у нього алібі.")
                        else -> {}
                    }
                    Logic.nightTargets(g, me).forEach { id ->
                        Choice(r, id, mine?.target == id, { vm.nightAct(id) }, accent = role.color)
                    }
                }
            }
            State.DAY -> {
                Title("Обговорення")
                Hint("Сперечайтесь у чаті, хто мафія. Коли всі готові — голосування почнеться раніше.")
                val ready = g.ready.count { it.value == g.phase && g.alive(it.key) }
                val done = g.ready[me] == g.phase
                ThemedButton(vm::ready, Modifier.fillMaxWidth(), enabled = !done) {
                    Icon(Icons.Filled.HowToVote, null); Spacer(Modifier.width(8.dp))
                    Text(if (done) "Готовий(а) · $ready з ${g.aliveIds.size}" else "Готовий(а) до голосування · $ready з ${g.aliveIds.size}")
                }
            }
            State.VOTE, State.REVOTE -> {
                Title(if (g.state == State.REVOTE) "Переголосування" else "Кого вигнати з міста?")
                val cand = Logic.candidates(g)
                if (g.alibi.isNotEmpty() && g.alive(g.alibi) && g.state == State.VOTE) Hint("У ${r.nameOf(g.alibi)} алібі — за нього голосувати не можна.")
                val my = g.votes[me]?.takeIf { it.phase == g.phase }?.target
                val counts = Logic.tally(g).counts
                (cand.filter { it != me } + SKIP).forEach { id ->
                    val n = counts[id] ?: 0
                    Choice(r, id, my == id, { vm.vote(id) }, if (n > 0) "голосів: $n" else "", Palette.red)
                }
                val voted = g.votes.count { it.value.phase == g.phase && g.alive(it.key) }
                Hint("Проголосували $voted з ${g.aliveIds.size}. Голоси відкриті.")
            }
            State.DEFENSE -> {
                Title("Слово для захисту")
                Hint("Говорять: ${g.nominees.keys.joinToString { r.nameOf(it) }}. Решта слухає й готується до переголосування.")
                if (me in g.nominees) {
                    val done = g.ready[me] == g.phase
                    ThemedButton(vm::ready, Modifier.fillMaxWidth(), enabled = !done) { Text(if (done) "Захист завершено" else "Я все сказав(ла)") }
                }
            }
        }
        if (g.state == State.NIGHT && g.actOf(me) != NightAct.NONE && Logic.done(g, me)) {
            Spacer(Modifier.height(6.dp))
            Text("Хід зроблено. Можна змінити до кінця ночі.", color = Palette.green, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NarratorCard(vm: GameViewModel, r: Room) {
    val g = r.game
    ThemedSection(accent = true) {
        ThemedBadge(when (LookState.look) { Look.CASE -> "Рапорт ведучого"; Look.CINEMA -> "Режисерський пульт"; Look.CHICAGO -> "Стіл круп'є"; Look.NEON -> "Пульт ведучого" })
        Spacer(Modifier.height(8.dp))
        when (g.state) {
            State.NIGHT -> {
                Hint("Нічні ходи (бачиш лише ти):")
                Logic.actors(g).forEach { id ->
                    val a = g.night[id]?.takeIf { it.phase == g.phase }
                    val role = g.role(id)!!
                    val text = if (a == null || a.target.isBlank()) "ще думає…" else actionText(r, g.actOf(id), a)
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(role.icon, null, tint = role.color, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${r.nameOf(id)} (${role.title}): $text", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            State.DAY, State.DEFENSE -> {
                val ready = g.ready.count { it.value == g.phase }
                Hint("Готові: $ready з ${Logic.actors(g).size}. Можеш писати в загальний чат — твої повідомлення позначені «ведучий».")
            }
            else -> {
                val t = Logic.tally(g)
                Hint("Голоси: " + (t.counts.entries.sortedByDescending { it.value }.joinToString { "${r.nameOf(it.key)} — ${it.value}" }.ifEmpty { "поки немає" }) +
                    ". Без голосу/утрималось: ${t.skip}.")
            }
        }
        Spacer(Modifier.height(8.dp))
        ThemedButton(vm::next, Modifier.fillMaxWidth(), enabled = !vm.busy) {
            Icon(Icons.Filled.SkipNext, null); Spacer(Modifier.width(8.dp)); Text(nextLabel(g))
        }
        Hint("Щоб вивести гравця з гри вручну, натисни на значок серця біля нього в списку.")
    }
}

/** Опис нічного ходу для ведучого й вибулих. */
private fun actionText(r: Room, act: NightAct, a: Action): String {
    val t = r.nameOf(a.target)
    val t2 = a.target2.takeIf { it.isNotBlank() && it != SKIP }?.let { r.nameOf(it) }
    if (a.target == SKIP) return "чекає"
    return when (act) {
        NightAct.KILL, NightAct.KILL_SOLO -> "вбити $t"
        NightAct.CHECK_SHERIFF_AND_KILL -> "вбити $t" + (t2?.let { ", перевірити $it" } ?: "")
        NightAct.CHECK_MAFIA -> "перевірити $t"
        NightAct.HEAL -> "лікувати $t"
        NightAct.VISIT -> "іде до $t"
        NightAct.COMPARE -> "порівняти $t і ${t2 ?: "…"}"
        NightAct.DEFEND -> "захищає $t"
        NightAct.BLAST -> "вибух на $t"
        NightAct.WATCH -> "стежить за $t"
        NightAct.NONE -> ""
    }
}

@Composable
private fun NotesCard(r: Room, me: String) {
    val g = r.game
    val notes = g.notes[me]?.entries?.sortedBy { it.key }?.map { it.value }.orEmpty()
    val all = if (r.omniscient(me) || g.state == State.OVER) g.notes.flatMap { (id, n) -> n.values.map { "${r.nameOf(id)}: $it" } } else emptyList()
    if (notes.isEmpty() && all.isEmpty()) return
    SectionCard {
        Title(if (notes.isNotEmpty()) "Твої нотатки" else "Перевірки гравців")
        (notes.ifEmpty { all }).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}

@Composable
private fun PlayersCard(vm: GameViewModel, r: Room) {
    val g = r.game
    val me = vm.myId
    SectionCard {
        Title("Гравці · живих ${g.aliveIds.size} з ${g.roles.size}")
        val ids = g.roles.keys.sortedWith(compareBy({ it in g.dead }, { r.players[it]?.joined ?: Long.MAX_VALUE }))
        ids.forEach { id ->
            val dead = id in g.dead
            val role = g.role(id)
            val show = r.canSeeRole(me, id)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(r.nameOf(id), id, 34.dp, dead)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        r.nameOf(id) + if (id == me) " (ти)" else "",
                        textDecoration = if (dead) TextDecoration.LineThrough else null,
                        color = if (dead) Palette.muted else Color.Unspecified, fontWeight = FontWeight.Medium,
                    )
                    val tags = buildList {
                        if (show && role != null) add(role.title)
                        if (dead) add("вибув(ла)")
                        if (!dead && id == g.alibi && g.state != State.NIGHT) add("алібі")
                        if (!dead && g.state == State.DAY && g.ready[id] == g.phase) add("готовий(а)")
                        if (!dead && (g.state == State.VOTE || g.state == State.REVOTE))
                            g.votes[id]?.takeIf { it.phase == g.phase }?.let { add(if (it.target == SKIP) "утримався(лась)" else "голос: ${r.nameOf(it.target)}") }
                        if (!dead && g.state == State.NIGHT && r.omniscient(me))
                            g.night[id]?.takeIf { it.phase == g.phase && it.target.isNotBlank() }?.let { add(actionText(r, g.actOf(id), it)) }
                        if (!dead && id in g.nominees && (g.state == State.DEFENSE || g.state == State.REVOTE)) add("на голосуванні")
                        if (vm.clock - (r.players[id]?.seen ?: 0) > 25_000 && id != me) add(if (id in r.players) "не на зв'язку" else "вийшов")
                    }
                    if (tags.isNotEmpty()) Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                        color = if (show && role != null) role.color else Palette.muted)
                }
                if (show && role != null) Icon(role.icon, null, tint = role.color.copy(alpha = if (dead) .5f else 1f), modifier = Modifier.size(20.dp))
                if (vm.isNarrator && g.inGame) IconButton({ vm.toggleDead(id) }) {
                    Icon(Icons.Filled.HeartBroken, if (dead) "Повернути" else "Вивести з гри", tint = if (dead) Palette.green else Palette.muted)
                }
            }
        }
        val watchers = r.players.keys.filter { it !in g.roles && it != r.narrator }
        if (watchers.isNotEmpty()) Text("Глядачі: " + watchers.joinToString { r.nameOf(it) }, color = Palette.muted,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        if (r.settings.human) Text("Ведучий: ${r.nameOf(r.narrator)}", color = Palette.gold, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun OverCard(vm: GameViewModel, r: Room) {
    val g = r.game
    val color = when (g.winner) {
        Team.MAFIA.name -> Palette.red
        Team.MANIAC.name -> Palette.purple
        Team.TOWN.name -> Palette.blue
        else -> Palette.muted
    }
    val myRole = g.role(vm.myId)
    val won = myRole != null && myRole.team.name == g.winner
    ThemedSection(accent = true) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            FinaleTitle(color)
            Spacer(Modifier.height(6.dp))
            Text(Logic.winnerText(g.winner), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color, textAlign = TextAlign.Center)
            if (myRole != null) Text(if (won) "Ти переміг(ла)!" else "Цього разу не пощастило.", color = Palette.muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            if (LookState.look == Look.CINEMA) Text("У РОЛЯХ", color = Palette.muted, style = MaterialTheme.typography.labelMedium)
            Team.entries.forEach { t ->
                val members = g.roles.keys.filter { g.role(it)?.team == t }
                val tc = when (t) { Team.MAFIA -> Palette.red; Team.MANIAC -> Palette.purple; Team.TOWN -> Palette.blue }
                if (members.isNotEmpty()) CreditLine(t.title, members.joinToString { "${r.nameOf(it)} (${g.role(it)!!.title})" }, tc)
            }
            Spacer(Modifier.height(14.dp))
            ThemedButton(vm::shareResult) {
                Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text("Поділитися результатом")
            }
            Spacer(Modifier.height(6.dp))
            if (vm.isHost) ThemedButton(vm::newGame) {
                Icon(Icons.Filled.Replay, null); Spacer(Modifier.width(8.dp)); Text(if (vm.practice) "Зіграти ще раз" else "Нова гра в цій кімнаті")
            } else Text("Нову партію почне ${r.nameOf(r.host)}.", color = Palette.muted)
            ThemedLink("Вийти з кімнати", vm::leave)
        }
    }
}
