package app.playerm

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
    fun play(e: Entry) {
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

    fun ai() {
        app.status = "Phụ đề AI sẽ chạy từ đợt 2. Mô hình đã chọn: ${app.asrModel}."
    }

    fun lib() { app.libVisible = !app.libVisible }

    fun fs() { app.fullscreen = !app.fullscreen }

    fun openFile() {
        val d = FileDialog(frame(), "Mở video", FileDialog.LOAD)
        d.isVisible = true
        val name = d.file ?: return
        val f = File(d.directory, name)
        play(Entry("local", f.name, f.absolutePath, false, f.length()))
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
}
