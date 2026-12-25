package ua.mafia.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random

/** Стан застосунку і всі дії гравця. Спільний для Android, Mac і вебу. */
class GameViewModel(val pf: Platform, private val scope: CoroutineScope, authHost: String = "") {
    /** Випадковий ідентифікатор цього пристрою. */
    private var deviceId: String = pf.load("id") ?: randomId().also { pf.save("id", it) }
    /** Хто я в кімнаті: у звичайній — id пристрою, у захищеній — id входу. */
    var myId: String = deviceId
        private set

    var name by mutableStateOf(pf.load("name") ?: "")
        private set
    var server by mutableStateOf(pf.load("server")?.takeIf { BuildInfo.DEFAULT_SERVER.isBlank() } ?: BuildInfo.DEFAULT_SERVER)
        private set
    val serverFixed get() = BuildInfo.DEFAULT_SERVER.isNotBlank()

    var joinCode by mutableStateOf(pf.startRoom() ?: "")
    var code by mutableStateOf<String?>(null)
        private set
    var room by mutableStateOf<Room?>(null)
        private set
    var error by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set
    var soundOn by mutableStateOf(pf.load("sound") != "off")
        private set
    /** Годинник для таймерів: оновлюється щосекунди. */
    var clock by mutableStateOf(now())
        private set

    var update by mutableStateOf<UpdateInfo?>(null)
        private set
    var updateProgress by mutableStateOf<Float?>(null)
        private set

    private var poll: Job? = null
    private var lastBeat = 0L
    private var advancedPhase = ""

    private val auth = Auth(pf, authHost)
    /** Публічний ключ входу; порожньо — кімната звичайна, вхід не потрібен. */
    private var key = ""

    private fun repo() = signed(key)
    private fun signed(k: String) = if (k.isEmpty()) Repo(server) else Repo(server) { renew -> auth.token(k, renew) }

    /** Налаштуватись на кімнату: у захищену входимо під id входу. */
    private suspend fun prepare(c: String) {
        key = ""; myId = deviceId
        if (!Repo(server).isSecure(c)) return
        val k = Repo(server).config().key.ifEmpty { throw ServerError("Онови гру, щоб зайти в цю кімнату.") }
        auth.token(k)
        key = k; myId = auth.uid
    }

    fun updateName(v: String) { name = v.take(20); pf.save("name", name.trim().ifEmpty { null }) }
    fun updateServer(v: String) { server = v.trim(); pf.save("server", server.ifEmpty { null }) }
    fun toggleSound() { soundOn = !soundOn; pf.save("sound", if (soundOn) null else "off") }

    /** Світла чи темна безкоштовна тема (лише на цьому пристрої). */
    var brightness by mutableStateOf(Brightness.of(pf.load("brightness")))
        private set
    fun updateBrightness(b: Brightness) {
        brightness = b
        pf.save("brightness", b.key.takeIf { b != Brightness.LIGHT })
        pf.track("brightness", mapOf("mode" to b.key))
    }

    // ---------- Знайомство, відгук, поширення ----------

    /** Короткий туторіал: показується при першому запуску, потім — з меню. */
    var showOnboarding by mutableStateOf(pf.load("onboarded") == null)
    fun finishOnboarding(skipped: Boolean, page: Int) {
        showOnboarding = false
        if (pf.load("onboarded") == null) pf.track("onboarding", mapOf("skipped" to skipped, "page" to page))
        pf.save("onboarded", ONBOARDING_VERSION)
    }

    var showFeedback by mutableStateOf(false)
    var showSettings by mutableStateOf(false)

    /** Розповісти друзям про гру (з головного екрана, без кімнати). */
    fun inviteToApp() {
        val msg = pf.share("Граймо в Мафію онлайн: кожен зі свого телефона, з чатом і таємним чатом мафії 🎭\n$WEB_URL")
        pf.track("share", mapOf("what" to "app"))
        if (msg != null) toast = msg
    }

    /** Поділитися результатом партії. */
    fun shareResult() {
        val r = room ?: return
        val g = r.game
        if (g.state != State.OVER) return
        val lines = Team.entries.mapNotNull { t ->
            val m = g.roles.keys.filter { g.role(it)?.team == t }
            if (m.isEmpty()) null else "${t.title}: " + m.joinToString { "${r.nameOf(it)} (${g.role(it)!!.title})" }
        }
        val mine = g.role(myId)?.let { role -> if (role.team.name == g.winner) "Я був(ла) «${role.title}» і переміг(ла)!" else "Я був(ла) «${role.title}»." } ?: ""
        val text = "🎭 Мафія · ${r.name}\n${Logic.winnerText(g.winner)}\n$mine\n\n" + lines.joinToString("\n") +
            "\n\nЗаходь на реванш: ${WEB_URL}?room=${code ?: ""}"
        val msg = pf.share(text)
        pf.track("share", mapOf("what" to "result"))
        if (msg != null) toast = msg
    }

    /** Правила спілкування: приймаються один раз перед першим входом у кімнату (вимога Google Play до чатів). */
    var termsOk by mutableStateOf(pf.load("terms") == TERMS_VERSION)
        private set
    /** Дія, що чекає згоди з правилами (створити кімнату / увійти). */
    var termsPending by mutableStateOf<(() -> Unit)?>(null)
        private set
    fun acceptTerms() {
        termsOk = true; pf.save("terms", TERMS_VERSION)
        val next = termsPending; termsPending = null; next?.invoke()
    }
    fun declineTerms() { termsPending = null }
    private fun needTerms(next: () -> Unit): Boolean {
        if (termsOk) return false
        termsPending = next; return true
    }

    /** Гравці, чиї повідомлення я приховав (лише на моєму пристрої). */
    var muted by mutableStateOf(pf.load("muted")?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet())
        private set
    fun toggleMute(id: String) {
        muted = if (id in muted) muted - id else muted + id
        pf.save("muted", muted.joinToString(",").ifEmpty { null })
    }
    private fun sound(s: Sound) { if (soundOn) runCatching { pf.sound(s) } }

    // ---------- Оновлення ----------

    private fun checkUpdate() {
        if (pf.updateKey == null) return
        scope.launch { runCatching { UpdateCheck.check(pf) }.getOrNull()?.let { update = it } }
    }

    fun dismissUpdate() { update = null }

    fun installUpdate() {
        val info = update ?: return
        if (updateProgress != null) return
        scope.launch {
            updateProgress = 0f
            val msg = runCatching { pf.install(info) { updateProgress = it } }
                .getOrElse { "Не вдалося оновитись: ${it.message}" }
            updateProgress = null
            if (msg != null) toast = msg
        }
    }

    // ---------- Кімнати ----------

    private fun checkInput(): Boolean {
        if (name.isBlank()) { error = "Спершу введи своє ім'я."; return false }
        if (Repo.normalizeServer(server).isBlank()) { error = "Не вказано адресу сервера (Firebase)."; return false }
        return true
    }

    private fun launchBusy(quiet: Boolean = false, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { block() } catch (e: Throwable) {
                if (!quiet) error = (e as? ServerError)?.message ?: "Немає зв'язку з сервером. Перевір інтернет."
            } finally { busy = false }
        }
    }

    private fun me(t: Long = now()) = Player(name = name.trim(), joined = t, seen = t)

    fun create() {
        if (!checkInput()) return
        if (needTerms(::create)) return
        launchBusy {
            val r = Repo(server)
            var c: String
            do { c = Random.nextInt(10000, 100000).toString() } while (r.exists(c))
            // Захист вмикається на сервері (config/protect). Не вдалося увійти — створюємо звичайну кімнату, гра важливіша
            val cfg = runCatching { r.config() }.getOrDefault(Config())
            val secure = cfg.protect && cfg.key.isNotEmpty() && runCatching { auth.token(cfg.key) }.isSuccess
            key = if (secure) cfg.key else ""
            myId = if (secure) auth.uid else deviceId
            val t = now()
            repo().putRoom(c, Room(
                name = RoomNames.random(), host = myId, created = t,
                players = mapOf(myId to me(t)),
                settings = Settings(narratorId = myId, theme = Look.random(ownsThemes).key),
                chat = mapOf(msgKey(t) to Msg(text = "Кімнату створено. Поділись кодом $c з друзями.", t = t, ch = Channel.SYS)),
                secure = secure,
            ))
            pf.track("room_create")
            enter(c)
        }
    }

    fun join(input: String = joinCode) {
        val c = input.filter { it.isDigit() }
        if (c.length != 5) { error = "Код кімнати — 5 цифр."; return }
        if (!checkInput()) return
        if (needTerms { join(c) }) return
        launchBusy {
            prepare(c)
            val r = repo()
            // У захищену кімнату не зазирнеш, доки не станеш її гравцем: спершу заходимо, потім перевіряємо місце
            var entered = false
            val rm = (try { r.getRoom(c) } catch (e: Denied) {
                if (key.isEmpty()) throw e
                r.patch(c, mapOf("players/$myId" to enc(Player.serializer(), me())))
                entered = true
                r.getRoom(c)?.let { it.copy(players = it.players - myId) }
            }) ?: run { error = "Кімнату $c не знайдено."; return@launchBusy }
            if (myId !in rm.players) {
                if (rm.players.size >= MAX_PLAYERS + 1) {
                    if (entered) r.patch(c, mapOf("players/$myId" to null))
                    error = "Кімната повна."; return@launchBusy
                }
                val t = now()
                val add = if (entered) emptyMap() else mapOf("players/$myId" to enc(Player.serializer(), me(t)))
                r.patch(c, add + mapOf(
                    "chat/${msgKey(t)}" to enc(Msg.serializer(), Msg(text = "${name.trim()} заходить у кімнату" +
                        (if (rm.game.inGame) " (дивитиметься гру до наступної партії)." else "."), t = t, ch = Channel.SYS)),
                ))
            } else if (rm.players[myId]?.name != name.trim()) {
                r.patch(c, mapOf("players/$myId/name" to JsonPrimitive(name.trim())))
            }
            pf.track("room_join", mapOf("rejoin" to (myId in rm.players), "players" to rm.players.size))
            enter(c)
        }
    }

    private suspend fun enter(c: String) {
        code = c
        joinCode = c
        pf.save("room", c)
        room = repo().getRoom(c)
        startPolling()
    }

    private fun exit(msg: String? = null) {
        poll?.cancel(); poll = null
        code = null; room = null
        key = ""; myId = deviceId
        pf.save("room", null)
        advancedPhase = ""
        if (msg != null) toast = msg
    }

    fun leave() {
        val c = code ?: return
        val r = room
        val myId = myId
        val repo = repo()
        exit()
        if (r == null) return
        pf.track("room_leave", mapOf("stage" to if (r.game.inGame) "game" else "lobby", "players" to r.players.size))
        scope.launch {
            runCatching {
                val others = r.players.keys - myId
                if (others.isEmpty()) { closeAsLast(repo, c, r, myId); return@launch }
                val p = mutableMapOf<String, JsonElement?>("players/$myId" to null)
                if (r.host == myId) p["host"] = JsonPrimitive(others.minBy { r.players[it]!!.joined })
                if (canWriteGame(r, myId) && r.game.inGame && r.game.alive(myId)) p["game"] = enc(Game.serializer(), Logic.left(r, myId))
                val t = now()
                p["chat/${msgKey(t)}"] = enc(Msg.serializer(), Msg(text = "${r.nameOf(myId)} виходить з кімнати.", t = t, ch = Channel.SYS))
                repo.patch(c, p)
            }
        }
    }

    /** Останній гравець зачиняє кімнату. Захищену може видалити лише власник, тож спершу стаємо ним. */
    private suspend fun closeAsLast(repo: Repo, c: String, r: Room, id: String) {
        if (r.secure && r.host != id) repo.patch(c, mapOf("host" to JsonPrimitive(id)))
        repo.deleteRoom(c)
    }

    /** У захищеній кімнаті хід гри пише лише власник або ведучий; за решту, хто вийшов, це зробить пристрій власника. */
    private fun canWriteGame(r: Room, id: String) = !r.secure || r.host == id || r.settings.human && r.narrator == id

    fun closeRoom() {
        val c = code ?: return
        if (room?.host != myId) return
        val repo = repo()
        exit()
        scope.launch { runCatching { repo.deleteRoom(c) } }
    }

    // ---------- Видалення моїх даних ----------

    /** Показати вікно підтвердження «Видалити мої дані». */
    var confirmDelete by mutableStateOf(false)

    /**
     * Видалити все, що застосунок зберігає про гравця:
     * на сервері — себе з поточної (або останньої) кімнати разом з усіма своїми повідомленнями чату
     * (якщо в кімнаті нікого більше немає — усю кімнату); на пристрої — ім'я, ідентифікатор,
     * останню кімнату, згоду з правилами, приховані чати й налаштування звуку.
     * Відкриті теми (покупка чи промокод) лишаються, щоб не втратити оплачене.
     */
    fun deleteMyData() {
        confirmDelete = false
        if (busy) return
        val c = code ?: pf.load("room")
        exit()
        launchBusy {
            if (c != null) {
                prepare(c)
                val id = myId
                val repo = repo()
                // Не пускають — нас у цій захищеній кімнаті вже немає
                val r = try { repo.getRoom(c) } catch (e: Denied) { if (key.isEmpty()) throw e else null }
                if (r != null) {
                    val others = r.players.keys - id
                    if (others.isEmpty()) closeAsLast(repo, c, r, id)
                    else {
                        val p = mutableMapOf<String, JsonElement?>("players/$id" to null)
                        r.chat.filterValues { it.from == id }.keys.forEach { p["chat/$it"] = null }
                        if (r.host == id) p["host"] = JsonPrimitive(others.minBy { r.players[it]!!.joined })
                        if (canWriteGame(r, id) && r.game.inGame && r.game.alive(id)) p["game"] = enc(Game.serializer(), Logic.left(r, id))
                        val t = now()
                        p["chat/${msgKey(t)}"] = enc(Msg.serializer(), Msg(text = "Гравець вийшов і видалив свої дані.", t = t, ch = Channel.SYS))
                        repo.patch(c, p)
                    }
                }
            }
            if (auth.uid.isNotEmpty()) auth.delete(Repo(server).config().key)
            key = ""
            for (k in listOf("name", "room", "terms", "muted", "sound", "brightness")) pf.save(k, null)
            deviceId = randomId().also { pf.save("id", it) }
            myId = deviceId
            name = ""
            soundOn = true
            brightness = Brightness.LIGHT
            termsOk = false
            muted = emptySet()
            joinCode = ""
            toast = "Твої дані видалено з сервера й пристрою."
        }
    }

    fun share() {
        val c = code ?: return
        val r = room ?: return
        val msg = pf.share("Заходь грати в Мафію! Кімната «${r.name}», код $c\n${WEB_URL}?room=$c")
        pf.track("share", mapOf("what" to "room"))
        if (msg != null) toast = msg
    }

    // ---------- Синхронізація ----------

    /** Застосунок на екрані. Згорнуту гру через хвилину від'єднуємо, щоб вона не витрачала трафік. */
    private var visible = true
    private var hiding: Job? = null
    private var hiddenAt = 0L

    /** Платформа повідомляє, що гру згорнули або знову відкрили. */
    fun setVisible(on: Boolean) {
        if (on == visible) return
        visible = on
        hiding?.cancel(); hiding = null
        if (on) {
            // Після паузи з'єднання могло тихо померти (телефон «заморожує» згорнуті застосунки) — беремо нове
            if (code != null && (poll == null || now() - hiddenAt > 10_000)) startPolling()
            return
        }
        hiddenAt = now()
        hiding = scope.launch {
            delay(HIDE_MS)
            poll?.cancel(); poll = null
        }
    }

    /** Коли востаннє щось надійшло із сервера: на старих даних гру не рухаємо. */
    private var lastAlive = 0L

    private fun startPolling() {
        poll?.cancel()
        val c = code ?: return
        poll = scope.launch {
            launch {
                while (isActive) {
                    val r = room
                    if (r != null && now() - lastAlive < ALIVE_MS) try {
                        beat(c, r)
                        tick(c, r)
                    } catch (e: Throwable) {
                        if (e is kotlinx.coroutines.CancellationException && !isActive) throw e
                    }
                    delay(1000)
                }
            }
            var fails = 0
            while (isActive) {
                var got = false
                try {
                    repo().watch(c, { got = true; lastAlive = now() }) { show(it) }
                } catch (e: Throwable) {
                    if (e is kotlinx.coroutines.CancellationException && !isActive) throw e
                }
                fails = if (got) 0 else fails + 1
                // Потік не працює (мережа його не пропускає або всі з'єднання зайняті) — тимчасово питаємо по-старому
                val until = now() + if (fails >= 2) 60_000 else 0
                do {
                    try {
                        val r = repo().getRoom(c)
                        lastAlive = now()
                        show(r)
                    } catch (e: Throwable) {
                        if (e is kotlinx.coroutines.CancellationException && !isActive) throw e
                        // Захищену кімнату бачать лише її гравці: не пускають — отже, нас прибрали
                        if (e is Denied && key.isNotEmpty()) { exit("Тебе прибрали з кімнати."); return@launch }
                        offline = true
                    }
                    delay(if (offline) 3000 else 1500)
                } while (isActive && now() < until)
            }
        }
    }

    /** Новий стан кімнати із сервера. */
    private fun show(r: Room?) {
        offline = false
        if (r == null) { exit("Кімнату закрито."); return }
        if (myId !in r.players) { exit("Тебе прибрали з кімнати."); return }
        onRoom(r)
    }

    private fun onRoom(r: Room) {
        val old = room
        room = r
        // Платна тема діє, поки в кімнаті її власник. Якщо кімнату передали тому, у кого тем немає, — назад на «Справу».
        if (r.host == myId && Look.of(r.settings.theme).paid && !ownsThemes) {
            val s = r.settings.copy(theme = Look.CASE.key)
            act(mapOf("settings" to enc(Settings.serializer(), s))) { it.copy(settings = s) }
        }
        // Так само з розширеними ролями: без покупки в нового власника вони вимикаються (лише між партіями).
        if (r.host == myId && !r.game.inGame && Logic.usesPaidRoles(r.settings) && !ownsRoles) {
            val s = r.settings.copy(lawyer = false, sergeant = false, immortal = false, kamikaze = false, witness = false, werewolf = false)
            act(mapOf("settings" to enc(Settings.serializer(), s))) { it.copy(settings = s) }
        }
        if (old == null) return
        val a = old.game
        val b = r.game
        if (a.phase != b.phase) when (b.state) {
            State.NIGHT -> sound(Sound.NIGHT)
            State.DAY -> sound(if (b.dead.size > a.dead.size) Sound.DEATH else Sound.DAY)
            State.VOTE, State.REVOTE -> sound(Sound.VOTE)
            State.DEFENSE -> sound(Sound.TURN)
            State.OVER -> {
                sound(Sound.WIN)
                pf.track("game_finish", mapOf("players" to r.players.size, "winner" to b.winner))
            }
        } else if (b.dead.size > a.dead.size) sound(Sound.DEATH)
    }

    private suspend fun beat(c: String, r: Room) {
        val t = now()
        if (t - lastBeat < BEAT_MS) return
        lastBeat = t - BEAT_MS + 3000      // не вийшло — спробуємо ще раз за 3 с
        repo().patch(c, mapOf("players/$myId/seen" to JsonPrimitive(t)))
        lastBeat = t
    }

    /** Хто зараз «крутить» гру: власник кімнати, а якщо він зник — найдавніший гравець на зв'язку. */
    private fun driver(r: Room, t: Long): String? {
        fun fresh(id: String) = (r.players[id]?.let { t - it.seen < 25_000 } ?: false) || id == myId
        if (r.host in r.players && fresh(r.host)) return r.host
        return r.players.entries.filter { fresh(it.key) }.minByOrNull { it.value.joined }?.key
    }

    private suspend fun tick(c: String, r: Room) {
        val t = now()
        if (!r.game.inGame) advancedPhase = ""
        if (driver(r, t) != myId) return
        if (r.host != myId) repo().patch(c, mapOf("host" to JsonPrimitive(myId)))
        // У захищеній кімнаті гравець не може сам записати, що покинув гру, — це робимо ми
        if (r.secure && r.game.inGame) {
            val gone = r.game.aliveIds.filter { it !in r.players }
            if (gone.isNotEmpty()) {
                writeGame(c, gone.fold(r) { x, id -> x.copy(game = Logic.left(x, id)) }.game)
                return
            }
        }
        if (Logic.shouldAdvance(r, t) && advancedPhase != r.game.phase) {
            // Перед зміною фази беремо найсвіжішу кімнату, щоб не загубити чийсь хід останньої миті
            val fresh = repo().getRoom(c) ?: return
            if (fresh.game.phase != r.game.phase || !Logic.shouldAdvance(fresh, t)) return
            advancedPhase = fresh.game.phase
            try { writeGame(c, Logic.advance(fresh, t)) } catch (e: Throwable) { advancedPhase = ""; throw e }
        }
    }

    private suspend fun writeGame(c: String, g: Game, extra: Map<String, JsonElement?> = emptyMap()) {
        val t = now()
        val p = mutableMapOf<String, JsonElement?>("game" to enc(Game.serializer(), g))
        if (g.news.isNotBlank() && g.news != room?.game?.news) {
            p["chat/${msgKey(t)}"] = enc(Msg.serializer(), Msg(text = g.news, t = t, ch = Channel.SYS))
        }
        p.putAll(extra)
        repo().patch(c, p)
        room = room?.copy(game = g)
    }

    /** Записати зміну й одразу показати її в себе. */
    private fun act(changes: Map<String, JsonElement?>, local: (Room) -> Room) {
        val c = code ?: return
        val repo = repo()
        room = room?.let(local)
        scope.launch {
            runCatching { repo.patch(c, changes) }.onFailure { error = "Не вдалося надіслати. Перевір інтернет." }
        }
    }

    // ---------- Дії гравця ----------

    fun nightAct(target: String, target2: String = "") {
        val g = room?.game ?: return
        if (g.state != State.NIGHT || !g.alive(myId)) return
        val a = Action(g.phase, target, target2)
        act(mapOf("game/night/$myId" to enc(Action.serializer(), a))) { it.copy(game = it.game.copy(night = it.game.night + (myId to a))) }
    }

    fun vote(target: String) {
        val g = room?.game ?: return
        if (g.state != State.VOTE && g.state != State.REVOTE || !g.alive(myId)) return
        val a = Action(g.phase, target)
        act(mapOf("game/votes/$myId" to enc(Action.serializer(), a))) { it.copy(game = it.game.copy(votes = it.game.votes + (myId to a))) }
    }

    fun ready() {
        val g = room?.game ?: return
        act(mapOf("game/ready/$myId" to JsonPrimitive(g.phase))) { it.copy(game = it.game.copy(ready = it.game.ready + (myId to g.phase))) }
    }

    fun send(text: String, ch: String) {
        val tx = text.trim().take(500)
        if (tx.isEmpty()) return
        val t = now()
        val m = Msg(from = myId, name = name.trim(), text = tx, t = t, ch = ch)
        val k = msgKey(t)
        act(mapOf("chat/$k" to enc(Msg.serializer(), m))) { it.copy(chat = it.chat + (k to m)) }
    }

    // ---------- Власник кімнати / ведучий ----------

    val isHost get() = room?.host == myId
    val isNarrator get() = room?.let { it.settings.human && it.narrator == myId } ?: false

    /** Товари, відкриті промокодом за донат (Mac і веб). */
    var codeOwned by mutableStateOf(PRODUCTS.filter { pf.load(codeKey(it)) != null }.toSet())
        private set
    /** Показати вікно з умовою й полем для промокоду (Mac і веб): який товар пропонуємо. */
    var offer by mutableStateOf<String?>(null)

    /** Товар куплено (Android) або відкрито промокодом (Mac і веб). */
    fun owns(product: String) = pf.store?.state?.value?.owns(product) == true || product in codeOwned

    /** Платні теми відкрито — інакше лише безкоштовні. */
    val ownsThemes get() = owns(THEMES_PRODUCT)

    /** Розширені ролі відкрито. */
    val ownsRoles get() = owns(ROLES_PRODUCT)

    /** Активувати промокод за донат. Повертає null — успіх, інакше — текст помилки. */
    suspend fun redeemCode(raw: String): String? {
        val c = raw.uppercase().filter { it.isLetterOrDigit() }
        if (c.length != PROMO_LEN) return "Код має складатися з $PROMO_LEN літер і цифр."
        val res = runCatching { Repo(server).redeem(c, deviceId) }.getOrElse { return "Не вдалося перевірити код. Перевір інтернет." }
        res.error?.let { return it }
        res.products.forEach { pf.save(codeKey(it), c) }
        codeOwned = codeOwned + res.products
        offer = null
        toast = when (res.products) {
            setOf(ROLES_PRODUCT) -> "Розширені ролі відкрито. Дякую за підтримку!"
            setOf(THEMES_PRODUCT) -> "Нуарні теми відкрито. Дякую за підтримку!"
            else -> "Нуарні теми й розширені ролі відкрито. Дякую за підтримку!"
        }
        return null
    }

    fun setSettings(s: Settings) {
        if (!isHost || room?.game?.inGame == true) return
        val cur = room?.settings
        if (s.theme != cur?.theme && Look.of(s.theme).paid && !ownsThemes) return
        val newPaid = Logic.roleList(s, 0).filter { it.paid } - Logic.roleList(cur ?: Settings(), 0).toSet()
        if (newPaid.isNotEmpty() && !ownsRoles) { locked(ROLES_PRODUCT); return }
        act(mapOf("settings" to enc(Settings.serializer(), s))) { it.copy(settings = s) }
    }

    /** Натиснули на платну тему без покупки. */
    fun lockedTheme() = locked(THEMES_PRODUCT)

    /** Натиснули на платний товар без покупки: Google Play на Android, умова з промокодом на Mac і у вебі. */
    fun locked(product: String) {
        val st = pf.store
        if (st == null) { offer = product; return }
        toast = when {
            !st.state.value.ready -> "Google Play ще підключається. Спробуй за кілька секунд."
            else -> st.buy(product)
        }
    }

    fun kick(id: String) {
        val r = room ?: return
        if (!isHost || id == myId || r.game.inGame) return
        act(mapOf("players/$id" to null)) { it.copy(players = it.players - id) }
    }

    fun start() {
        val r = room ?: return
        val c = code ?: return
        if (!isHost) return
        Logic.startError(r)?.let { error = it; return }
        launchBusy {
            val t = now()
            // Фіксуємо ролі, якими реально граємо, і чистимо чат перед партією
            val s = Logic.effective(r)
            val g = Logic.start(r.copy(settings = s), t)
            repo().patch(c, mapOf("settings" to enc(Settings.serializer(), s), "chat" to null))
            room = r.copy(settings = s, chat = emptyMap())
            writeGame(c, g)
            pf.track("game_start", mapOf("players" to r.players.size, "narrator" to if (s.human) "human" else "bot"))
        }
    }

    /** Ведучий-людина: наступна фаза. */
    fun next() {
        val r = room ?: return
        val c = code ?: return
        if (!isNarrator || !r.game.inGame) return
        launchBusy {
            advancedPhase = r.game.phase
            writeGame(c, Logic.advance(r, now()))
        }
    }

    fun toggleDead(id: String) {
        val r = room ?: return
        val c = code ?: return
        if (!isNarrator || !r.game.inGame) return
        launchBusy { writeGame(c, Logic.toggleDead(r, id)) }
    }

    fun newGame() {
        val c = code ?: return
        if (!isHost) return
        launchBusy { writeGame(c, Game(news = "Нова партія! Власник кімнати налаштовує ролі.")) }
    }

    // Стоїть останнім: вхід за посиланням стартує одразу, і всі поля вище вже мають бути готові
    init {
        scope.launch { while (isActive) { clock = now(); delay(1000) } }
        // Повернення в незакінчену гру після перезапуску
        val last = pf.load("room")
        val link = pf.startRoom()
        if (link != null && name.isNotBlank()) join(link)
        else if (last != null) launchBusy(quiet = true) {
            prepare(last)
            // Не пускають — нас у цій захищеній кімнаті вже немає
            val r = try { repo().getRoom(last) } catch (e: Denied) { if (key.isEmpty()) throw e else null }
            if (r != null && myId in r.players) enter(last) else pf.save("room", null)
        }
        checkUpdate()
    }

    companion object {
        /** Як часто повідомляємо «я на зв'язку». Гравця вважають зниклим після 25 с, тож запас є. */
        private const val BEAT_MS = 10_000L
        /** Скільки тримаємо з'єднання після згортання гри. */
        private const val HIDE_MS = 60_000L
        private const val ALIVE_MS = 40_000L
        private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
        fun randomId() = (1..12).map { ALPHABET.random() }.joinToString("")
        private fun msgKey(t: Long) = t.toString().padStart(14, '0') + "_" + (1..4).map { ALPHABET.random() }.joinToString("")
        private fun <T> enc(s: kotlinx.serialization.KSerializer<T>, v: T): JsonElement = json.encodeToJsonElement(s, v)
    }
}

// ---------- Хто що бачить ----------

/** Чи бачить [viewer] роль гравця [target]. */
fun Room.canSeeRole(viewer: String, target: String): Boolean {
    val g = game
    if (g.state == State.OVER) return true
    if (!g.inGame) return false
    if (viewer == target) return true
    if (settings.human && viewer == narrator) return true
    val vr = g.role(viewer) ?: return target in g.dead && settings.openRoles   // глядач знає не більше за місто
    if (!g.alive(viewer)) return true                // загиблі дивляться гру з усіма ролями
    if (vr.isMafia && g.role(target)?.isMafia == true) return true
    if (target in g.dead && settings.openRoles) return true
    return false
}

/** Чи бачить гравець усе (ведучий або загиблий; глядач — ні, бо міг би підказувати живим). */
fun Room.omniscient(viewer: String): Boolean {
    val g = game
    if (!g.inGame) return false
    return (settings.human && viewer == narrator) || (g.role(viewer) != null && !g.alive(viewer))
}

fun Room.readable(viewer: String): List<String> {
    val g = game
    if (!g.inGame) return listOf(Channel.ALL)
    return buildList {
        add(Channel.ALL)
        if (omniscient(viewer) || g.role(viewer)?.isMafia == true) add(Channel.MAFIA)
        if (omniscient(viewer)) add(Channel.DEAD)
    }
}

/** Канал, у який гравець може писати, або причина, чому не може. */
fun Room.writable(viewer: String, ch: String): String? {
    val g = game
    if (!g.inGame) return if (ch == Channel.ALL) null else "Цей чат лише для гри."
    val narr = settings.human && viewer == narrator
    if (narr) return if (ch == Channel.ALL) null else "Ведучий пише в загальний чат."
    val role = g.role(viewer)
    if (role == null) return "Ти глядач — писатимеш після цієї партії."
    if (!g.alive(viewer)) return if (ch == Channel.DEAD) null else "Ти вибув(ла) — пиши в чат вибулих."
    return when (ch) {
        Channel.MAFIA -> if (role.isMafia) null else "Цей чат лише для мафії."
        Channel.DEAD -> "Чат вибулих."
        else -> when (g.state) {
            State.NIGHT -> "Ніч: місто спить, загальний чат мовчить."
            State.DEFENSE -> if (viewer in g.nominees) null else "Зараз слово мають лише ${g.nominees.keys.joinToString { nameOf(it) }}."
            else -> null
        }
    }
}

/** Де зберігається промокод товару; для тем — старий ключ, щоб не загубити вже відкрите. */
private fun codeKey(product: String) = if (product == THEMES_PRODUCT) "themes_code" else "code_$product"
const val PROMO_LEN = 10
