package ua.mafia.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role as A11yRole
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Змінити, якщо туторіал суттєво оновиться — тоді його покажемо всім ще раз. */
const val ONBOARDING_VERSION = "1"

/** Заголовок розділу: для програм читання з екрана позначений як заголовок. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

// ---------- Знайомство при першому запуску ----------

private class Page(val icon: ImageVector, val title: String, val text: String)

private val PAGES = listOf(
    Page(Icons.Filled.TheaterComedy, "Вітаємо в Мафії!",
        "Онлайн-мафія для компанії друзів. Кожен грає зі свого телефона чи комп'ютера, а вести гру може сам застосунок. " +
            "Ось як усе влаштовано — це займе пів хвилини."),
    Page(Icons.Filled.Add, "1. Створи кімнату",
        "Введи своє ім'я й натисни «Створити кімнату». Поділись кодом із 5 цифр або посиланням — друзі зайдуть одразу.\n\n" +
            "Власник кімнати обирає ведучого (застосунок чи людина), ролі й оформлення, а потім тисне «Почати гру». " +
            "Друг уже створив кімнату? Введи її код і натисни «Увійти»."),
    Page(Icons.Filled.TheaterComedy, "2. Отримай роль",
        "Кожен таємно отримує роль. Вночі мафія обирає жертву, а Шериф, Лікар та інші ролі роблять свої ходи. " +
            "Вдень місто сперечається й голосує, кого вигнати.\n\n" +
            "Торкнись картки «Твоя роль» у грі, щоб прочитати, що ти вмієш. Усі ролі — в «Правилах і ролях»."),
    Page(Icons.Filled.Forum, "3. Спілкуйся в чаті",
        "Усі обговорення — в чаті гри. У мафії є свій таємний чат, а у вибулих — свій. " +
            "На телефоні чат — на окремій вкладці, число на ній показує нові повідомлення.\n\n" +
            "Хтось заважає? Торкнись його аватарки, щоб приховати його повідомлення."),
    Page(Icons.Filled.DarkMode, "4. Під себе",
        "Обери світлу чи темну тему. Змінити її, вимкнути звук чи знову відкрити цю підказку можна в «Налаштуваннях» на головному екрані."),
)

@Composable
fun OnboardingDialog(vm: GameViewModel) {
    var page by remember { mutableIntStateOf(0) }
    val p = PAGES[page]
    val last = page == PAGES.lastIndex
    AlertDialog(
        onDismissRequest = { vm.finishOnboarding(skipped = true, page = page) },
        icon = { Icon(p.icon, null, Modifier.size(40.dp), tint = Palette.gold) },
        title = { Text(p.title, Modifier.semantics { heading() }, textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // Нова сторінка зачитується програмою читання з екрана сама
                Text(p.text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
                if (page == 2) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(Role.MAFIA, Role.DON, Role.SHERIFF, Role.DOCTOR, Role.CIVILIAN).forEach {
                            Icon(it.icon, null, Modifier.size(26.dp), tint = it.color)
                        }
                    }
                }
                if (last) {
                    Spacer(Modifier.height(8.dp))
                    BrightnessChoice(vm)
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "Крок ${page + 1} з ${PAGES.size}" },
                    horizontalArrangement = Arrangement.Center,
                ) {
                    PAGES.indices.forEach { i ->
                        Box(Modifier.padding(horizontal = 4.dp).size(if (i == page) 10.dp else 8.dp)
                            .background(if (i == page) Palette.gold else Palette.muted.copy(alpha = .4f), CircleShape))
                    }
                }
            }
        },
        confirmButton = {
            Button({ if (last) vm.finishOnboarding(skipped = false, page = page) else page++ }) {
                Text(if (last) "Почати грати" else "Далі")
            }
        },
        dismissButton = {
            if (page == 0) TextButton({ vm.finishOnboarding(skipped = true, page = page) }) { Text("Пропустити") }
            else TextButton({ page-- }) { Text("Назад") }
        },
    )
}

// ---------- Налаштування гравця ----------

/** Вибір світлої / темної теми: група перемикачів, зручна і для програм читання з екрана. */
@Composable
fun BrightnessChoice(vm: GameViewModel) {
    Column(Modifier.selectableGroup()) {
        Brightness.entries.forEach { b ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected = vm.brightness == b, role = A11yRole.RadioButton) { vm.updateBrightness(b) }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(vm.brightness == b, onClick = null)
                Spacer(Modifier.width(10.dp))
                Text(b.title)
            }
        }
    }
}

@Composable
fun SettingsDialog(vm: GameViewModel) {
    val close = { vm.showSettings = false }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Налаштування", Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SectionTitle("Тема")
                Text("Світла чи темна «Справа №» — лише на твоєму пристрої. Нуарні теми завжди темні.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.muted)
                BrightnessChoice(vm)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(vm.soundOn, role = A11yRole.Switch) { vm.toggleSound() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Звукові сигнали", Modifier.weight(1f))
                    Switch(vm.soundOn, onCheckedChange = null)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                TextButton({ vm.showSettings = false; vm.showOnboarding = true }) { Text("Показати підказки для новачків") }
                TextButton({ vm.showSettings = false; vm.showFeedback = true }) { Text("Написати відгук або ідею") }
            }
        },
        confirmButton = { TextButton(close) { Text("Готово") } },
    )
}

// ---------- Відгук ----------

@Composable
fun FeedbackDialog(vm: GameViewModel) {
    var text by remember { mutableStateOf("") }
    var empty by remember { mutableStateOf(false) }
    val close = { vm.showFeedback = false }
    fun body() = text.trim() + "\n\n— Мафія ${BuildInfo.VERSION_NAME}, ${vm.pf.label}"
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Відгук і ідеї", Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Що сподобалось, що заважає, яку роль чи функцію додати? Напиши — я читаю кожне повідомлення.",
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(text, { text = it.take(1000); empty = false }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    label = { Text("Твій відгук") }, minLines = 4, isError = empty,
                    supportingText = if (empty) ({ Text("Спершу напиши кілька слів.") }) else null)
                Spacer(Modifier.height(10.dp))
                Text("Надіслати через:", style = MaterialTheme.typography.bodySmall, color = Palette.muted)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({
                        if (text.isBlank()) { empty = true; return@OutlinedButton }
                        vm.pf.openUrl("$AUTHOR_TG?text=" + ("Відгук про Мафію:\n" + body()).encodeUrl())
                        vm.pf.track("feedback", mapOf("via" to "telegram")); close()
                    }) { Text("Telegram") }
                    OutlinedButton({
                        if (text.isBlank()) { empty = true; return@OutlinedButton }
                        vm.pf.openUrl("$REPO_URL/issues/new?title=" + text.trim().lineSequence().first().take(60).encodeUrl() +
                            "&body=" + body().encodeUrl())
                        vm.pf.track("feedback", mapOf("via" to "github")); close()
                    }) { Text("GitHub") }
                }
                vm.pf.storeUrl?.let { url ->
                    Spacer(Modifier.height(10.dp))
                    TextButton({ vm.pf.openUrl(url); vm.pf.track("feedback", mapOf("via" to "rate")); close() }) {
                        Text("Оцінити гру в Google Play ⭐")
                    }
                }
            }
        },
        confirmButton = { TextButton(close) { Text("Закрити") } },
    )
}
