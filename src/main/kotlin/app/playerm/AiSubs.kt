package app.playerm

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.NonCancellable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.playerm.data.Entry
import app.playerm.data.Services
import app.playerm.data.Settings
import app.playerm.data.SubAi
import app.playerm.player.VideoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Một câu phụ đề AI: tiếng gốc và bản dịch (null = chưa dịch). */
data class AiCue(val start: Long, val end: Long, val text: String, val tr: String?, val partial: Boolean = false)

/**
 * Phụ đề AI ở phía PlayerM: mở / đóng phiên SubAI cho phim đang phát, báo vị trí, lấy các câu quanh vị trí đó và
 * điền app.subLine1/subLine2 theo cách hiện đã chọn. Tua xa: SubAI nghe lại từ chỗ mới (giữ phần đã nghe);
 * bật "Dừng chờ phụ đề khi tua" thì PlayerM tạm dừng tới khi câu đầu sẵn sàng.
 */
/** Tiền tố của phụ đề trang web trong [AiSubs.subChoices]. */
private const val WEB_SUB = "web:"

class AiSubs(private val app: AppState, private val player: VideoPlayer, private val scope: CoroutineScope) {

    // ---- lựa chọn (lưu trong settings.json)
    /** hear = nghe tiếng phim · subs = dịch phụ đề có sẵn · pikpak = Phụ đề AI của PikPak. */
    var mode by mutableStateOf(Settings.string("aiMode").ifEmpty { "hear" })
    /** auto (SenseVoice, tự chuyển Parakeet), parakeet, zipformer-vi, gói khác, hoặc conn:<id>. */
    var asr by mutableStateOf(Settings.string("aiAsr").ifEmpty { "auto" })
    /** "" = không dịch, "vi", "en". */
    var target by mutableStateOf(Settings.string("aiTarget").ifEmpty { "vi" }.let { if (it == "none") "" else it })
    /** gemini, hy-mt3 hoặc conn:<id>. */
    var translator by mutableStateOf(Settings.string("aiTranslator").ifEmpty { "gemini" })
    /** both = gốc trên, dịch dưới · trTop = dịch trên, gốc dưới · tr = chỉ bản dịch · orig = chỉ tiếng gốc. */
    var show by mutableStateOf(Settings.string("aiShow").ifEmpty { "both" })
    var waitOnSeek by mutableStateOf(Settings.string("aiWait") == "1")
    /** Card chạy Hy-MT3: "auto" (card rời mạnh nhất, không có thì CPU), "cpu", hoặc tên card (llama-server báo). */
    var gpuCard by mutableStateOf(
        Settings.string("aiGpuCard").ifEmpty { if (Settings.string("aiGpuMode") == "off" || Settings.string("aiGpu") == "0") "cpu" else "auto" }
            // trước mục 26 "Chỉ CPU" dùng chung cho nghe và Hy-MT3 (Sơn chọn để tránh card Intel làm văng phần nghe).
            // Giờ nghe mặc định CPU riêng, nên lần đầu chạy bản mới đưa Hy-MT3 về "Tự động" (card NVIDIA)
            .let { if (it == "cpu" && Settings.string("aiAsrCard").isEmpty()) "auto" else it },
    )
    /**
     * Nghe tiếng bằng card (DirectML, card [gpuCard]). Mặc định tắt: CPU máy Sơn nghe đã nhanh (SenseVoice 0,3 giây
     * cho 6 giây tiếng); card để cho Hy-MT3 (HANDOFF mục 26).
     */
    var asrOnCard by mutableStateOf(Settings.string("aiAsrCard") == "1")
    /** Lọc nhạc nền bằng DPDFNet trước khi nghe (khi đã tải). */
    var denoise by mutableStateOf(Settings.string("aiDenoise") != "0")
    /** Phim tiếng Nhật thì cắt câu bằng WhisperSeg (bắt giọng nhỏ, thì thầm); chưa tải gói thì không ảnh hưởng gì. */
    var softVoice by mutableStateOf(Settings.string("aiSoftVoice") != "0")

    /** Card SubAI thấy (tải một lần khi mở bảng / trang mô hình). */
    data class Gpu(val name: String, val vendor: String, val mib: Long, val discrete: Boolean)
    var gpus by mutableStateOf<List<Gpu>>(emptyList())
    var gpuAuto by mutableStateOf("")
    var gpuRunning by mutableStateOf("")
    var cudaReady by mutableStateOf(false)
    /** Nghe bằng card: SubAI có bản sherpa-dml không; mô hình nghe đang chạy bằng "card" / "cpu" (rỗng = chưa nghe). */
    var asrDml by mutableStateOf(false)
    var asrRunning by mutableStateOf("")
    private var gpusLoaded = false

    /** Hỏi SubAI danh sách card (chạy nền; lần đầu mất vài giây vì llama-server dò card). */
    suspend fun loadGpus(force: Boolean = false) {
        if (gpusLoaded && !force) return
        try {
            val j = withContext(Dispatchers.IO) { SubAi.get("/gpu", 90) }
            val a = j.optJSONArray("devices") ?: JSONArray()
            gpus = (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Gpu(o.optString("name"), o.optString("vendor"), o.optLong("mib"), o.optBoolean("discrete"))
            }
            gpuAuto = j.optString("auto")
            gpuRunning = j.optString("running")
            cudaReady = j.optBoolean("cuda")
            asrDml = j.optBoolean("sherpaDml")
            asrRunning = j.optString("asrRunning")
            gpusLoaded = true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            gpuRunning = ""
        }
    }

    fun gpuLabel(id: String = gpuCard): String = when (id) {
        "auto" -> "Tự động" + if (gpuAuto.isNotEmpty()) " ($gpuAuto)" else ""
        "cpu" -> "Chỉ CPU"
        else -> id
    }

    fun gpuChipLabel(g: Gpu): String {
        val mem = if (g.discrete) " · " + (if (g.mib >= 1024) "${(g.mib + 512) / 1024} GB" else "${g.mib} MB") else ""
        return "${g.vendor}: ${g.name.removePrefix("NVIDIA ").removePrefix("AMD ").removePrefix("Intel(R) ")}$mem"
    }

    /** Nguồn phụ đề cho kiểu subs: "embedded:N" hoặc đường dẫn file. */
    var subSource = ""

    // ---- trạng thái
    var statusText by mutableStateOf("")
    /** Tiếng phim SubAI nghe ra ("auto" khi chưa chắc). */
    var heardLang by mutableStateOf("auto")
    /** Bộ dịch đang chạy thật (có thể khác lựa chọn khi phải chuyển sang Hy-MT3) và vấn đề nếu có. */
    var mtNow by mutableStateOf("")
    var trProblem by mutableStateOf("")
    var translating by mutableStateOf(false)
    var running by mutableStateOf(false)
    private var sessionId = ""
    private var sessionKey = ""
    private var job: Job? = null
    private var cues: List<AiCue> = emptyList()
    private var heardTo = -1L
    private var waiting = false
    private var waitStart = 0L
    private var lastErr = ""
    private var spuWasOn: Boolean? = null
    /** Phim mà Sơn tự bật lại phụ đề thường lúc phụ đề AI đang chạy: mở lại phiên thì để nguyên. */
    private var ccKept = ""

    fun save() {
        Settings.putString("aiMode", mode)
        Settings.putString("aiAsr", asr)
        Settings.putString("aiTarget", target.ifEmpty { "none" })
        Settings.putString("aiTranslator", translator)
        Settings.putString("aiShow", show)
        Settings.putString("aiWait", if (waitOnSeek) "1" else "0")
        Settings.putString("aiGpuCard", gpuCard)
        Settings.putString("aiAsrCard", if (asrOnCard) "1" else "0")
        Settings.putString("aiDenoise", if (denoise) "1" else "0")
        Settings.putString("aiSoftVoice", if (softVoice) "1" else "0")
    }

    /** Đổi lựa chọn: lưu, và mở lại phiên nếu đang chạy. */
    fun changed(restart: Boolean = true) {
        save()
        if (restart && app.aiOn) restart()
    }

    /** Gạt "Bắt giọng nhỏ": phiên mở lại ngay sau đó nghe lại từ chỗ đang xem. */
    fun flipSoftVoice() {
        softVoice = !softVoice
        recut = true
        changed()
    }

    private var recut = false

    fun toggle() {
        if (app.aiOn) { off(); Settings.putString("aiUsed", "0") } else on()
    }

    /** Lần trước có dùng phụ đề AI thì mở sẵn SubAI lúc mở PlayerM, để bật lên là nghe ngay. */
    fun prepare() {
        if (Settings.string("aiUsed") != "1") return
        scope.launch {
            delay(2500) // để cửa sổ và phim mở xong đã
            withContext(Dispatchers.IO) { runCatching { SubAi.get("/health", 30) } }
        }
    }

    fun on() {
        if (app.current == null) {
            app.status = "Mở một video trước rồi bật phụ đề AI."
            return
        }
        app.aiOn = true
        Settings.putString("aiUsed", "1")
        restart()
        scope.launch { loadGpus() }
    }

    fun off() {
        app.aiOn = false
        stopSession()
        app.subLine1 = ""
        app.subLine2 = ""
        if (!player.direct) player.setOverlayText("")
        statusText = ""
    }

    /** Phim mới (hoặc đổi lựa chọn): đóng phiên cũ, mở phiên mới. */
    fun restart() {
        stopSession()
        val e = app.current ?: return
        if (!app.aiOn) return
        job = scope.launch { runSession(e) }
    }

    fun onVideoChanged() {
        if (app.aiOn) {
            subSource = ""
            if (mode == "subs") mode = "hear"
            stopSession()
            ccKept = ""
            restart()
            waitAtOpen()
        }
    }

    /** Vừa mở phim mà "Dừng chờ phụ đề" đang bật: đợi phim bắt đầu chạy rồi dừng tới khi nghe được đoạn đầu. */
    private fun waitAtOpen() {
        if (!waitOnSeek || mode != "hear") return
        val e = app.current
        openWait?.cancel()
        // app.playing lúc này còn là của phim trước: dừng theo nó là dừng nhầm phim cũ, phim mới vẫn chạy (HANDOFF mục 52)
        started = false
        openWait = scope.launch {
            val until = System.currentTimeMillis() + 15_000
            while (!started && System.currentTimeMillis() < until) delay(50)
            if (!started) return@launch
            // giờ phát nhích hai lần là hình của phim mới đã lên; dừng sớm hơn thì màn hình đứng ở hình của phim cũ
            var last = player.time()
            var moved = 0
            val shown = System.currentTimeMillis() + 3000
            while (moved < 2 && System.currentTimeMillis() < shown) {
                delay(30)
                val t = player.time()
                if (t != last) { moved++; last = t }
            }
            // mở lại phim đã nghe rồi thì câu có sẵn, khỏi dừng
            if (app.current === e && app.aiOn && app.playing && heardTo < player.time() + 5000 && !cueNear(player.time())) startWait()
        }
    }

    private var openWait: Job? = null
    private var started = false

    /** VLC báo phim đang mở đã bắt đầu chạy. */
    fun onStarted() { started = true }

    private fun stopSession() {
        job?.cancel()
        job = null
        val id = sessionId
        spuWasOn?.let { was ->
            if (app.ccOn) ccKept = sessionKey else if (was) { app.ccOn = true; player.setSubtitlesOn(true) }
            spuWasOn = null
        }
        sessionId = ""
        sessionKey = ""
        cues = emptyList()
        allCues = emptyList()
        allRev = ""
        running = false
        openWait?.cancel()
        heardTo = -1
        endWait()
        if (id.isNotEmpty()) scope.launch(Dispatchers.IO) { runCatching { SubAi.post("/session/close", JSONObject().put("id", id)) } }
    }

    // ------------------------------------------------------------------ phiên

    private suspend fun runSession(e: Entry) {
        try {
            statusText = "Đang mở SubAI…"
            val body = withContext(Dispatchers.IO) { sessionBody(e) }
            // không cho huỷ giữa lúc gửi: huỷ thì không biết mã phiên, SubAI nghe tiếp phim cũ tới 2 phút
            val r = withContext(Dispatchers.IO + NonCancellable) { SubAi.post("/session", body, 60) }
            if (!currentCoroutineContext().isActive) {
                val old = r.optString("id")
                scope.launch(Dispatchers.IO) { runCatching { SubAi.post("/session/close", JSONObject().put("id", old)) } }
                throw CancellationException("đổi phim")
            }
            sessionId = r.optString("id")
            sessionKey = e.key
            recut = false
            running = true
            // hai lớp chữ chồng nhau thì không đọc được: tạm tắt phụ đề thường (kể cả file .srt VLC tự nạp cạnh phim), tắt
            // phụ đề AI thì bật lại. Muốn xem cả hai thì bấm CC (HANDOFF mục 50)
            if (mode == "subs" || ccKept != e.key) {
                spuWasOn = app.ccOn
                app.ccOn = false
                player.setSubtitlesOn(false)
            }
            app.status = when (mode) {
                "pikpak" -> "Đã bật Phụ đề AI PikPak"
                "subs" -> "Đang dịch phụ đề có sẵn"
                else -> "Đã bật phụ đề AI" + if (target.isNotEmpty()) " · dịch sang " + (if (target == "vi") "tiếng Việt" else "tiếng Anh") else ""
            }
            poll()
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            running = false
            openWait?.cancel()
            endWait()
            statusText = "Lỗi: ${ex.message ?: ex}"
            app.status = "Không bật được phụ đề AI: ${ex.message ?: ex}"
        }
    }

    /** Thân yêu cầu /bench/start: cùng nguồn phim, track tiếng và vị trí như phiên, không gửi khoá. */
    fun benchBody(seconds: Int = 30): JSONObject? {
        val e = app.current ?: return null
        // đo card khi đã chọn một card (dù đang nghe bằng CPU), để biết bật "Nghe tiếng bằng card" có đáng không
        return sessionBody(e, bench = true).put("mode", "hear").put("seconds", seconds)
            .put("benchCard", if (gpuCard == "cpu") "" else gpuCard)
    }

    private fun sessionBody(e: Entry, bench: Boolean = false): JSONObject {
        val src = app.source(e.src)
        val o = JSONObject()
            .put("mode", mode)
            .put("title", e.name)
            .put("key", e.key)
            .put("position", player.time())
            .put("asr", asr)
            .put("target", target)
            .put("translator", translator)
            .put("gpuMode", if (gpuCard == "cpu") "off" else "auto")
            .put("gpuCard", gpuCard)
            .put("denoise", denoise)
            .put("softVoice", softVoice).put("recut", recut)
            .put("leadMinutes", 15)
        var url = src.playUrl(e)
        if (e.src == "web") {
            // link web: SubAI đọc thẳng link gốc của tiếng (không qua proxy), kèm header của trang; HLS theo mục 15b
            app.web.forSubAi(e.loc)?.let { (u, h, hls) ->
                url = u
                val hj = JSONObject()
                h.forEach { (k, v) -> hj.put(k, v) }
                o.put("headers", hj).put("hls", hls)
            }
        }
        o.put("url", url)
        // track tiếng đang nghe trong VLC ("Track 2 - [English]"): SubAI chọn track cùng tiếng và biết tiếng phim
        runCatching {
            val cur = player.audioTrack()
            val tracks = player.audioTracks().filter { it.first != -1 }
            tracks.firstOrNull { it.first == cur }?.let { o.put("audioLang", it.second); o.put("audioIndex", tracks.indexOf(it)) }
        }
        // file trên máy và NAS: đọc trước cả phim; PikPak: đi trước 15 phút
        o.put("localFile", e.src == "local" || e.src == "nas")
        // khoá gửi theo phiên (SubAI không lưu): bộ dịch chọn hết lượt / thiếu khoá thì SubAI chuyển sang bộ kia
        if (bench) return o
        if (target.isNotEmpty()) {
            o.put("geminiKey", Settings.secret("gemini"))
            o.put("groqKey", Settings.secret("groq"))
            o.put("groqModel", Settings.string("groqModel"))
            if (target == "vi") {
                val names = JSONObject()
                for ((a, b) in Settings.names(nameScope(e).first)) names.put(a, b)
                if (names.length() > 0) o.put("names", names)
            }
        }
        if (mode == "subs") {
            if (subSource.isEmpty()) throw IllegalStateException("chưa chọn phụ đề để dịch")
            o.put("subSource", subSource)
        }
        if (mode == "pikpak") {
            if (e.src != "pk") throw IllegalStateException("Phụ đề AI PikPak chỉ dùng cho phim trên PikPak")
            val api = Services.pikpak
            val f = app.pikpak.file(e)
            if (f.hash.isNullOrEmpty()) throw IllegalStateException("PikPak không cho mã nội dung của phim này")
            o.put("gcid", f.hash).put("fileId", e.loc)
            val media = runCatching { java.net.URI(url).rawQuery?.split("&")?.firstOrNull { it.startsWith("g=") }?.substring(2) }.getOrNull()
            o.put("mediaId", if (media != null && media.matches(Regex("[0-9A-Fa-f]{40}"))) media.uppercase() else f.hash)
            o.put("node", api.aiSubtitleNode(f.hash))
            o.put("token", api.accessToken())
            o.put("target", target)
        }
        return o
    }

    private suspend fun poll() {
        var lastPos = player.smoothTime()
        var lastWall = System.currentTimeMillis()
        var lastNet = 0L
        var lastSpuCheck = 0L
        var seekFlag = false
        while (scope.isActive && running) {
            val now = System.currentTimeMillis()
            val pos = player.smoothTime()
            // tua: vị trí khác hẳn chỗ đáng lẽ phải tới
            val expect = lastPos + if (app.playing && !waiting) ((now - lastWall) * app.speed).toLong() else 0L
            if (kotlin.math.abs(pos - expect) > 3000) {
                seekFlag = true
                heardTo = -1
                // đã có câu ở đó (nhảy theo câu, lặp câu, tua lại chỗ đã nghe) thì khỏi dừng chờ
                if (waitOnSeek && mode == "hear" && app.playing && openWait?.isActive != true && !cueNear(pos)) startWait()
            }
            lastPos = pos
            lastWall = now
            if (now - lastNet >= 700 || seekFlag) {
                lastNet = now
                val id = sessionId
                val q = "/session/cues?id=$id&pos=$pos&from=${pos - 20_000}&to=${pos + 40_000}&playing=${if (app.playing) 1 else 0}" + if (seekFlag) "&seek=1" else ""
                seekFlag = false
                try {
                    val r = withContext(Dispatchers.IO) { SubAi.get(q, 10) }
                    if (id != sessionId) return
                    take(r)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (ex: Exception) {
                    statusText = "SubAI không trả lời: ${ex.message ?: ex}"
                    if (ex.message?.contains("không còn phiên") == true) {
                        // SubAI mở lại sau khi chết: mở phiên mới
                        app.current?.let { e -> if (app.aiOn) { running = false; job = scope.launch { runSession(e) } } }
                        return
                    }
                    delay(1500)
                }
            }
            // VLC chọn phụ đề khi đọc tới track, có thể sau lúc mình đã tắt
            if (!app.ccOn && spuWasOn != null && now - lastSpuCheck > 1000) {
                lastSpuCheck = now
                if (player.spuTrack() != -1) player.setSubtitlesOn(false)
            }
            checkWait(pos)
            render(pos - app.subDelayMs)
            delay(50) // chỉ so giờ và đổi chữ khi cần, rất nhẹ
        }
    }

    /** Mọi câu của phim cho cột "Danh sách câu" (Alt+E). */
    var allCues by mutableStateOf<List<AiCue>>(emptyList())
        private set
    private var allRev = ""

    /** Cột đang mở thì gọi khoảng 1,5 giây một lần; SubAI chỉ gửi lại khi có gì mới. */
    suspend fun loadAll() {
        val id = sessionId
        if (id.isEmpty()) {
            if (!app.aiOn && allCues.isNotEmpty()) { allCues = emptyList(); allRev = "" }
            return
        }
        val key = "$id:"
        val r = try {
            withContext(Dispatchers.IO) { SubAi.get("/session/all?id=$id&rev=" + allRev.removePrefix(key), 20) }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return
        }
        if (id != sessionId || r.optBoolean("same")) return
        allCues = withContext(Dispatchers.Default) { cuesOf(r.optJSONArray("cues")) }
        allRev = key + r.optLong("rev")
    }

    private fun cuesOf(a: JSONArray?): List<AiCue> = (0 until (a?.length() ?: 0)).mapNotNull { i ->
        val o = a!!.optJSONObject(i) ?: return@mapNotNull null
        AiCue(o.optLong("s"), o.optLong("e"), o.optString("t"), if (o.has("tr")) o.optString("tr") else null, o.optBoolean("partial"))
    }

    private fun take(r: JSONObject) {
        cues = cuesOf(r.optJSONArray("cues"))
        val st = r.optJSONObject("status") ?: JSONObject()
        statusText = st.optString("text")
        heardTo = st.optLong("heardTo", -1)
        heardLang = st.optString("heardLang", "auto").ifEmpty { "auto" }
        mtNow = st.optString("mt")
        trProblem = st.optString("trNote")
        translating = st.optBoolean("translating")
        val err = st.optString("error")
        if (err.isNotEmpty() && err != lastErr) app.status = "Phụ đề AI: $err"
        lastErr = err
        val note = r.optString("note")
        if (note.isNotEmpty()) app.status = note
    }

    // ------------------------------------------------------------------ dừng chờ khi tua

    private fun startWait() {
        if (waiting) return
        waiting = true
        waitStart = System.currentTimeMillis()
        player.togglePlay()
        app.status = "Đang nghe phụ đề cho đoạn này…"
    }

    private fun cueNear(pos: Long) = cues.any { it.start >= pos && it.start < pos + 15_000 }

    private fun checkWait(pos: Long) {
        if (!waiting) return
        val ready = heardTo == Long.MAX_VALUE || heardTo >= pos + 5000 || cueNear(pos)
        if (ready || System.currentTimeMillis() - waitStart > 90_000) endWait()
    }

    /** Thôi chờ mà không phát tiếp (hẹn giờ tắt). */
    fun dropWait() { waiting = false }

    private fun endWait() {
        if (!waiting) return
        waiting = false
        if (!app.playing && app.current != null) player.togglePlay()
    }

    // ------------------------------------------------------------------ hiện

    private fun render(p: Long) {
        var cur: AiCue? = null
        val list = cues
        for (i in list.indices.reversed()) {
            val l = list[i]
            if (l.start > p + 80) continue
            var until = l.end + 800
            if (i + 1 < list.size) until = minOf(until, maxOf(l.end, list[i + 1].start))
            if (p <= until) cur = l
            break
        }
        if (cur == null) {
            app.subLine1 = ""
            app.subLine2 = ""
            if (!player.direct) player.setOverlayText("")
            return
        }
        val tr = cur.tr?.takeIf { it.isNotBlank() && target.isNotEmpty() }
        val (a, b) = when {
            tr == null -> cur.text to ""
            show == "trTop" -> tr to cur.text
            show == "tr" -> tr to ""
            show == "orig" -> cur.text to ""
            else -> cur.text to tr
        }
        app.subLine1 = a
        app.subLine2 = b
        if (!player.direct) player.setOverlayText(listOf(a, b).filter { it.isNotEmpty() }.joinToString("\n"))
    }

    // ------------------------------------------------------------------ bảng tên riêng

    /**
     * Bảng tên riêng của phim [e] dùng chung cho cả thư mục (phim bộ nhập một lần): khoá để lưu và tên để hiện.
     * Link web và phim ở gốc PikPak thì theo từng phim.
     */
    fun nameScope(e: Entry): Pair<String, String> {
        val cut = e.loc.trimEnd('/', '\\').lastIndexOfAny(charArrayOf('/', '\\'))
        val dir = if (cut > 0) e.loc.substring(0, cut) else ""
        val pk = app.pkFolder
        return when {
            e.src == "pk" && pk != null -> "pk:${pk.nasId}:${pk.loc}" to "thư mục ${pk.name}"
            (e.src == "local" || e.src == "nas") && dir.isNotEmpty() ->
                "${e.src}:${e.nasId}:$dir" to "thư mục " + dir.substring(dir.lastIndexOfAny(charArrayOf('/', '\\')) + 1).ifEmpty { dir }
            else -> e.key to "phim này"
        }
    }

    // ------------------------------------------------------------------ chọn phụ đề để dịch

    /** Phụ đề có thể dịch của phim đang phát: chữ trong phim (qua SubAI) và file bên cạnh (phim trên máy). */
    suspend fun subChoices(): List<Pair<String, String>> {
        val e = app.current ?: return emptyList()
        val out = ArrayList<Pair<String, String>>()
        val url = withContext(Dispatchers.IO) { app.source(e.src).playUrl(e) }
        runCatching {
            val p = withContext(Dispatchers.IO) { SubAi.get("/probe?url=" + SubAi.enc(url), 60) }
            val a = p.optJSONArray("subs") ?: JSONArray()
            for (i in 0 until a.length()) {
                val s = a.getJSONObject(i)
                val name = listOf(s.optString("title"), s.optString("lang"), s.optString("codec")).filter { it.isNotBlank() }.joinToString(" · ")
                if (s.optBoolean("text")) out += "embedded:${s.optInt("index")}" to "Trong phim: ${name.ifEmpty { "phụ đề ${i + 1}" }}"
            }
        }
        Settings.subFile(e.key).takeIf { it.isNotEmpty() && File(it).isFile }?.let { out += it to "Đã tải trên mạng (SubtitleCat)" }
        if (e.src == "web") app.web.subs(e.loc).forEachIndexed { i, s -> out += "$WEB_SUB$i" to "Trên trang web: ${s.label}" }
        if (e.src == "local") {
            val f = File(e.loc)
            val base = f.nameWithoutExtension
            f.parentFile?.listFiles()?.filter {
                it.isFile && it.name.startsWith(base) && it.extension.lowercase() in setOf("srt", "ass", "ssa", "vtt")
            }?.sortedBy { it.name }?.forEach { out += it.absolutePath to "File: ${it.name}" }
        }
        return out
    }

    /** Dịch phụ đề có sẵn [src] (đường dẫn file, hoặc "embedded:n"). */
    fun translateSub(src: String) {
        subSource = src
        mode = "subs"
        if (target.isEmpty()) target = "vi"
        save()
        if (app.aiOn) restart() else on()
    }

    /** Phụ đề đã chọn trong hộp thoại thành thứ SubAI đọc được: phụ đề của trang web thì tải về máy trước. */
    suspend fun fetchChoice(src: String): String {
        val e = app.current
        if (!src.startsWith(WEB_SUB) || e == null) return src
        val s = app.web.subs(e.loc).getOrNull(src.removePrefix(WEB_SUB).toInt()) ?: throw IllegalStateException("không còn phụ đề này")
        return withContext(Dispatchers.IO) { app.web.fetchSub(e.loc, s) }.absolutePath
    }

    // ------------------------------------------------------------------ tên để hiện

    fun asrLabel(id: String = asr): String = when {
        id == "auto" -> "Tự chọn (SenseVoice, rồi Parakeet / Haas-ja / Moonshine theo tiếng phim)"
        id == "parakeet" -> "Parakeet (tiếng châu Âu)"
        id == "zipformer-vi" -> "Zipformer tiếng Việt"
        id == "haas-ja" -> "Haas-ja (tiếng Nhật)"
        id == "qwen3-asr" -> "Qwen3-ASR (30 tiếng)"
        id == "cohere-nano" -> "Cohere Nano (14 tiếng)"
        id.startsWith("moon-") -> "Moonshine " + id.removePrefix("moon-")
        id == "sensevoice" -> "SenseVoice"
        id.startsWith("conn:") -> SubAi.conns().firstOrNull { "conn:" + it.id == id }?.title ?: id
        else -> id
    }

    fun mtLabel(id: String = translator): String = when {
        id == "gemini" -> "Gemini"
        id == "groq" -> "Groq"
        id == "hy-mt3" -> "Hy-MT3 trên máy"
        id.startsWith("conn:") -> SubAi.conns().firstOrNull { "conn:" + it.id == id }?.title ?: id
        else -> id
    }

    /** Chữ ngắn trên chip góc trái video. */
    fun chipText(): String {
        val tr = when {
            target.isEmpty() -> ""
            running && !translating -> " · chưa dịch được" + if (trProblem.isNotEmpty()) " ($trProblem)" else ""
            mtNow.isNotEmpty() -> " → ${target.uppercase()} · ${mtNow.substringBefore(" ·")}"
            else -> " → ${target.uppercase()} · ${mtLabel()}"
        }
        return when (mode) {
            "pikpak" -> "PikPak" + tr
            "subs" -> "dịch phụ đề có sẵn$tr"
            else -> (if (heardLang != "auto") "nghe ${langName(heardLang)}" else if (running) "đang nhận tiếng…" else asrLabel()) + tr
        }
    }

    private fun langName(l: String) = when (l) {
        "zh" -> "tiếng Trung"; "en" -> "tiếng Anh"; "ja" -> "tiếng Nhật"; "ko" -> "tiếng Hàn"; "yue" -> "tiếng Quảng Đông"
        "vi" -> "tiếng Việt"; "fr" -> "tiếng Pháp"; "de" -> "tiếng Đức"; "es" -> "tiếng Tây Ban Nha"; "ru" -> "tiếng Nga"
        "it" -> "tiếng Ý"; "pt" -> "tiếng Bồ Đào Nha"
        else -> l
    }

    fun showLabel(id: String = show): String = when (id) {
        "trTop" -> "Bản dịch trên, tiếng gốc dưới"
        "tr" -> "Chỉ bản dịch"
        "orig" -> "Chỉ tiếng gốc"
        else -> "Tiếng gốc trên, bản dịch dưới"
    }
}
