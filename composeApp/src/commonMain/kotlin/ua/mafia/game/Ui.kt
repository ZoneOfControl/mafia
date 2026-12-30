package ua.mafia.game

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun MafiaApp(vm: GameViewModel) {
    val r = vm.room
    val look = r?.let { Look.of(it.settings.theme) } ?: Look.CASE
    val night = r?.game?.state == State.NIGHT
    val systemDark = isSystemInDarkTheme()
    val dark = when (vm.brightness) { Brightness.LIGHT -> false; Brightness.DARK -> true; Brightness.SYSTEM -> systemDark }
    // Палітра читає ці значення під час композиції; зміна теми перебудовує екран повністю (key).
    LookState.look = look
    LookState.night = night
    LookState.dark = dark && look.darkable
    key(look, LookState.dark) { MafiaTheme(look) { MafiaRoot(vm, look, night) } }
}

@Composable
private fun MafiaRoot(vm: GameViewModel, look: Look, night: Boolean) {
    val r = vm.room
    LookBackground(look, night) {
      CompositionLocalProvider(LocalContentColor provides look.colors.text) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            if (vm.offline) Row(
                Modifier.fillMaxWidth().background(Palette.red.copy(alpha = .25f)).padding(6.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.WifiOff, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Немає зв'язку з сервером…", style = MaterialTheme.typography.labelMedium)
            }
            vm.update?.let { UpdateBanner(vm, it) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // Умова «лобі» рахується окремо: ланцюжок «r == null / r.game.state == ...» компілятор
                // Kotlin/Wasm у production-збірці перетворював на switch по r і падав (illegal cast).
                val lobby = r?.game?.inLobby ?: false
                if (r == null) RoomFrame(header = {}, body = { MenuScreen(vm) })
                else if (lobby) LobbyScreen(vm, r)
                else GameScreen(vm, r)
                vm.toast?.let { Toast(it) { vm.toast = null } }
            }
        }
      }
    }
    vm.error?.let { e ->
        AlertDialog(
            onDismissRequest = { vm.error = null },
            confirmButton = { TextButton({ vm.error = null }) { Text("Зрозуміло") } },
            text = { Text(e) },
        )
    }
    if (vm.termsPending != null) TermsDialog(onAccept = vm::acceptTerms, onDecline = vm::declineTerms)
    vm.offer?.let { OfferDialog(vm, it) }
    if (vm.needPlayers) NeedPlayersDialog(vm)
    if (vm.practiceIntro) PracticeDialog(vm)
    if (vm.confirmDelete) DeleteDataDialog(vm)
    if (vm.showSettings) SettingsDialog(vm)
    if (vm.showFeedback) FeedbackDialog(vm)
    if (vm.showOnboarding && vm.termsPending == null && vm.error == null) OnboardingDialog(vm)
}

/** «Почати гру» натиснули, а гравців замало: кличемо друзів або граємо з ботами. */
@Composable
private fun NeedPlayersDialog(vm: GameViewModel) {
    val r = vm.room ?: return
    val n = r.players.size
    val need = MIN_PLAYERS - r.rolePlayers.size
    AlertDialog(
        onDismissRequest = { vm.needPlayers = false },
        icon = { Icon(Icons.Filled.Groups, null, Modifier.size(40.dp), tint = Palette.gold) },
        title = { Text("Недостатньо гравців", textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text((if (n == 1) "Ти тут поки сам(а)." else "Зараз у кімнаті ${playersText(n)}.") +
                    " Щоб почати, потрібно ще щонайменше $need.")
                Spacer(Modifier.height(16.dp))
                Button({ vm.needPlayers = false; vm.share() }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(Icons.Filled.Share, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Покликати друзів")
                }
                // З друзями в кімнаті ботів не пропонуємо: гра з ботами — лише для одного
                if (n == 1) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton({ vm.needPlayers = false; vm.practiceIntro = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.gold), border = BorderStroke(2.dp, Palette.gold)) {
                        Icon(Icons.Filled.SmartToy, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Зіграти з ботами")
                    }
                }
            }
        },
        confirmButton = { TextButton({ vm.needPlayers = false }) { Text("Закрити") } },
    )
}

/** Перед грою з ботами: що це й що робити. */
@Composable
private fun PracticeDialog(vm: GameViewModel) {
    @Composable fun Step(icon: ImageVector, title: String, text: String) =
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = Palette.gold)
            Spacer(Modifier.width(12.dp))
            Column { Text(title, fontWeight = FontWeight.Bold); Text(text, style = MaterialTheme.typography.bodyMedium) }
        }
    AlertDialog(
        onDismissRequest = { vm.practiceIntro = false },
        icon = { Icon(Icons.Filled.SmartToy, null, Modifier.size(40.dp), tint = Palette.gold) },
        title = { Text("Гра з ботами", textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Ти граєш проти програми: ти і ${Practice.BOTS} ботів. Двоє з вас — мафія, решта її шукає.")
                Spacer(Modifier.height(8.dp))
                Step(Icons.Filled.Bedtime, "Ніч", "Натисни на гравця, якщо твоя роль має хід.")
                Step(Icons.Filled.WbSunny, "День", "Почитай у чаті, кого підозрюють боти.")
                Step(Icons.Filled.HowToVote, "Голосування", "Натисни на того, кого вважаєш мафією.")
                Text("Зверху завжди буде підказка, що робити зараз." + if (vm.room != null) " Твоя кімната закриється." else "",
                    Modifier.padding(top = 8.dp), color = Palette.muted, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button(vm::startPractice) { Text("Почати") } },
        dismissButton = { TextButton({ vm.practiceIntro = false }) { Text("Скасувати") } },
    )
}

@Composable
private fun DeleteDataDialog(vm: GameViewModel) {
    AlertDialog(
        onDismissRequest = { vm.confirmDelete = false },
        title = { Text("Видалити мої дані?") },
        text = {
            Text(
                "Тебе буде прибрано з кімнати, а всі твої повідомлення в її чаті — видалено з сервера. " +
                    "На цьому пристрої зітруться ім'я, ідентифікатор гравця й налаштування. " +
                    "Відкриті теми залишаться. Скасувати це неможливо."
            )
        },
        confirmButton = { TextButton(vm::deleteMyData) { Text("Видалити", color = Palette.red) } },
        dismissButton = { TextButton({ vm.confirmDelete = false }) { Text("Скасувати") } },
    )
}

/** Mac і веб: умова для платного набору (нуарні теми чи розширені ролі) і поле для промокоду за донат. */
@Composable
private fun OfferDialog(vm: GameViewModel, product: String) {
    val roles = product == ROLES_PRODUCT
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun tg(text: String) = vm.pf.openUrl("$AUTHOR_TG?text=" + text.encodeUrl())
    AlertDialog(
        onDismissRequest = { vm.offer = null },
        title = { Text(if (roles) "Розширені ролі" else "Нуарні теми") },
        text = {
            Column {
                Text(
                    if (roles) Role.entries.filter { it.paid }.joinToString { it.title } + " — подяка за донат від 100 грн на розвиток гри."
                    else "Кіно, Чикаго 1930 і Неонуар — подяка за донат від 100 грн на розвиток гри."
                )
                Spacer(Modifier.height(8.dp))
                Text("1. Задонать від 100 грн.\n2. Напиши мені в Telegram — надішлю особистий промокод.\n3. Введи його нижче.",
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (roles) "Код одноразовий і відкриває ролі на цьому пристрої. Ролі для партії вмикає власник кімнати — грати з ними можуть усі в кімнаті."
                    else "Код одноразовий і відкриває теми на цьому пристрої. Тему для кімнати обирає її власник — гравці бачать її, поки він у кімнаті.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.muted)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (DONATE_URL.isNotBlank()) OutlinedButton({ vm.pf.openUrl(DONATE_URL) }) { Text("Задонатити") }
                    OutlinedButton({ tg("Привіт! Задонатив на Мафію, хочу промокод на " + (if (roles) "розширені ролі" else "нуарні теми") + " 🎭") }) { Text("Написати") }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(code, { code = it.uppercase().take(16); err = null }, Modifier.fillMaxWidth(),
                    label = { Text("Промокод") }, singleLine = true, isError = err != null,
                    supportingText = err?.let { e -> { Text(e) } })
            }
        },
        confirmButton = {
            Button({
                busy = true
                scope.launch { err = vm.redeemCode(code); busy = false }
            }, enabled = !busy && code.isNotBlank()) { Text(if (busy) "Перевіряю…" else "Активувати") }
        },
        dismissButton = { TextButton({ vm.offer = null }) { Text("Закрити") } },
    )
}

/** Кодування тексту для параметра посилання (UTF-8, як encodeURIComponent). */
internal fun String.encodeUrl(): String = buildString {
    for (b in this@encodeUrl.encodeToByteArray()) {
        val c = b.toInt() and 0xff
        if (c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c.toChar() in "-_.~") append(c.toChar())
        else { append('%'); append("0123456789ABCDEF"[c shr 4]); append("0123456789ABCDEF"[c and 15]) }
    }
}

/** Змінити, якщо правила суттєво зміняться — тоді всі погодяться з ними ще раз. */
const val TERMS_VERSION = "1"

const val TERMS_TEXT =
    "У кімнатах є чат. Граючи в «Мафію», ти погоджуєшся:\n\n" +
    "• не ображати й не цькувати інших гравців, не погрожувати;\n" +
    "• не писати нічого, що розпалює ворожнечу (через національність, віру, стать, орієнтацію тощо);\n" +
    "• не надсилати непристойного чи сексуального вмісту, сцен насильства, реклами й спаму;\n" +
    "• не поширювати чужих особистих даних (телефони, адреси, фото).\n\n" +
    "«Вбивства» в грі — лише частина вигаданого сюжету.\n\n" +
    "Якщо хтось порушує правила: приховай його повідомлення (торкнись його аватарки в чаті), " +
    "а власник кімнати може прибрати його з кімнати. Повідомити розробника про порушення можна через " +
    "розділ «Конфіденційність» на головному екрані."

@Composable
fun TermsDialog(onAccept: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("Правила спілкування") },
        text = { Text(TERMS_TEXT, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onAccept) { Text("Погоджуюсь") } },
        dismissButton = { TextButton(onDecline) { Text("Скасувати") } },
    )
}

@Composable
private fun UpdateBanner(vm: GameViewModel, u: UpdateInfo) {
    Surface(color = Palette.gold.copy(alpha = .16f)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SystemUpdate, null, tint = Palette.gold)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Нова версія ${u.versionName}", fontWeight = FontWeight.Bold)
                    if (u.notes.isNotBlank()) Text(u.notes, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(vm::dismissUpdate) { Text("Пізніше") }
                Button(vm::installUpdate, enabled = vm.updateProgress == null) { Text(vm.pf.updateLabel) }
            }
            vm.updateProgress?.let { LinearProgressIndicator(progress = { it }, Modifier.fillMaxWidth().padding(top = 6.dp)) }
        }
    }
}

@Composable
private fun Toast(text: String, onDone: () -> Unit) {
    LaunchedEffect(text) { delay(4000); onDone() }
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, shape = RoundedCornerShape(12.dp), color = Color(0xFF30364D), contentColor = Color.White, shadowElevation = 6.dp) {
            Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 420.dp))
        }
    }
}

// ---------- Меню ----------

@Composable
private fun MenuScreen(vm: GameViewModel) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.size(96.dp).clip(CircleShape).background(Palette.red.copy(alpha = .18f))
                    .border(2.dp, Palette.gold.copy(alpha = .6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.TheaterComedy, null, Modifier.size(56.dp), tint = Palette.gold) }
            Spacer(Modifier.height(16.dp))
            Text("МАФІЯ", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Palette.gold, letterSpacing = 6.sp)
            Text("Онлайн-гра для компанії друзів", color = Palette.muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))

            OutlinedTextField(
                value = vm.name, onValueChange = vm::updateName,
                label = { Text("Твоє ім'я") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            if (!vm.serverFixed) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = vm.server, onValueChange = vm::updateServer,
                    label = { Text("Адреса сервера (Firebase)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
            Spacer(Modifier.height(20.dp))
            ThemedButton(vm::create, Modifier.fillMaxWidth(), enabled = !vm.busy) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text("Створити кімнату")
            }
            Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(Modifier.weight(1f))
                Text("  або  ", color = Palette.muted)
                HorizontalDivider(Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = vm.joinCode, onValueChange = { v -> vm.joinCode = v.filter { it.isDigit() }.take(5) },
                    label = { Text("Код кімнати") }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { vm.join() }),
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton({ vm.join() }, Modifier.heightIn(min = 56.dp), enabled = !vm.busy) {
                    Icon(Icons.AutoMirrored.Filled.Login, null); Spacer(Modifier.width(6.dp)); Text("Увійти")
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton({ vm.practiceIntro = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !vm.busy) {
                Icon(Icons.Filled.SmartToy, null); Spacer(Modifier.width(8.dp)); Text("Гра з ботами")
            }
            Text("Ти і ${Practice.BOTS} ботів. Друзі та інтернет не потрібні.", color = Palette.muted,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            if (vm.busy) CircularProgressIndicator(Modifier.padding(top = 24.dp))
            Spacer(Modifier.height(32.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Версія ${BuildInfo.VERSION_NAME}", color = Palette.muted, style = MaterialTheme.typography.bodySmall)
                IconButton(vm::toggleSound) {
                    Icon(if (vm.soundOn) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                        if (vm.soundOn) "Вимкнути звук" else "Увімкнути звук", tint = Palette.muted)
                }
            }
            OutlinedButton(vm::inviteToApp, Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Запросити друзів у гру")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton({ vm.showSettings = true }, Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Settings, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Налаштування")
            }
            RulesButton()
            TextButton({ vm.showFeedback = true }) { Text("Відгук і ідеї") }
            TextButton({ vm.pf.openUrl(PRIVACY_URL) }) { Text("Конфіденційність", color = Palette.muted) }
            TextButton({ vm.confirmDelete = true }, enabled = !vm.busy) { Text("Видалити мої дані", color = Palette.muted) }
        }
    }
}

// ---------- Спільні елементи ----------

@Composable
fun Avatar(name: String, id: String, size: Dp = 36.dp, dead: Boolean = false) = ThemedAvatar(name, id, size, dead)

@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, enabled: Boolean, min: Int, max: Int, step: Int = 1, label: String = "", format: (Int) -> String = { "$it" }) {
    val what = if (label.isBlank()) "" else ": $label"
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onChange((value - step).coerceAtLeast(min)) }, enabled = enabled && value > min) { Icon(Icons.Filled.Remove, "Менше$what") }
        Text(format(value), Modifier.widthIn(min = 44.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
        IconButton({ onChange((value + step).coerceAtMost(max)) }, enabled = enabled && value < max) { Icon(Icons.Filled.Add, "Більше$what") }
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) = ThemedSection(modifier) { content() }

@Composable
fun RulesButton() {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }) { Text("Правила й ролі") }
    if (open) RulesDialog { open = false }
}

@Composable
fun RulesDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text("Закрити") } },
        title = { Text("Як грати") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Місто живе вдень і спить уночі. Уночі мафія таємно обирає жертву, а ролі з особливими " +
                        "здібностями роблять свої ходи. Удень усі обговорюють у чаті, хто мафія, і голосують, кого вигнати.\n\n" +
                        "• Вигнати можна лише того, за кого проголосувало більше, ніж утрималось.\n" +
                        "• При нічиїй кандидати отримують слово для захисту, потім переголосування. Знову нічия — ніхто не йде.\n" +
                        "• Мирні перемагають, коли не лишилось мафії (і Маніяка). Мафія — коли її не менше, ніж решти.\n" +
                        "• Вибулі бачать усі ролі й можуть спілкуватися в чаті вибулих.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                Role.entries.forEach { role ->
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Icon(role.icon, null, tint = role.color, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(role.title + if (role.paid) " · розширений набір" else "", fontWeight = FontWeight.Bold, color = role.color)
                            Text(role.about, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
    )
}

/** Широкий екран (Mac, планшет, комп'ютер). */
@Composable
fun Adaptive(content: @Composable (wide: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) { content(maxWidth >= 820.dp) }
}
