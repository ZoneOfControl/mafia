package ua.mafia.game

import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import kotlinx.browser.localStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private fun urlRoom(): String? = js("new URLSearchParams(window.location.search).get('room')")

/** ?p=2 — окремий «гравець» у цій вкладці (щоб перевіряльники Play могли грати кількома вкладками). */
private fun urlSeat(): String? = js("(function(){ try { var p = new URLSearchParams(window.location.search).get('p'); if (p) sessionStorage.setItem('mafia.seat', p); return sessionStorage.getItem('mafia.seat'); } catch (e) { return null; } })()")

private fun pageHidden(): Boolean = js("document.visibilityState === 'hidden'")

private fun clearUrl(): Unit = js("{ try { history.replaceState(null, '', window.location.pathname); } catch (e) {} }")

/** true — відкрилось системне «Поділитися», false — текст скопійовано. */
private fun jsShare(text: String): Boolean = js("""{
    if (navigator.share) { navigator.share({ text: text }).catch(function () {}); return true; }
    try { navigator.clipboard.writeText(text); } catch (e) {}
    return false;
}""")

private fun jsOpen(url: String): Unit = js("{ window.open(url, '_blank', 'noopener'); }")

private fun jsBeep(notes: String): Unit = js("""{
    try {
        var C = window.__mafiaAudio || (window.__mafiaAudio = new (window.AudioContext || window.webkitAudioContext)());
        if (C.state === 'suspended') C.resume();
        var t = C.currentTime + 0.02;
        notes.split(',').forEach(function (p) {
            var x = p.split(':'); var f = +x[0]; var d = +x[1] / 1000;
            if (f > 0) {
                var o = C.createOscillator(), g = C.createGain();
                o.frequency.value = f;
                g.gain.setValueAtTime(0.0001, t);
                g.gain.exponentialRampToValueAtTime(0.18, t + 0.015);
                g.gain.exponentialRampToValueAtTime(0.0001, t + d);
                o.connect(g); g.connect(C.destination);
                o.start(t); o.stop(t + d + 0.02);
            }
            t += d;
        });
    } catch (e) {}
}""")

/** Браузер (зокрема iPhone): налаштування в localStorage, оновлення не потрібні. */
class WebPlatform : Platform {
    private val room = urlRoom()?.filter { it.isDigit() }?.take(5)?.takeIf { it.length == 5 }

    private val prefix = urlSeat()?.filter { it.isLetterOrDigit() }?.take(4)?.takeIf { it.isNotEmpty() }
        ?.let { "mafia.s$it." } ?: "mafia."

    init { if (room != null) clearUrl() }

    override val updateKey: String? = null
    override val isWeb = true
    override val label = "веб"

    override fun load(key: String): String? = localStorage.getItem("$prefix$key")
    override fun save(key: String, value: String?) {
        if (value == null) localStorage.removeItem("$prefix$key") else localStorage.setItem("$prefix$key", value)
    }

    override fun share(text: String): String? =
        if (jsShare(text)) null else "Запрошення скопійовано. Встав його в чат друзям."

    override fun sound(s: Sound) = jsBeep(s.notes.joinToString(",") { "${it.first}:${it.second}" })

    override fun startRoom(): String? = room

    override fun openUrl(url: String) = jsOpen(url)
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val pf = WebPlatform()
    val vm = GameViewModel(pf, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    ComposeViewport(document.body!!) { remember { vm }; MafiaApp(vm) }
    document.addEventListener("visibilitychange", { _ -> vm.setVisible(!pageHidden()) })
    document.getElementById("loading")?.remove()
}
