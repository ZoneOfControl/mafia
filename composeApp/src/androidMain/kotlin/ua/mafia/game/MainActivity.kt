package ua.mafia.game

import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import android.widget.Toast
import kotlin.math.PI
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    private val game: AndroidGame by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        intent?.data?.getQueryParameter("room")?.let { game.vm.joinCode = it }
        setContent { MafiaApp(game.vm) }
    }

    override fun onStart() { super.onStart(); game.vm.setVisible(true) }
    override fun onStop() { game.vm.setVisible(false); super.onStop() }

    override fun onResume() {
        super.onResume()
        game.store.activity = java.lang.ref.WeakReference(this)
        game.store.refresh()
    }
}

/** Тримає [GameViewModel] живим при поворотах екрана. */
class AndroidGame(app: Application) : AndroidViewModel(app) {
    private val platform = AndroidPlatform(app)
    val store get() = platform.playStore
    val vm = GameViewModel(platform, viewModelScope)
}

class AndroidPlatform(private val app: Application) : Platform {
    private val prefs = app.getSharedPreferences("mafia", Context.MODE_PRIVATE)
    val playStore = PlayStore(app, prefs)
    override val store: Store = playStore
    // Оновлення не встановлюються самі: застосунок лише відкриває посилання на новий APK у браузері.
    // Так йому не потрібен дозвіл на встановлення інших застосунків, на який реагує Play Protect.
    // У збірці для Google Play (-Pplay=true) перевірки немає зовсім: там оновлює сам Play.
    override val updateKey = if (BuildInfo.PLAY) null else "apk"
    override val updateLabel = "Завантажити"
    override val label = "Android ${android.os.Build.VERSION.RELEASE}"
    override val storeUrl = "https://play.google.com/store/apps/details?id=${app.packageName}"

    override fun load(key: String): String? = prefs.getString(key, null)
    override fun save(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    /** Firebase Analytics — лише якщо збірку зроблено з google-services.json. */
    private val analytics: FirebaseAnalytics? by lazy {
        if (!BuildInfo.FIREBASE) return@lazy null
        runCatching { if (FirebaseApp.getApps(app).isEmpty()) null else FirebaseAnalytics.getInstance(app) }.getOrNull()
    }

    override fun track(event: String, params: Map<String, Any>) {
        val a = analytics ?: return
        val b = Bundle()
        params.forEach { (k, v) ->
            when (v) {
                is Int -> b.putLong(k, v.toLong())
                is Long -> b.putLong(k, v)
                is Boolean -> b.putLong(k, if (v) 1L else 0L)
                else -> b.putString(k, v.toString().take(100))
            }
        }
        runCatching { a.logEvent(event, b) }
    }

    override fun share(text: String): String? {
        open(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
        }, "Запросити"))
        return null
    }

    override fun sound(s: Sound) {
        Thread {
            runCatching {
                val rate = 44100
                val pcm = synth(s.notes, rate)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(s.notes.sumOf { it.second }.toLong() + 200)
                track.release()
            }
        }.apply { isDaemon = true }.start()
    }

    override suspend fun install(info: UpdateInfo, progress: (Float) -> Unit): String {
        openUrl(info.url)
        // APK більше не публікується: version.json веде в особисті автора по запрошення в бета-тест Google Play.
        if ("t.me/" in info.url) return "Напиши свій Gmail — отримаєш запрошення в бета-тест у Google Play. Потім онови гру з Play Маркету — видаляти цю версію не треба."
        return "Завантажується нова версія. Відкрий завантажений файл і встанови його поверх старої."
    }

    override fun openUrl(url: String) {
        open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    /** Відкрити інший застосунок. Якщо відкривати нема чим (немає браузера), кажемо про це, а не падаємо. */
    private fun open(intent: Intent) {
        runCatching { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toast.makeText(app, "На пристрої немає застосунку, який це відкриє.", Toast.LENGTH_LONG).show() }
    }
}

/** Простий синтезатор коротких сигналів. */
fun synth(notes: List<Pair<Int, Int>>, rate: Int): ShortArray {
    val out = ArrayList<Short>()
    for ((hz, ms) in notes) {
        val n = rate * ms / 1000
        for (i in 0 until n) {
            val env = minOf(1f, i / 300f, (n - i) / 600f)
            val v = if (hz == 0) 0.0 else sin(2 * PI * hz * i / rate) * 0.25 * env
            out += (v * Short.MAX_VALUE).toInt().toShort()
        }
    }
    return out.toShortArray()
}
