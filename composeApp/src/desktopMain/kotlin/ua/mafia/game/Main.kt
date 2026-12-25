package ua.mafia.game

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import java.util.prefs.Preferences

/** Mac: налаштування в системних Preferences, запрошення — у буфер обміну, оновлення — через браузер. */
class DesktopPlatform : Platform {
    private val prefs = Preferences.userRoot().node("ua/mafia/game")

    override val updateKey = "dmg"
    override val updateLabel = "Завантажити"
    override val label = "Mac (${System.getProperty("os.version")})"

    override fun load(key: String): String? = prefs.get(key, null)
    override fun save(key: String, value: String?) {
        if (value == null) prefs.remove(key) else prefs.put(key, value)
        runCatching { prefs.flush() }
    }

    override fun share(text: String): String {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        return "Запрошення скопійовано. Встав його в чат друзям (⌘V)."
    }

    override fun sound(s: Sound) {
        Thread { runCatching { play(s.notes) } }.apply { isDaemon = true }.start()
    }

    private fun play(notes: List<Pair<Int, Int>>) {
        val rate = 44100f
        val fmt = javax.sound.sampled.AudioFormat(rate, 16, 1, true, false)
        val line = javax.sound.sampled.AudioSystem.getSourceDataLine(fmt)
        line.open(fmt); line.start()
        for ((hz, ms) in notes) {
            val n = (rate * ms / 1000).toInt()
            val buf = ByteArray(n * 2)
            for (i in 0 until n) {
                val env = minOf(1f, i / 300f, (n - i) / 600f)
                val v = if (hz == 0) 0.0 else Math.sin(2 * Math.PI * hz * i / rate) * 0.25 * env
                val x = (v * Short.MAX_VALUE).toInt()
                buf[2 * i] = x.toByte(); buf[2 * i + 1] = (x shr 8).toByte()
            }
            line.write(buf, 0, buf.size)
        }
        line.drain(); line.close()
    }

    override fun openUrl(url: String) { runCatching { Desktop.getDesktop().browse(URI(url)) } }

    override suspend fun install(info: UpdateInfo, progress: (Float) -> Unit): String? = withContext(Dispatchers.IO) {
        progress(1f)
        runCatching { Desktop.getDesktop().browse(URI(info.url)) }
            .fold({ "Завантажується нова версія. Відкрий файл і перетягни «Мафію» у «Програми», замінивши стару." },
                { "Не вдалося відкрити браузер. Завантаж вручну: ${info.url}" })
    }
}

fun main() = application {
    val pf = remember { DesktopPlatform() }
    val vm = remember { GameViewModel(pf, CoroutineScope(SupervisorJob() + Dispatchers.Main)) }
    val state = rememberWindowState(
        size = DpSize(1280.dp, 820.dp),
        placement = if (pf.load("fullscreen") == "on") WindowPlacement.Fullscreen else WindowPlacement.Floating,
    )
    fun setFull(on: Boolean) {
        state.placement = if (on) WindowPlacement.Fullscreen else WindowPlacement.Floating
        pf.save("fullscreen", if (on) "on" else null)
    }
    LaunchedEffect(state.isMinimized) { vm.setVisible(!state.isMinimized) }
    val full = state.placement == WindowPlacement.Fullscreen
    Window(
        onCloseRequest = ::exitApplication,
        title = "Мафія",
        icon = painterResource("icon.png"),
        state = state,
        onPreviewKeyEvent = { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape && full) { setFull(false); true } else false
        },
    ) {
        MenuBar {
            Menu("Вигляд") {
                Item(if (full) "Вийти з повного екрана" else "На весь екран", shortcut = KeyShortcut(Key.F, meta = true)) { setFull(!full) }
            }
            Menu("Гра") {
                Item(if (vm.soundOn) "Вимкнути звук" else "Увімкнути звук", shortcut = KeyShortcut(Key.M, meta = true)) { vm.toggleSound() }
            }
        }
        MafiaApp(vm)
    }
}
