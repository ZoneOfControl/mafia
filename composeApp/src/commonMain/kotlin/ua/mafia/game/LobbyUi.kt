package ua.mafia.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role as A11yRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Верхня панель кімнати. */
@Composable
fun RoomTopBar(vm: GameViewModel, r: Room, title: String, subtitle: String, extra: @Composable () -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    var rules by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // Довге слово («Голосування») на вузькому екрані великим шрифтом розривалося б посередині
            val long = title.split(' ').any { it.length > 9 }
            Text(title, style = if (long) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        extra()
        Box {
            IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Меню") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Запросити друзів") }, { menu = false; vm.share() }, leadingIcon = { Icon(Icons.Filled.Share, null) })
                DropdownMenuItem({ Text("Правила й ролі") }, { menu = false; rules = true })
                DropdownMenuItem({ Text("Конфіденційність") }, { menu = false; vm.pf.openUrl(PRIVACY_URL) })
                DropdownMenuItem({ Text(if (vm.soundOn) "Вимкнути звук" else "Увімкнути звук") }, { menu = false; vm.toggleSound() })
                DropdownMenuItem({ Text("Налаштування") }, { menu = false; vm.showSettings = true }, leadingIcon = { Icon(Icons.Filled.Settings, null) })
                DropdownMenuItem({ Text("Відгук і ідеї") }, { menu = false; vm.showFeedback = true })
                DropdownMenuItem({ Text("Вийти з кімнати") }, { menu = false; vm.leave() },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null) })
                if (vm.isHost && !vm.practice) DropdownMenuItem({ Text("Закрити кімнату для всіх", color = Palette.red) }, { menu = false; vm.closeRoom() })
                DropdownMenuItem({ Text("Видалити мої дані", color = Palette.red) }, { menu = false; vm.confirmDelete = true })
            }
        }
    }
    if (rules) RulesDialog { rules = false }
}

/** На вузькому екрані — вкладки, на широкому — дві колонки. */
@Composable
fun TwoPane(r: Room, myId: String, mainTitle: String, main: @Composable () -> Unit, chat: @Composable () -> Unit) {
    Adaptive { wide ->
        if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1.1f).fillMaxSize()) { main() }
            Surface(Modifier.weight(1f).fillMaxSize().padding(bottom = 12.dp), shape = RoundedCornerShape(16.dp), color = Color.White.copy(alpha = .04f)) { chat() }
        } else {
            var tab by remember { mutableIntStateOf(0) }
            // Непрочитані повідомлення, поки відкрита інша вкладка
            var seen by remember { mutableIntStateOf(r.chat.size) }
            if (tab == 1) seen = r.chat.size
            // Нова фаза — показуємо дії
            LaunchedEffect(r.game.phase) { if (r.game.state == State.NIGHT || r.game.state == State.VOTE || r.game.state == State.REVOTE) tab = 0 }
            Column(Modifier.fillMaxSize()) {
                TabRow(tab, containerColor = Color.Transparent) {
                    Tab(tab == 0, { tab = 0 }, text = { Text(mainTitle) })
                    Tab(tab == 1, { tab = 1 }, text = {
                        val unread = (r.chat.size - seen).coerceAtLeast(0)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Чат")
                            if (unread > 0) { Spacer(Modifier.width(6.dp)); Badge { Text("$unread") } }
                        }
                    })
                }
                Box(Modifier.weight(1f).fillMaxWidth()) { if (tab == 0) main() else chat() }
            }
        }
    }
}

@Composable
fun LobbyScreen(vm: GameViewModel, r: Room) {
    RoomFrame(header = {
        RoomTopBar(vm, r, r.name, "Кімната ${vm.code} · ${playersText(r.players.size)}") {
            TextButton(vm::share) {
                Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text(vm.code ?: "", fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            }
        }
    }, body = { TwoPane(r, vm.myId, "Кімната", main = { LobbyMain(vm, r) }, chat = { Chat(vm, r) }) })
}

@Composable
private fun LobbyMain(vm: GameViewModel, r: Room) {
    val host = vm.isHost
    val s = r.settings
    val eff = Logic.effective(r)
    val err = Logic.startError(r)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard {
            SectionTitle("Гравці")
            Spacer(Modifier.height(6.dp))
            r.players.entries.sortedBy { it.value.joined }.forEach { (id, p) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.name, id)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name + if (id == vm.myId) " (ти)" else "", fontWeight = FontWeight.Medium)
                        val tags = listOfNotNull(
                            "власник кімнати".takeIf { id == r.host },
                            "ведучий".takeIf { s.human && id == r.narrator },
                            "не на зв'язку".takeIf { vm.clock - p.seen > 25_000 && id != vm.myId },
                        )
                        if (tags.isNotEmpty()) Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Palette.muted)
                    }
                    if (id == r.host) Icon(Icons.Filled.Star, null, tint = Palette.gold, modifier = Modifier.size(18.dp))
                    if (s.human && id == r.narrator) Icon(Icons.Filled.RecordVoiceOver, null, tint = Palette.gold, modifier = Modifier.size(18.dp))
                    if (host && id != vm.myId) IconButton({ vm.kick(id) }) { Icon(Icons.Filled.Close, "Прибрати", tint = Palette.muted) }
                }
            }
        }

        SectionCard {
            SectionTitle("Оформлення")
            Text(if (host) "Обери, як виглядатиме гра для всіх у кімнаті." else "Обирає власник кімнати.",
                style = MaterialTheme.typography.bodySmall, color = Palette.muted)
            Spacer(Modifier.height(8.dp))
            val cur = Look.of(s.theme)
            val shop = vm.pf.store?.state?.collectAsState()?.value
            val owned = vm.ownsThemes || shop?.owns(THEMES_PRODUCT) == true
            Look.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { l ->
                        val sel = l == cur
                        val locked = l.paid && !owned
                        Row(
                            Modifier.weight(1f).heightIn(min = 48.dp).choiceDecor(sel, Palette.gold)
                                .selectable(sel, enabled = host, role = A11yRole.RadioButton) {
                                    if (sel) Unit else if (locked) vm.lockedTheme() else vm.setSettings(s.copy(theme = l.key))
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(14.dp).background(l.colors.accent, CircleShape).border(1.dp, l.colors.text.copy(alpha = .5f), CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(l.title, color = choiceInk(sel), fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (locked && host) Icon(Icons.Filled.Lock, "Платна тема", tint = Palette.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (host && !owned) {
                Spacer(Modifier.height(2.dp))
                if (shop != null) {
                    Button({ vm.lockedTheme() }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(shop.prices[THEMES_PRODUCT]?.let { "Відкрити 3 нуарні теми — $it" } ?: "Відкрити 3 нуарні теми")
                    }
                    Text("Разова покупка в Google Play. Є промокод? Його можна ввести у вікні оплати.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.muted)
                } else {
                    Button({ vm.offer = THEMES_PRODUCT }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Відкрити 3 нуарні теми")
                    }
                }
            }
        }

        SectionCard {
            SectionTitle("Ведучий")
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(!s.human, { vm.setSettings(s.copy(human = false)) }, SegmentedButtonDefaults.itemShape(0, 2), enabled = host) { Text("Застосунок") }
                SegmentedButton(s.human, { vm.setSettings(s.copy(human = true, narratorId = s.narratorId.ifBlank { vm.myId })) },
                    SegmentedButtonDefaults.itemShape(1, 2), enabled = host) { Text("Людина") }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (s.human) "Ведучий не грає: бачить усі ролі й нічні ходи, сам перемикає фази й може вивести гравця з гри."
                else "Застосунок сам оголошує ніч і день, рахує голоси й перемикає фази за таймером.",
                style = MaterialTheme.typography.bodySmall, color = Palette.muted,
            )
            if (s.human) {
                var open by remember { mutableStateOf(false) }
                Box {
                    TextButton({ open = true }, enabled = host) {
                        Icon(Icons.Filled.RecordVoiceOver, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text("Веде: ${r.nameOf(r.narrator)}")
                    }
                    DropdownMenu(open, { open = false }) {
                        r.players.entries.sortedBy { it.value.joined }.forEach { (id, p) ->
                            DropdownMenuItem({ Text(p.name) }, { open = false; vm.setSettings(s.copy(narratorId = id)) })
                        }
                    }
                }
            }
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Ролі", Modifier.weight(1f))
                Text("авто", color = Palette.muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(6.dp))
                Switch(s.auto, { vm.setSettings(if (it) s.copy(auto = true) else eff.copy(auto = false)) },
                    Modifier.semantics { contentDescription = "Автоматичний набір ролей" }, enabled = host)
            }
            if (s.auto) Text("Набір ролей підбирається сам під кількість гравців.", style = MaterialTheme.typography.bodySmall, color = Palette.muted)
            fun edit(f: (Settings) -> Settings) = vm.setSettings(f(eff).copy(auto = false))
            RoleRow(Role.MAFIA) { Stepper(eff.mafia, { n -> edit { it.copy(mafia = n) } }, host, 0, 5, label = "мафія") }
            RoleSwitch(Role.DON, eff.don, host) { v -> edit { it.copy(don = v) } }
            RoleSwitch(Role.SHERIFF, eff.sheriff, host) { v -> edit { it.copy(sheriff = v) } }
            RoleSwitch(Role.DOCTOR, eff.doctor, host) { v -> edit { it.copy(doctor = v) } }
            RoleSwitch(Role.LOVER, eff.lover, host) { v -> edit { it.copy(lover = v) } }
            RoleSwitch(Role.MANIAC, eff.maniac, host) { v -> edit { it.copy(maniac = v) } }
            RoleSwitch(Role.JOURNALIST, eff.journalist, host) { v -> edit { it.copy(journalist = v) } }
            val n = r.rolePlayers.size
            val civ = (n - Logic.roleList(eff, 0).size).coerceAtLeast(0)
            RoleRow(Role.CIVILIAN) { Text("$civ", fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 18.dp)) }
        }

        SectionCard {
            val shop = vm.pf.store?.state?.collectAsState()?.value
            val owned = vm.ownsRoles || shop?.owns(ROLES_PRODUCT) == true
            SectionTitle("Розширені ролі")
            Text(
                if (owned) "Нові ролі для досвідчених компаній. Натисни на роль, щоб прочитати правила."
                else "Платний набір із 6 ролей. Натисни на роль, щоб прочитати правила.",
                style = MaterialTheme.typography.bodySmall, color = Palette.muted,
            )
            fun edit(f: (Settings) -> Settings) = vm.setSettings(f(eff).copy(auto = false))
            @Composable fun Paid(role: Role, on: Boolean, set: (Settings, Boolean) -> Settings) = RoleRow(role) {
                if (owned) Switch(on, { v -> edit { set(it, v) } }, Modifier.semantics { contentDescription = role.title }, enabled = host)
                else IconButton({ vm.locked(ROLES_PRODUCT) }, enabled = host) { Icon(Icons.Filled.Lock, "${role.title}: платна роль", tint = Palette.muted) }
            }
            Paid(Role.LAWYER, eff.lawyer) { s0, v -> s0.copy(lawyer = v) }
            Paid(Role.SERGEANT, eff.sergeant) { s0, v -> s0.copy(sergeant = v) }
            Paid(Role.IMMORTAL, eff.immortal) { s0, v -> s0.copy(immortal = v) }
            Paid(Role.KAMIKAZE, eff.kamikaze) { s0, v -> s0.copy(kamikaze = v) }
            Paid(Role.WITNESS, eff.witness) { s0, v -> s0.copy(witness = v) }
            Paid(Role.WEREWOLF, eff.werewolf) { s0, v -> s0.copy(werewolf = v) }
            if (host && !owned) {
                Spacer(Modifier.height(4.dp))
                if (shop != null) {
                    Button({ vm.locked(ROLES_PRODUCT) }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(shop.prices[ROLES_PRODUCT]?.let { "Відкрити розширені ролі — $it" } ?: "Відкрити розширені ролі")
                    }
                    if (!vm.ownsThemes && shop.prices[BUNDLE_PRODUCT] != null) {
                        OutlinedButton({ vm.locked(BUNDLE_PRODUCT) }, Modifier.fillMaxWidth()) {
                            Text("Комплект «Теми + ролі» — ${shop.prices[BUNDLE_PRODUCT]}")
                        }
                    }
                    Text("Разова покупка в Google Play. Грати з цими ролями можуть усі в кімнаті, купує лише власник.",
                        style = MaterialTheme.typography.bodySmall, color = Palette.muted)
                } else {
                    Button({ vm.offer = ROLES_PRODUCT }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Відкрити розширені ролі")
                    }
                }
            }
        }

        SectionCard {
            SectionTitle("Налаштування")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Показувати роль вибулого", Modifier.weight(1f).padding(end = 12.dp))
                Switch(s.openRoles, { vm.setSettings(s.copy(openRoles = it)) }, Modifier.semantics { contentDescription = "Показувати роль вибулого" }, enabled = host)
            }
            fun secs(v: Int) = if (v % 60 == 0) "${v / 60} хв" else if (v > 60) "${v / 60}:${(v % 60).toString().padStart(2, '0')}" else "$v с"
            TimerRow("Ніч", s.nightSec, host, 15, 180, ::secs) { vm.setSettings(s.copy(nightSec = it)) }
            TimerRow("Обговорення вдень", s.daySec, host, 30, 600, ::secs) { vm.setSettings(s.copy(daySec = it)) }
            TimerRow("Голосування", s.voteSec, host, 15, 120, ::secs) { vm.setSettings(s.copy(voteSec = it)) }
            TimerRow("Захист при нічиїй", s.defenseSec, host, 15, 180, ::secs) { vm.setSettings(s.copy(defenseSec = it)) }
            if (s.human) Text("З ведучим-людиною таймер лише підказує час — фази перемикає ведучий.",
                style = MaterialTheme.typography.bodySmall, color = Palette.muted)
        }

        if (host) {
            if (err != null) Text(err, color = Palette.red, style = MaterialTheme.typography.bodyMedium)
            ThemedButton(vm::start, Modifier.fillMaxWidth(), enabled = !vm.busy) {
                Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Почати гру")
            }
        } else {
            Text("Чекаємо, поки ${r.nameOf(r.host)} почне гру…", color = Palette.muted, modifier = Modifier.fillMaxWidth().padding(8.dp))
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RoleRow(role: Role, trailing: @Composable () -> Unit) {
    var info by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (info) "Сховати опис ролі" else "Прочитати опис ролі") { info = !info }
            .padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            RoleIcon(role.icon, role.color)
            Spacer(Modifier.width(10.dp))
            Text(role.title, Modifier.weight(1f))
            trailing()
        }
        if (info) Text(role.about, style = MaterialTheme.typography.bodySmall, color = Palette.muted, modifier = Modifier.padding(start = 34.dp, bottom = 6.dp))
    }
}

@Composable
private fun RoleSwitch(role: Role, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) =
    RoleRow(role) { Switch(on, onChange, Modifier.semantics { contentDescription = role.title }, enabled = enabled) }

@Composable
fun RoleIcon(icon: ImageVector, color: Color) = Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))

@Composable
private fun TimerRow(label: String, v: Int, enabled: Boolean, min: Int, max: Int, fmt: (Int) -> String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Stepper(v, onChange, enabled, min, max, step = 15, label = label, format = fmt)
    }
}
