package ua.mafia.game

import androidx.compose.foundation.background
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    var ch by remember(preferred) { mutableStateOf(preferred) }
    if (ch !in channels) ch = Channel.ALL

    val msgs = r.chat.entries.sortedBy { it.key }
        .filter { it.value.ch == ch || (it.value.ch == Channel.SYS && ch == Channel.ALL) }
    val list = rememberLazyListState()
    LaunchedEffect(msgs.size, ch) { if (msgs.isNotEmpty()) list.animateScrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        if (channels.size > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            channels.forEach { c ->
                FilterChip(ch == c, { ch = c }, label = { Text(channelTitle(c)) })
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
            state = list, reverseLayout = true, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(msgs.reversed(), key = { it.key }) { m -> Message(r, m.value, me) }
            if (msgs.isEmpty()) item {
                Text("Повідомлень ще немає.", color = Palette.muted, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
            }
        }
        ChatInput(vm, r, ch)
    }
}

@Composable
private fun Message(r: Room, m: Msg, me: String) {
    if (m.ch == Channel.SYS) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text(
                m.text, Modifier.background(Palette.gold.copy(alpha = .10f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                color = Palette.gold, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, textAlign = TextAlign.Center,
            )
        }
        return
    }
    val mine = m.from == me
    val narr = r.settings.human && m.from == r.narrator && m.ch == Channel.ALL && r.game.inGame
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        if (!mine) { Avatar(m.name, m.from, 28.dp); Spacer(Modifier.width(6.dp)) }
        Column(
            Modifier.widthIn(max = 320.dp)
                .background(
                    when {
                        narr -> Palette.gold.copy(alpha = .16f)
                        m.ch == Channel.MAFIA -> Palette.red.copy(alpha = if (mine) .30f else .18f)
                        mine -> Color(0xFF34406A)
                        else -> Color.White.copy(alpha = .07f)
                    },
                    RoundedCornerShape(14.dp),
                ).padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            if (!mine) Text(
                if (narr) "${m.name} · ведучий" else m.name,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = if (narr) Palette.gold else avatarColor(m.from),
            )
            Text(m.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun ChatInput(vm: GameViewModel, r: Room, ch: String) {
    var text by remember { mutableStateOf("") }
    val blocked = r.writable(vm.myId, ch)
    fun send() { if (blocked == null && text.isNotBlank()) { vm.send(text, ch); text = "" } }
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.take(500) },
            modifier = Modifier.weight(1f).onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && !e.isShiftPressed) { send(); true } else false
            },
            enabled = blocked == null,
            placeholder = { Text(blocked ?: "Повідомлення · ${channelTitle(ch).lowercase()} чат", maxLines = 2) },
            maxLines = 4,
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
        )
        IconButton(::send, enabled = blocked == null && text.isNotBlank()) {
            Icon(Icons.AutoMirrored.Filled.Send, "Надіслати", tint = if (blocked == null) channelColor(ch) else Palette.muted)
        }
    }
}
