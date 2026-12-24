package app.playerm

import kotlinx.coroutines.delay
import app.playerm.ui.lastStarted
import kotlinx.coroutines.Job
import app.playerm.core.Web
import app.playerm.core.WebSubs
import app.playerm.ui.PickExt
import app.playerm.ui.PickReq
import app.playerm.data.Entry
import app.playerm.data.Settings
import app.playerm.data.fmtTime
import app.playerm.data.isPikPakShare
import app.playerm.core.PikPakApi
import app.playerm.ui.Dlg
import app.playerm.player.VideoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Frame
import java.io.File

/** Các thao tác dùng chung cho menu, nút và phím tắt. */
class Actions(
    private val app: AppState,
    private val player: VideoPlayer,
    private val scope: CoroutineScope,
    private val frame: () -> Frame?,
) {
    /** Phụ đề AI (SubAI). */
    val aiSubs = AiSubs(app, player, scope).also { app.ai = it }

    init { app.actions = this }

    /** Phát [e]; [queue] là danh sách để chuyển tập trước/sau (mặc định: các video cùng thư mục). */
    fun play(e: Entry, queue: List<Entry>? = null) {
        if (e.src == "web" && isPikPakShare(e.loc)) { openShare(e.loc); return }
        if (queue != null) app.queue = queue.filter { !it.dir && !(it.src == "web" && isPikPakShare(it.loc)) }
        if (queue != null || e.src != "pk") app.pkFolder = if (e.src == "pk") app.stack("pk").lastOrNull() else null
        app.loopCue = null
        app.chapters = emptyList()
        abClear()
        ended = false
        linkSeq++
        // bấm phim khác khi phim trước còn đang lấy link: bỏ lần trước, chỉ mở phim bấm sau cùng
        openJob?.cancel()
        openJob = scope.launch {
            saveResume()
            app.status = "Đang mở ${e.name}…"
            try {
                val src = app.source(e.src)
                val url = withContext(Dispatchers.IO) { src.playUrl(e) }
                val start = Settings.resume(e.key)
                val opts = src.playOptions(e).toMutableList()
                if (start > 0) opts += ":start-time=${start / 1000}"
                app.current = e
                app.time = start
                app.length = e.durationSec * 1000
                app.ccOn = true
                pendingSub = Settings.subFile(e.key)
                player.open(url, opts)
                app.subDelayMs = 0
                app.audioDelayMs = 0
                app.status = if (start > 0) "Xem tiếp từ ${fmtTime(start)}" else ""
                aiSubs.onVideoChanged()
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                app.status = "Không mở được ${e.name}: ${ex.message ?: ex}"
            }
        }
    }

    /** Phụ đề đã tải trên mạng cho phim này, nạp khi phim bắt đầu chạy (trước đó VLC chưa nhận). */
    private var pendingSub = ""

    fun loadPendingSub() {
        val p = pendingSub
        pendingSub = ""
        if (p.isNotEmpty() && File(p).isFile) player.addSubtitleFile(p)
    }

    /** Dùng phụ đề [f] vừa tải trên mạng cho phim [e], nhớ cho lần sau. */
    fun useFoundSub(e: Entry, f: File, label: String) {
        Settings.setSubFile(e.key, f.absolutePath)
        if (app.current?.key != e.key) return
        player.addSubtitleFile(f.absolutePath)
        app.ccOn = true
        app.status = "Đã nạp phụ đề $label"
    }

    // ---- link chia sẻ PikPak

    fun openShare(url: String, pass: String = "") {
        openJob?.cancel()
        val me = ++linkSeq
        scope.launch {
            app.status = "Đang mở link chia sẻ PikPak…"
            try {
                val (root, items) = withContext(Dispatchers.IO) { app.pikpak.openShare(url, pass) }
                // nhớ kèm mật khẩu của link để lần sau mở lại được
                val keep = if (pass.isBlank() || Regex("[?&#](pwd|password|pass_code|code)=").containsMatchIn(url)) url
                else url + (if ('?' in url) "&" else "?") + "pwd=" + java.net.URLEncoder.encode(pass.trim(), Charsets.UTF_8)
                withContext(Dispatchers.IO) { if (keep != url) app.web.forget(url); app.web.remember(keep, items.firstOrNull()?.name ?: "Link chia sẻ PikPak", "") }
                if (me != linkSeq) return@launch
                app.dialog = null
                app.libVisible = true
                app.fullscreen = false
                app.query = ""
                val only = items.singleOrNull()
                app.invalidate("pk")
                app.stacks["pk"] = if (only?.dir == true) listOf(root, only) else listOf(root)
                app.tab = "pk"
                app.status = if (items.isEmpty()) "Link chia sẻ không có phim" else ""
                if (only != null && !only.dir) play(only, items)
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: PikPakApi.NeedPassCodeException) {
                app.status = ""
                app.dialog = Dlg.SharePass(url, ex.wrong)
            } catch (ex: Exception) {
                app.status = "Không mở được link chia sẻ: ${ex.message ?: ex}"
                if (!app.pikpak.loggedIn) app.dialog = Dlg.PikPak
            }
        }
    }

    /** Phim đang xem thuộc link chia sẻ chưa lưu (PikPak có thể chỉ cho xem một đoạn). */
    val sharedNow: Boolean get() = app.pikpak.shareOf(app.current) != null

    /** Lưu phim chia sẻ đang xem vào PikPak của Sơn rồi phát tiếp bản đó. */
    fun saveShared() {
        val e = app.current ?: return
        if (!sharedNow || savingShare) return
        savingShare = true
        scope.launch {
            app.status = "Đang lưu vào PikPak, có thể mất tới 90 giây…"
            try {
                val mine = withContext(Dispatchers.IO) { app.pikpak.saveShared(e) }
                if (app.current?.key != e.key) { app.status = "Đã lưu vào PikPak: thư mục Pack From Shared"; return@launch }
                val at = maxOf(player.time(), Settings.resume(e.key))
                if (at > 0) Settings.setResume(mine.key, at)
                Settings.subFile(e.key).takeIf { it.isNotEmpty() }?.let { Settings.setSubFile(mine.key, it) }
                app.queue = app.queue.map { if (it.key == e.key) mine else it }
                play(mine)
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                app.status = "Không lưu được: ${ex.message ?: ex}"
            } finally {
                savingShare = false
            }
        }
    }

    private var savingShare = false

    // ---- hẹn giờ tắt

    private var sleepJob: Job? = null

    /** [min] phút nữa thì tắt; 0 = thôi hẹn; -1 = hết phim đang xem. */
    fun sleep(min: Int) {
        sleepJob?.cancel()
        app.sleepAt = 0
        app.sleepAtEnd = min < 0
        val what = if (app.sleepQuit) "đóng PlayerM" else "dừng phim"
        app.status = if (min == 0) "Thôi hẹn giờ" else if (min < 0) "Hết phim này thì $what" else "$min phút nữa thì $what"
        if (min <= 0) return
        val at = System.currentTimeMillis() + min * 60_000L
        app.sleepAt = at
        sleepJob = scope.launch {
            // hỏi giờ thật từng giây: máy ngủ rồi thức dậy thì vẫn đúng giờ hẹn
            var told = false
            while (true) {
                val left = at - System.currentTimeMillis()
                if (left <= 0) break
                if (left < 60_000 && !told) { told = true; app.status = "1 phút nữa thì $what · huỷ ở menu Phát › Hẹn giờ tắt" }
                delay(minOf(1000, left))
            }
            sleepNow()
        }
    }

    private fun sleepNow() {
        app.sleepAt = 0
        app.sleepAtEnd = false
        saveResume()
        if (app.sleepQuit) { app.quitAsked = true; return }
        aiSubs.dropWait()
        if (app.playing) player.togglePlay()
        app.status = "Đã dừng phim theo hẹn giờ"
    }

    private var openJob: Job? = null
    private var linkSeq = 0
    /** Phim đã chạy hết và không có gì phát tiếp: Space thì mở lại từ đầu (VLC 3 không tự phát lại sau khi hết). */
    private var ended = false

    /** Lưu vị trí xem dở của video đang phát (bỏ qua nếu mới xem đầu hoặc gần hết). */
    fun saveResume() {
        val key = app.current?.key ?: return
        val t = player.time()
        val len = player.length()
        if (len <= 0) return // phim chưa mở xong: chưa biết đang ở đâu, giữ chỗ cũ
        if (t > 15_000 && len > 0 && t < len - 60_000) Settings.setResume(key, t) else Settings.removeResume(key)
    }

    fun toggle() {
        val e = app.current ?: return
        if (ended) play(e) else player.togglePlay()
    }

    fun seek(ms: Long) { if (app.current != null) player.seekBy(ms) }

    fun seekTo(ms: Long) { if (app.current != null) player.seekTo(ms) }

    fun length(): Long = player.length()

    fun volume(delta: Int) {
        app.volume = (app.volume + delta).coerceIn(0, 200)
        player.setVolume(app.volume)
        Settings.volume = app.volume
        app.status = "Âm lượng ${app.volume}%"
    }

    fun nextSpeed() {
        app.speedIdx = (app.speedIdx + 1) % SPEEDS.size
        player.setRate(app.speed)
    }

    // ---- phím kiểu PotPlayer

    /** C / X / Z: nhanh hơn / chậm hơn / về 1x. */
    fun speedStep(d: Int) {
        app.speedIdx = if (d == 0) SPEEDS.indexOf(1f) else (app.speedIdx + d).coerceIn(0, SPEEDS.size - 1)
        player.setRate(app.speed)
        app.status = "Tốc độ ${app.speed}x"
    }

    /** F: khung hình kế. */
    fun frameStep() {
        if (app.current == null) return
        player.nextFrame()
        app.status = "Khung hình kế · ${fmtTime(player.time())}"
    }

    /** Backspace / Ctrl+Backspace / Shift+Backspace: đầu phim / giữa phim / 30 giây trước khi hết. */
    fun jumpTo(where: String) {
        if (app.current == null) return
        val len = player.length()
        when (where) {
            "start" -> player.seekTo(0)
            "middle" -> if (len > 0) player.seekTo(len / 2)
            "end30" -> if (len > 0) player.seekTo((len - 30_000).coerceAtLeast(0))
        }
    }

    /** , . / : lùi, tới, đặt lại lệch phụ đề (cả phụ đề AI). */
    fun subDelay(deltaMs: Long?) {
        app.subDelayMs = if (deltaMs == null) 0 else app.subDelayMs + deltaMs
        player.setSpuDelay(app.subDelayMs)
        app.status = "Lệch phụ đề: " + fmtDelay(app.subDelayMs)
    }

    /** Shift + , . / : lệch tiếng. */
    fun audioDelay(deltaMs: Long?) {
        app.audioDelayMs = if (deltaMs == null) 0 else app.audioDelayMs + deltaMs
        player.setAudioDelay(app.audioDelayMs)
        app.status = "Lệch tiếng: " + fmtDelay(app.audioDelayMs)
    }

    private fun fmtDelay(ms: Long) = if (ms == 0L) "0 giây" else (if (ms > 0) "+" else "") + String.format(java.util.Locale.ROOT, "%.1f giây", ms / 1000.0)

    /** A / Alt+A: chuyển sang bản tiếng kế. */
    fun cycleAudio() {
        if (app.current == null) return
        val t = player.audioTracks().filter { it.first != -1 }
        if (t.isEmpty()) { app.status = "Phim chỉ có một bản tiếng"; return }
        val i = t.indexOfFirst { it.first == player.audioTrack() }
        val n = t[(i + 1).mod(t.size)]
        setAudioTrack(n.first, n.second)
    }

    /** Alt+L: chuyển sang phụ đề kế (gồm "tắt"). */
    fun cycleSub() {
        if (app.current == null) return
        val t = player.spuTracks()
        if (t.isEmpty()) { app.status = "Phim không có phụ đề"; return }
        val i = t.indexOfFirst { it.first == player.spuTrack() }
        val n = t[(i + 1).mod(t.size)]
        setSubTrack(n.first, n.second)
    }

    /** Ctrl+E: lưu khung hình vào Ảnh\PlayerM. Ctrl+C: chép khung hình. */
    fun screenshot(copy: Boolean) {
        val e = app.current ?: return
        scope.launch(Dispatchers.IO) {
            val dir = java.io.File(System.getProperty("user.home"), "Pictures/PlayerM").apply { mkdirs() }
            val stamp = fmtTime(player.time()).replace(':', '.')
            val f = if (copy) java.io.File.createTempFile("playerm", ".png")
            else java.io.File(dir, e.name.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80) + " " + stamp + ".png")
            if (!player.snapshot(f)) { app.status = "Không chụp được khung hình"; return@launch }
            if (copy) {
                val img = javax.imageio.ImageIO.read(f)
                f.delete()
                if (img == null) { app.status = "Không chụp được khung hình"; return@launch }
                val t = object : java.awt.datatransfer.Transferable {
                    override fun getTransferDataFlavors() = arrayOf(java.awt.datatransfer.DataFlavor.imageFlavor)
                    override fun isDataFlavorSupported(fl: java.awt.datatransfer.DataFlavor) = fl == java.awt.datatransfer.DataFlavor.imageFlavor
                    override fun getTransferData(fl: java.awt.datatransfer.DataFlavor): Any = img
                }
                java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(t, null)
                app.status = "Đã chép khung hình"
            } else app.status = "Đã lưu ảnh vào Ảnh\\PlayerM"
        }
    }

    /** Ctrl+T: cửa sổ luôn nằm trên. */
    fun toggleOnTop() {
        app.onTop = !app.onTop
        app.status = if (app.onTop) "Cửa sổ luôn nằm trên" else "Thôi luôn nằm trên"
    }

    /** Ctrl+F5: đổi tỉ lệ khung hình lần lượt. */
    fun cycleAspect() {
        val list = listOf("auto", "16:9", "4:3", "21:9", "fill")
        setAspect(list[(list.indexOf(app.aspect) + 1).mod(list.size)])
    }

    /** Shift+PgUp / Shift+PgDn: chương trước / sau (phim có chương). */
    fun chapter(next: Boolean) {
        if (app.current == null) return
        if (player.chapterCount() <= 1) { app.status = "Phim không có chương"; return }
        if (next) player.chapterNext() else player.chapterPrev()
    }

    /** Đọc danh sách chương: của file (VLC), không có thì của trang web (YouTube). Gọi khi VLC báo độ dài hay bắt đầu phát. */
    fun loadChapters() {
        val e = app.current ?: return
        val len = app.length
        scope.launch {
            val l = withContext(Dispatchers.IO) {
                Chapters.of(player.chapterList(), len).ifEmpty {
                    if (e.src == "web") Chapters.of(app.web.chapters(e.loc).map { Triple(it.startMs, it.endMs - it.startMs, it.title) }, len) else emptyList()
                }
            }
            if (app.current === e && l != app.chapters && (l.isNotEmpty() || len > 0)) app.chapters = l
        }
    }

    fun toChapter(c: Chapter) {
        player.seekTo(c.start)
        app.time = c.start
        app.status = c.name
    }

    /** S, nút Bỏ qua: hết đoạn mở đầu / kết thúc thì nhảy tới chương sau, là cuối phim thì sang tập kế. */
    fun skipNow() {
        if (app.current == null) return
        val s = app.skip
        if (s == null) { app.status = if (app.chapters.isEmpty()) "Phim không có chương" else "Đoạn này không phải mở đầu hay kết thúc"; return }
        val to = s.to
        if (to == null) next() else { player.seekTo(to); app.time = to }
    }

    // ---- lặp đoạn A–B (phím của PotPlayer: [ ] \)

    private var abJob: Job? = null
    private var abAimAt = 0L

    fun abClear() { app.abA = -1; app.abB = -1; abJob?.cancel() }

    fun abOff() {
        if (app.abA < 0) { app.status = "Chưa đặt đoạn lặp"; return }
        abClear()
        app.status = "Thôi lặp đoạn"
    }

    fun abSet(end: Boolean) {
        if (app.current == null) return
        val p = player.smoothTime()
        if (!end) {
            app.abA = p
            if (app.abB in 0..(p + 499)) app.abB = -1
            app.status = "Điểm A: ${fmtTime(p)}" + if (app.abB < 0) " · bấm ] ở cuối đoạn" else " · đang lặp tới ${fmtTime(app.abB)}"
        } else {
            if (app.abA < 0) { app.status = "Đặt điểm đầu trước: bấm ["; return }
            if (p < app.abA + 500) { app.status = "Điểm cuối phải ở sau điểm đầu (${fmtTime(app.abA)})"; return }
            // sát cuối phim thì chừa một chút, không thì VLC báo hết phim trước khi kịp quay lại
            app.abB = if (app.length > 0) minOf(p, app.length - 700).coerceAtLeast(app.abA + 300) else p
            app.status = "Lặp ${fmtTime(app.abA)} – ${fmtTime(app.abB)} · bấm \\ để thôi"
        }
        app.loopCue = null
        if (app.abB < 0) return
        abJob?.cancel()
        abJob = scope.launch {
            while (app.abB >= 0) {
                // tua hẳn ra ngoài đoạn thì để yên, xem tới điểm cuối mới quay lại
                if (app.loopCue == null && System.currentTimeMillis() - abAimAt > 900 && player.smoothTime() in app.abB..(app.abB + 1500)) {
                    abAimAt = System.currentTimeMillis()
                    player.seekTo(app.abA)
                }
                delay(40)
            }
        }
    }

    // ---- phụ đề có sẵn của trang web

    /** Tải phụ đề của trang web rồi hiện như phụ đề thường. */
    fun webSub(s: WebSubs.Sub) {
        val e = app.current ?: return
        app.status = "Đang tải phụ đề ${s.label}…"
        scope.launch {
            try {
                val f = withContext(Dispatchers.IO) { app.web.fetchSub(e.loc, s) }
                if (app.current !== e) return@launch
                player.addSubtitleFile(f.absolutePath)
                app.ccOn = true
                app.status = "Đã nạp phụ đề ${s.label}"
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                app.status = "Không tải được phụ đề: ${ex.message ?: ex}"
            }
        }
    }

    /** Ctrl+Y: mở lại phim vừa xem. */
    fun reopenLast() {
        val e = app.current ?: lastClosed ?: run { app.status = "Chưa có phim nào để mở lại"; return }
        play(e)
    }

    private var lastClosed: Entry? = null

    fun cc() {
        app.ccOn = !app.ccOn
        player.setSubtitlesOn(app.ccOn)
    }

    fun ai() { aiSubs.toggle() }

    /** Đổi kiểu chữ phụ đề AI và lưu. */
    fun style(s: SubStyle, say: String = "") {
        app.subStyle = s
        s.save()
        if (!player.direct) player.overlayStyle(s)
        if (say.isNotEmpty()) app.status = say
    }

    /** Alt+PgUp / Alt+PgDn: chữ phụ đề AI to / nhỏ hơn 10%. */
    fun subSize(d: Int) {
        val v = (app.subStyle.scale + d).coerceIn(50, 250)
        style(app.subStyle.copy(scale = v), "Cỡ chữ phụ đề AI: $v%")
    }

    /** Alt+↑ / Alt+↓: phụ đề AI lên / xuống. */
    fun subMove(d: Int) {
        val v = (app.subStyle.bottom + d).coerceIn(0, 80)
        style(app.subStyle.copy(bottom = v), "Phụ đề AI cách đáy $v%")
    }

    /** Alt+E: hiện / ẩn danh sách câu phụ đề AI. */
    fun cueList() {
        if (app.fullscreen) { app.fullscreen = false; app.cueList = true } else app.cueList = !app.cueList
        Settings.putString("cueList", if (app.cueList) "1" else "0")
    }

    // ---- nhảy và lặp theo câu phụ đề AI (HANDOFF mục 40; ý từ mpv và asbplayer)

    /** Câu vừa nhảy tới và lúc nhảy: VLC mất một chút mới báo giờ mới, bấm liền mấy cái thì tính từ câu này. */
    private var cueAim = 0L
    private var cueAimAt = 0L
    private var loopJob: Job? = null

    private fun cuePos(): Long =
        if (System.currentTimeMillis() - cueAimAt < 900) cueAim else player.smoothTime() - app.subDelayMs

    private fun toCue(c: AiCue) {
        cueAim = c.start
        cueAimAt = System.currentTimeMillis()
        player.seekTo((c.start + app.subDelayMs - 150).coerceAtLeast(0)) // sớm hơn một chút để không mất chữ đầu
    }

    private suspend fun cueLines(): List<AiCue>? {
        if (app.current == null) return null
        if (!app.aiOn) { app.status = "Bật phụ đề AI (Alt+I) để nhảy theo câu"; return null }
        aiSubs.loadAll()
        val all: List<AiCue> = aiSubs.allCues
        if (all.isEmpty()) { app.status = "Chưa nghe được câu nào"; return null }
        return all
    }

    /** Home / End: về đầu câu đang nói (vừa mới vào câu thì về câu trước) / tới câu kế. */
    fun cueJump(next: Boolean) {
        scope.launch {
            val l = cueLines() ?: return@launch
            app.loopCue = null
            val p = cuePos()
            val i = lastStarted(l, p)
            val c: AiCue? = when {
                next -> l.firstOrNull { it.start > p + 300 }
                i >= 0 && p - l[i].start > 1500 -> l[i]
                else -> l.getOrNull(i - 1) ?: l.getOrNull(i)
            }
            if (c != null) toCue(c)
            else app.status = if (next) "Chưa nghe tới câu kế" else "Chưa tới câu nào"
        }
    }

    /** R: lặp lại câu đang nói tới khi bấm R lần nữa, nhảy câu, tua đi chỗ khác hoặc đổi phim. */
    fun cueRepeat() {
        if (app.loopCue != null) { app.loopCue = null; app.status = "Thôi lặp câu"; return }
        scope.launch {
            val l = cueLines() ?: return@launch
            val c = l.getOrNull(lastStarted(l, cuePos()))
            if (c == null) { app.status = "Chưa tới câu nào để lặp"; return@launch }
            app.loopCue = c
            app.status = "Đang lặp câu này · bấm R để thôi"
            toCue(c)
            loopJob?.cancel()
            loopJob = scope.launch { loop(c) }
        }
    }

    private suspend fun loop(c: AiCue) {
        val end = maxOf(c.end, c.start + 600) + 250
        while (app.loopCue === c) {
            if (System.currentTimeMillis() - cueAimAt > 900) {
                val p = player.smoothTime() - app.subDelayMs
                if (p < c.start - 2500 || p > end + 3000) { app.loopCue = null; app.status = "Thôi lặp câu"; return }
                if (p >= end) toCue(c)
            }
            delay(40)
        }
    }

    /** Tab: hiện / ẩn danh sách. Toàn màn hình không có danh sách, nên lúc đó là thoát ra để xem nó (như Alt+E). */
    fun lib() {
        if (app.fullscreen) { app.fullscreen = false; app.libVisible = true } else app.libVisible = !app.libVisible
    }

    fun fs() { app.fullscreen = !app.fullscreen }

    fun openFile() {
        app.pick = PickReq("Mở video", dirs = false, exts = PickExt.video, kind = "video") { playFile(it) }
    }

    /** Phát một file trên máy, danh sách = các file cùng thư mục (dùng cho Mở video, kéo thả, mở bằng PlayerM). */
    fun playFile(f: File) {
        val e = Entry("local", f.name, f.absolutePath, false, f.length(), mtime = f.lastModified())
        val me = ++linkSeq
        scope.launch {
            val siblings = try {
                withContext(Dispatchers.IO) {
                    app.local.list(Entry("local", f.parentFile?.name ?: "", f.parent ?: "", true)).filter { !it.dir }
                }
            } catch (ex: Exception) {
                emptyList()
            }
            if (me == linkSeq) play(e, siblings.ifEmpty { listOf(e) })
        }
    }

    /** Mở link web (Ctrl+L, Ctrl+V, tab Link): lấy link phát (yt-dlp với trang web), nhớ vào Link gần đây, phát. */
    fun openLink(url: String, referer: String = "") {
        val u = url.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) {
            app.status = "Link phải bắt đầu bằng http:// hoặc https://"
            return
        }
        if (isPikPakShare(u)) { openShare(u); return }
        openJob?.cancel()
        val me = ++linkSeq
        scope.launch {
            app.status = "Đang lấy link…"
            try {
                val r = withContext(Dispatchers.IO) {
                    app.web.remember(u, "", referer)
                    app.web.resolve(u, referer) { app.status = it }
                }
                val title = r.title.ifBlank { Web.nameOf(u) }
                withContext(Dispatchers.IO) { app.web.remember(u, title, referer) }
                if (app.tab == "web") app.refresh()
                val e = Entry("web", title, u, false, durationSec = r.durationSec)
                if (me == linkSeq) play(e, listOf(e)) // trong lúc lấy link Sơn đã mở phim khác thì thôi
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                app.status = "Không mở được link: ${ex.message ?: ex}"
            }
        }
    }

    /** Ctrl+V trong cửa sổ: bộ nhớ tạm là link thì mở. */
    fun pasteLink(): Boolean {
        val t = runCatching {
            java.awt.Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as String
        }.getOrNull()?.trim() ?: return false
        if (!(t.startsWith("http://", true) || t.startsWith("https://", true)) || t.contains(' ') || t.contains('\n')) return false
        openLink(t)
        return true
    }

    fun openFolder() {
        app.pick = PickReq("Chọn thư mục phim", dirs = true, kind = "folder") { showFolder(it) }
    }

    /**
     * Mở các đường dẫn kéo thả vào cửa sổ hoặc truyền vào PlayerM (Open with, nhấp đúp file): phụ đề khi đang phát thì
     * nạp phụ đề; có video thì phát video đầu tiên (danh sách = cùng thư mục); một thư mục thì mở trong thư viện.
     */
    fun openPaths(files: List<File>) {
        if (files.isEmpty()) return
        val subs = files.filter { it.isFile && it.extension.lowercase() in PickExt.subs }
        val media = files.filter { it.isFile && it.extension.lowercase() in PickExt.video }
        val dirs = files.filter { it.isDirectory }
        when {
            media.isNotEmpty() -> playFile(media.first())
            subs.isNotEmpty() && app.current != null -> loadSubtitle(subs.first())
            dirs.isNotEmpty() -> showFolder(dirs.first())
            subs.isNotEmpty() -> app.status = "Mở một video trước rồi mới nạp phụ đề."
            else -> app.status = "PlayerM không mở được ${files.first().name}"
        }
    }

    /** Thêm thư mục vào Trên máy (nếu chưa có) và mở nó trong thư viện. */
    fun showFolder(dir: File) {
        val folders = Settings.folders()
        if (dir.absolutePath !in folders) Settings.setFolders(folders + dir.absolutePath)
        app.tab = "local"
        app.libVisible = true
        app.stacks["local"] = listOf(Entry("local", dir.name.ifEmpty { dir.path }, dir.absolutePath, true))
        app.invalidate("local")
    }

    fun subtitleFile() {
        if (app.current == null) {
            app.status = "Mở một video trước rồi mới nạp phụ đề."
            return
        }
        val start = (app.current?.loc ?: "").let { File(it).parentFile }?.takeIf { it.isDirectory }
        app.pick = PickReq("Chọn file phụ đề", dirs = false, exts = PickExt.subs, kind = "sub", start = start) { loadSubtitle(it) }
    }

    fun loadSubtitle(f: File) {
        if (app.current == null) {
            app.status = "Mở một video trước rồi mới nạp phụ đề."
            return
        }
        player.addSubtitleFile(f.absolutePath)
        app.ccOn = true
        app.status = "Đã nạp phụ đề ${f.name}"
    }

    // ---------------------------------------------------------------- tập trước / sau, lặp lại

    private fun indexInQueue(): Int = app.queue.indexOfFirst { it.key == app.current?.key }

    fun next() {
        val q = app.queue
        val i = indexInQueue()
        when {
            q.isEmpty() || i < 0 -> app.status = "Không có tập kế tiếp."
            i + 1 < q.size -> play(q[i + 1])
            app.repeat == "all" -> play(q[0])
            else -> app.status = "Đã là tập cuối trong thư mục."
        }
    }

    fun prev() {
        val q = app.queue
        val i = indexInQueue()
        when {
            q.isEmpty() || i < 0 -> app.status = "Không có tập trước."
            i > 0 -> play(q[i - 1])
            app.repeat == "all" -> play(q.last())
            else -> app.status = "Đã là tập đầu trong thư mục."
        }
    }

    /** VLC báo hết video. */
    fun onFinished() {
        val cur = app.current ?: return
        // link chia sẻ chưa lưu: PikPak cắt sau chừng 10 phút, VLC tưởng hết phim; đừng sang tập kế
        if (sharedNow && cur.durationSec > 0 && app.length in 1 until cur.durationSec * 1000 - 60_000) {
            Settings.setResume(cur.key, (app.length - 5000).coerceAtLeast(0))
            ended = true
            app.status = "PikPak chỉ cho xem một đoạn của link chia sẻ. Bấm Lưu và xem tiếp ở dưới danh sách để lưu vào PikPak của anh"
            return
        }
        Settings.removeResume(cur.key)
        ended = true // play() ở dưới đặt lại false
        if (app.sleepAtEnd) { sleepNow(); return }
        when {
            app.repeat == "one" -> play(cur)
            app.autoNext || app.repeat == "all" -> {
                val q = app.queue
                val i = indexInQueue()
                if (i >= 0 && i + 1 < q.size) play(q[i + 1])
                else if (app.repeat == "all" && q.isNotEmpty()) play(q[0])
            }
        }
    }

    fun setRepeat(mode: String) {
        app.repeat = mode
        Settings.putString("repeat", mode)
        app.status = when (mode) {
            "one" -> "Lặp lại một video"
            "all" -> "Lặp lại cả danh sách"
            else -> "Tắt lặp lại"
        }
    }

    fun toggleAutoNext() {
        app.autoNext = !app.autoNext
        Settings.putString("autoNext", if (app.autoNext) "1" else "0")
        app.status = if (app.autoNext) "Tự phát tập kế tiếp" else "Tắt tự phát tập kế tiếp"
    }

    // ---------------------------------------------------------------- âm thanh, hình, đóng

    fun mute() {
        app.muted = !app.muted
        player.setMute(app.muted)
        app.status = if (app.muted) "Đã tắt tiếng" else "Đã bật tiếng"
    }

    fun setAspect(a: String) {
        app.aspect = a
        if (!player.direct) player.setAspect(if (a == "auto" || a == "fill") null else a)
        app.status = "Tỉ lệ khung hình: " + when (a) {
            "auto" -> "tự động"
            "fill" -> "kéo giãn vừa khung"
            else -> a
        }
    }

    fun setSubTrack(id: Int, name: String) {
        player.setSpuTrack(id)
        app.ccOn = id != -1
        app.status = if (id == -1) "Đã tắt phụ đề" else "Phụ đề: $name"
    }

    fun setAudioTrack(id: Int, name: String) {
        player.setAudioTrack(id)
        app.status = "Âm thanh: $name"
        if (app.aiOn && aiSubs.mode != "subs") aiSubs.restart()
    }

    fun closeVideo() {
        openJob?.cancel()
        linkSeq++
        app.chapters = emptyList()
        abClear()
        ended = false
        lastClosed = app.current ?: lastClosed
        if (app.current == null) return
        saveResume()
        aiSubs.off()
        player.stop()
        app.current = null
        app.time = 0
        app.length = 0
        app.playing = false
        app.dragging = false
    }

    // ---------------------------------------------------------------- danh sách, sắp xếp, tìm nhanh

    fun toggleDetach() {
        app.libDetached = !app.libDetached
        app.libVisible = true
        Settings.putString("libDetached", if (app.libDetached) "1" else "0")
    }

    fun sortBy(key: String) {
        if (app.sortKey == key) app.sortAsc = !app.sortAsc else {
            app.sortKey = key
            app.sortAsc = key == "name"
        }
        Settings.putString("sortKey", app.sortKey)
        Settings.putString("sortAsc", if (app.sortAsc) "1" else "0")
    }

    fun palette() {
        if (!player.direct) {
            app.status = "Tìm nhanh chỉ có ở cách vẽ \"PlayerM vẽ hình\" (Sửa > Cài đặt)."
            return
        }
        app.paletteOpen = true
    }
}
