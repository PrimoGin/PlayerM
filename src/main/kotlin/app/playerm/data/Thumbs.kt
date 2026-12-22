package app.playerm.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Ảnh nhỏ và thời lượng cho thư viện. Phim trên máy và NAS: ffmpeg đi kèm đọc thời lượng rồi lấy một khung hình ở
 * khoảng 10% phim (tối đa phút thứ 5). PikPak: ảnh và thời lượng PikPak cho sẵn. Lưu ở %LOCALAPPDATA%\PlayerM\thumbs
 * (ảnh .jpg + thời lượng .txt), nhớ trong bộ nhớ khi đang chạy. Mỗi lúc làm tối đa 2 phim cho nhẹ máy và mạng NAS.
 */
object Thumbs {
    class Info(val image: ImageBitmap?, val durationSec: Long)

    private val dir = File(AppDirs.base, "thumbs").apply { mkdirs() }
    private val mem = object : LinkedHashMap<String, Info>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Info>?) = size > 300
    }
    private val gate = Semaphore(2)
    private val http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(10)).build()

    /** Tắt trong Cài đặt nếu NAS ở xa (Tailscale) và không muốn tốn mạng. */
    val enabled: Boolean get() = Settings.string("thumbs") != "0"

    private val VIDEO = setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "m2ts", "mts", "mpg", "mpeg", "3gp", "rmvb", "vob")

    fun wants(e: Entry): Boolean = when {
        e.dir || e.src == "web" -> false
        e.thumb.isNotEmpty() -> true
        // PikPak không có ảnh sẵn: không đọc phim qua mạng chỉ để lấy ảnh
        e.src == "pk" -> false
        else -> e.name.substringAfterLast('.', "").lowercase() in VIDEO
    }

    fun cached(e: Entry): Info? = synchronized(mem) { mem[e.key] }

    private fun ffmpeg(): String {
        val res = System.getProperty("compose.application.resources.dir")
        if (res != null) File(res, "subai/ffmpeg/ffmpeg.exe").takeIf { it.isFile }?.let { return it.absolutePath }
        return "ffmpeg"
    }

    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Lấy ảnh nhỏ và thời lượng (chạy nền). [url] = link ffmpeg đọc được (file, máy chủ nội bộ cho NAS). */
    suspend fun load(e: Entry, url: suspend () -> String): Info? {
        cached(e)?.let { return it }
        if (!enabled) return null
        return gate.withPermit {
            cached(e)?.let { return@withPermit it }
            withContext(Dispatchers.IO) {
                val id = sha1(e.key + "|" + e.size + "|" + e.mtime)
                val jpg = File(dir, "$id.jpg")
                val txt = File(dir, "$id.txt")
                var dur = e.durationSec.takeIf { it > 0 } ?: txt.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() ?: 0L
                if (jpg.isFile && jpg.length() == 0L) jpg.delete()
                // bản trước ghi "0" cả khi hỏng: coi như chưa lấy
                if (!jpg.isFile && dur <= 0) txt.delete()
                if (!jpg.isFile && !txt.isFile) runCatching {
                    if (e.thumb.isNotEmpty()) {
                        val r = http.send(HttpRequest.newBuilder(URI.create(e.thumb)).timeout(Duration.ofSeconds(20)).GET().build(),
                            HttpResponse.BodyHandlers.ofByteArray())
                        if (r.statusCode() / 100 == 2 && r.body().isNotEmpty()) jpg.writeBytes(r.body())
                    } else {
                        val u = url()
                        if (dur <= 0) dur = probe(u)
                        val at = if (dur > 0) minOf(dur / 10, 300L) else 3L
                        grab(u, at, jpg)
                    }
                    // chỉ nhớ khi lấy được gì đó: NAS rớt giữa chừng thì lần sau thử lại
                    if (dur > 0 || jpg.length() > 0) txt.writeText(dur.toString())
                }
                val img = jpg.takeIf { it.isFile && it.length() > 0 }?.let { f ->
                    runCatching { org.jetbrains.skia.Image.makeFromEncoded(f.readBytes()).toComposeImageBitmap() }.getOrNull()
                }
                val info = Info(img, dur)
                if (img != null || dur > 0) synchronized(mem) { mem[e.key] = info }
                info
            }
        }
    }

    /** Thời lượng (giây) từ dòng "Duration: 01:23:45.67" của ffmpeg. */
    private fun probe(url: String): Long {
        val p = ProcessBuilder(ffmpeg(), "-hide_banner", "-nostdin", "-i", url).redirectErrorStream(true).start()
        // hạn chờ phải chạy song song: ffmpeg treo (NAS rớt) thì readNBytes chặn mãi, kẹt luôn chỗ lấy ảnh
        kotlin.concurrent.thread(isDaemon = true, name = "thumb-timeout") {
            if (runCatching { p.waitFor(30, TimeUnit.SECONDS) }.getOrDefault(true) == false) p.destroyForcibly()
        }
        val out = p.inputStream.readNBytes(256 * 1024).toString(Charsets.UTF_8)
        val m = Regex("Duration: (\\d+):(\\d+):(\\d+)").find(out) ?: return 0
        val (h, mi, s) = m.destructured
        return h.toLong() * 3600 + mi.toLong() * 60 + s.toLong()
    }

    private fun grab(url: String, atSec: Long, out: File) {
        val p = ProcessBuilder(
            ffmpeg(), "-hide_banner", "-nostdin", "-loglevel", "error", "-ss", atSec.toString(), "-i", url,
            "-frames:v", "1", "-an", "-sn", "-vf", "scale=320:-2", "-q:v", "5", "-y", out.absolutePath,
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        if (!p.waitFor(40, TimeUnit.SECONDS)) {
            p.destroyForcibly()
            out.delete()
        }
    }

    // ---- ảnh xem trước trên thanh tua (HANDOFF mục 36)

    /** Chỉ phim trên máy và NAS: phim PikPak / link web thì mỗi ảnh là một lần tải qua mạng. */
    fun canPreview(e: Entry?): Boolean = e != null && !e.dir && (e.src == "local" || e.src == "nas") && Settings.string("seekPreview") != "0" &&
        e.name.substringAfterLast('.', "").lowercase() in VIDEO

    private val previews = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 240
    }

    /** Mốc ảnh gần [ms] nhất: phim dài thì các mốc thưa hơn (khoảng 200 mốc mỗi phim, cách nhau ít nhất 2 giây). */
    fun previewSlot(ms: Long, lengthMs: Long): Long {
        val step = (lengthMs / 200).coerceAtLeast(2000)
        return ms / step * step
    }

    fun previewCached(e: Entry, slotMs: Long): ImageBitmap? = synchronized(previews) { previews[e.key + "|" + slotMs] }

    /** Lấy khung hình chính (keyframe) gần [slotMs]; null nếu không lấy được. Huỷ coroutine thì tắt ffmpeg ngay. */
    suspend fun preview(e: Entry, slotMs: Long, url: suspend () -> String): ImageBitmap? {
        previewCached(e, slotMs)?.let { return it }
        val u = withContext(Dispatchers.IO) { url() }
        val f = withContext(Dispatchers.IO) { File.createTempFile("playerm-xem", ".jpg") }
        try {
            val p = withContext(Dispatchers.IO) {
                ProcessBuilder(
                    ffmpeg(), "-hide_banner", "-nostdin", "-loglevel", "error", "-noaccurate_seek", "-skip_frame", "nokey",
                    "-ss", String.format(java.util.Locale.ROOT, "%.3f", slotMs / 1000.0), "-i", u,
                    "-frames:v", "1", "-an", "-sn", "-vf", "scale=240:-2", "-q:v", "6", "-y", f.absolutePath,
                ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            }
            try {
                var waited = 0
                while (p.isAlive && waited < 8000) { kotlinx.coroutines.delay(25); waited += 25 }
            } finally {
                if (p.isAlive) p.destroyForcibly()
            }
            val img = withContext(Dispatchers.IO) {
                f.takeIf { it.length() > 0 }?.let { runCatching { org.jetbrains.skia.Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap() }.getOrNull() }
            }
            if (img != null) synchronized(previews) { previews[e.key + "|" + slotMs] = img }
            return img
        } finally {
            f.delete()
        }
    }

    /** Xoá ảnh đã lưu (Cài đặt). */
    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        synchronized(mem) { mem.clear() }
    }
}
