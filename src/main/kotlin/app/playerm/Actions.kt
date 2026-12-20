package app.playerm

import app.playerm.core.Web
import app.playerm.data.Entry
import app.playerm.data.Settings
import app.playerm.data.fmtTime
import app.playerm.player.VideoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.JFileChooser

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
        if (queue != null) app.queue = queue.filter { !it.dir }
        scope.launch {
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
                player.open(url, opts)
                app.status = if (start > 0) "Xem tiếp từ ${fmtTime(start)}" else ""
                aiSubs.onVideoChanged()
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                app.status = "Không mở được ${e.name}: ${ex.message ?: ex}"
            }
        }
    }

    /** Lưu vị trí xem dở của video đang phát (bỏ qua nếu mới xem đầu hoặc gần hết). */
    fun saveResume() {
        val key = app.current?.key ?: return
        val t = player.time()
        val len = player.length()
        if (t > 15_000 && len > 0 && t < len - 60_000) Settings.setResume(key, t) else Settings.removeResume(key)
    }

    fun toggle() { if (app.current != null) player.togglePlay() }

    fun seek(ms: Long) { if (app.current != null) player.seekBy(ms) }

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

    fun cc() {
        app.ccOn = !app.ccOn
        player.setSubtitlesOn(app.ccOn)
    }

    fun ai() { aiSubs.toggle() }

    fun lib() { app.libVisible = !app.libVisible }

    fun fs() { app.fullscreen = !app.fullscreen }

    fun openFile() {
        val d = FileDialog(frame(), "Mở video", FileDialog.LOAD)
        d.isVisible = true
        val name = d.file ?: return
        val f = File(d.directory, name)
        val e = Entry("local", f.name, f.absolutePath, false, f.length(), mtime = f.lastModified())
        scope.launch {
            val siblings = try {
                withContext(Dispatchers.IO) {
                    app.local.list(Entry("local", f.parentFile?.name ?: "", f.parent ?: "", true)).filter { !it.dir }
                }
            } catch (ex: Exception) {
                emptyList()
            }
            play(e, siblings.ifEmpty { listOf(e) })
        }
    }

    /** Mở link web (Ctrl+L, Ctrl+V, tab Link): lấy link phát (yt-dlp với trang web), nhớ vào Link gần đây, phát. */
    fun openLink(url: String, referer: String = "") {
        val u = url.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) {
            app.status = "Link phải bắt đầu bằng http:// hoặc https://"
            return
        }
        scope.launch {
            app.status = "Đang lấy link…"
            try {
                val r = withContext(Dispatchers.IO) {
                    app.web.remember(u, "", referer)
                    app.web.resolve(u, referer)
                }
                val title = r.title.ifBlank { Web.nameOf(u) }
                withContext(Dispatchers.IO) { app.web.remember(u, title, referer) }
                if (app.tab == "web") app.refresh()
                val e = Entry("web", title, u, false, durationSec = r.durationSec)
                play(e, listOf(e))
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
        val c = JFileChooser().apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = "Chọn thư mục phim"
        }
        if (c.showOpenDialog(frame()) != JFileChooser.APPROVE_OPTION) return
        val dir = c.selectedFile ?: return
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
        val d = FileDialog(frame(), "Chọn file phụ đề", FileDialog.LOAD)
        d.isVisible = true
        val name = d.file ?: return
        player.addSubtitleFile(File(d.directory, name).absolutePath)
        app.ccOn = true
        app.status = "Đã nạp phụ đề $name"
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
        Settings.removeResume(app.current?.key)
        val cur = app.current ?: return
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
        if (app.current == null) return
        saveResume()
        aiSubs.off()
        player.stop()
        app.current = null
        app.time = 0
        app.length = 0
        app.playing = false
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
