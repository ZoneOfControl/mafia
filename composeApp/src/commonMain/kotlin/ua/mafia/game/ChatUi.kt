package ua.mafia.game

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private fun channelTitle(ch: String) = when (ch) {
    Channel.MAFIA -> "Мафія"
    Channel.DEAD -> "Вибулі"
    else -> "Загальний"
}

private fun channelColor(ch: String) = when (ch) {
    Channel.MAFIA -> Palette.red
    Channel.DEAD -> Palette.muted
    else -> Palette.gold
}

/**
 * Який чат показати, коли фаза змінилася. Мафію, що саме пише своїм, не перемикаємо:
 * інакше вона допише й надішле таємне в загальний чат.
 */
internal fun nextChannel(current: String, preferred: String, draft: String, canWrite: Boolean): String =
    if (current == Channel.MAFIA && draft.isNotBlank() && canWrite) current else preferred

@Composable
fun Chat(vm: GameViewModel, r: Room) {
    val me = vm.myId
    val channels = r.readable(me)
    // Мафія вночі одразу бачить свій чат, решта — загальний
    val preferred = when {
        r.game.state == State.NIGHT && Channel.MAFIA in channels && r.game.alive(me) -> Channel.MAFIA
        r.game.inGame && !r.game.alive(me) && r.narrator != me -> Channel.DEAD
        else -> Channel.ALL
    }
    var ch by remember { mutableStateOf(preferred) }
    // У кожного чату своя чернетка: набране для мафії не має опинитися в полі загального чату
    val drafts = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(preferred) { ch = nextChannel(ch, preferred, drafts[ch].orEmpty(), r.writable(me, ch) == null) }
    if (ch !in channels) ch = Channel.ALL

    val msgs = r.chat.entries.sortedBy { it.key }
        .filter { it.value.ch == ch || (it.value.ch == Channel.SYS && ch == Channel.ALL) }
    val list = rememberLazyListState()
    LaunchedEffect(msgs.size, ch) { if (msgs.isNotEmpty()) list.animateScrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        if (channels.size > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            channels.forEach { c ->
                ThemedTab(ch == c, channelTitle(c), channelColor(c)) { ch = c }
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
            state = list, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(msgs.reversed(), key = { it.key }) { m -> Message(r, m.value, me, m.value.from in vm.muted) { vm.toggleMute(m.value.from) } }
            if (msgs.isEmpty()) item {
                Text("Повідомлень ще немає.", color = Palette.muted, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
            }
        }
        ChatInput(vm, r, ch, drafts[ch].orEmpty()) { drafts[ch] = it }
    }
}

@Composable
private fun Message(r: Room, m: Msg, me: String, hidden: Boolean, onToggleMute: () -> Unit) {
    if (m.ch == Channel.SYS) { SystemLine(m.text); return }
    val mine = m.from == me
    val narr = r.settings.human && m.from == r.narrator && m.ch == Channel.ALL && r.game.inGame
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        if (!mine) {
            // Торкнутися аватарки — приховати / показати повідомлення цього гравця (лише в себе)
            Box {
                Box(Modifier.clickable(onClickLabel = if (hidden) "Показати повідомлення ${m.name}" else "Приховати повідомлення ${m.name}") { menu = true }) {
                    Avatar(m.name, m.from, 28.dp)
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        { Text(if (hidden) "Показати повідомлення ${m.name}" else "Приховати повідомлення ${m.name}") },
                        { menu = false; onToggleMute() },
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
        }
        Column(Modifier.widthIn(max = 320.dp).bubble(mine, m.ch == Channel.MAFIA, narr)) {
            if (!mine) BubbleName(if (narr) "${m.name} · ведучий" else m.name, if (narr) Palette.gold else if (LookState.look == Look.CASE) Palette.blue else avatarColor(m.from))
            if (hidden) Text("Повідомлення приховано", style = MaterialTheme.typography.bodyMedium, color = Palette.muted, fontStyle = FontStyle.Italic)
            else Text(m.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun ChatInput(vm: GameViewModel, r: Room, ch: String, text: String, onText: (String) -> Unit) {
    val blocked = r.writable(vm.myId, ch)
    val focus = remember { FocusRequester() }
    // Порожнє повідомлення не надсилаємо, але кнопка однаково відгукується: ставить курсор у поле
    fun send() { if (blocked == null) { if (text.isNotBlank()) { vm.send(text, ch); onText("") } else focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text, onValueChange = { onText(it.take(500)) },
            modifier = Modifier.weight(1f).focusRequester(focus).onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && !e.isShiftPressed) { send(); true } else false
            },
            enabled = blocked == null,
            placeholder = { Text(blocked ?: "Повідомлення · ${channelTitle(ch).lowercase()} чат", maxLines = 2) },
            maxLines = 4,
            shape = RoundedCornerShape(if (LookState.look == Look.CINEMA || LookState.look == Look.CASE) 2.dp else 20.dp),
            colors = themedFieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
        )
        IconButton(::send, enabled = blocked == null) {
            Icon(Icons.AutoMirrored.Filled.Send, "Надіслати", tint = if (blocked == null) channelColor(ch) else Palette.muted)
        }
    }
}
