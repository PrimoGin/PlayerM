package app.playerm.data

import app.playerm.core.Nas
import app.playerm.core.NasFs
import app.playerm.core.PikPakApi
import java.io.File
import java.io.IOException

/** Một mục trong thư viện: thư mục hoặc video, thuộc nguồn [src]. */
data class Entry(
    val src: String,
    val name: String,
    val loc: String,
    val dir: Boolean,
    val size: Long = 0,
    val durationSec: Long = 0,
    val nasId: String = "",
    val note: String = "",
    /** Thời điểm sửa (ms), 0 nếu không biết. */
    val mtime: Long = 0,
    /** Link ảnh nhỏ có sẵn (PikPak), "" nếu không có. */
    val thumb: String = "",
) {
    /** Khoá ổn định, dùng để nhớ vị trí xem dở. */
    val key: String get() = "$src:$nasId:$loc"
}

/** Nguồn phim: liệt kê thư mục và cho đường dẫn phát. Các hàm chạy chặn, gọi ở luồng nền. */
interface MediaSource {
    val id: String
    val label: String
    fun list(folder: Entry?): List<Entry>
    fun playUrl(e: Entry): String
    fun playOptions(e: Entry): List<String> = emptyList()
}

private val MEDIA_EXT = setOf(
    "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "m2ts", "mts", "mpg", "mpeg",
    "3gp", "ogv", "rmvb", "vob", "divx", "mp3", "flac", "m4a", "aac", "wav", "ogg", "opus",
)

fun isMedia(name: String) = name.substringAfterLast('.', "").lowercase() in MEDIA_EXT

class LocalSource : MediaSource {
    override val id = "local"
    override val label = "Trên máy"

    override fun list(folder: Entry?): List<Entry> {
        if (folder == null) {
            return Settings.folders().map { File(it) }.map {
                Entry(id, it.name.ifEmpty { it.path }, it.absolutePath, true, note = it.absolutePath)
            }
        }
        val files = File(folder.loc).listFiles() ?: throw IOException("Không đọc được thư mục ${folder.loc}")
        return files
            .filter { !it.isHidden && (it.isDirectory || isMedia(it.name)) }
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy(NaturalOrder) { it.name })
            .map { Entry(id, it.name, it.absolutePath, it.isDirectory, if (it.isFile) it.length() else 0, mtime = it.lastModified()) }
    }

    override fun playUrl(e: Entry) = e.loc
}

class NasSource : MediaSource {
    override val id = "nas"
    override val label = "NAS"

    override fun list(folder: Entry?): List<Entry> {
        if (folder == null) {
            return Nas.all().map {
                Entry(id, it.name.ifBlank { it.lan }, "", true, nasId = it.id, note = it.typeLabel() + " · " + it.lan)
            }
        }
        val n = Nas.get(folder.nasId) ?: throw IOException("Không tìm thấy NAS này. Có thể đã bị xoá.")
        return NasFs.list(n, folder.loc)
            .filter { it.dir || isMedia(it.name) }
            .sortedWith(compareBy<NasFs.Item> { !it.dir }.thenBy(NaturalOrder) { it.name })
            .map { Entry(id, it.name, it.path, it.dir, it.size, nasId = n.id, mtime = it.mtime) }
    }

    override fun playUrl(e: Entry) = StreamServer.url(e.nasId, e.loc)
}

/** Link chia sẻ PikPak (https://mypikpak.com/s/…). */
fun isPikPakShare(url: String) = Regex("(?i)^https?://([a-z0-9-]+\\.)*[a-z0-9-]*pikpak[a-z0-9-]*\\.[a-z]+/s/[A-Za-z0-9_-]+").containsMatchIn(url.trim())

class PikPakSource(private val api: PikPakApi) : MediaSource {
    override val id = "pk"
    override val label = "PikPak"

    val loggedIn: Boolean get() = api.isLoggedIn

    /** Link chia sẻ đã mở trong phiên này: mục của nó có nasId = "s:<mã>" (HANDOFF mục 52). */
    private val shares = java.util.concurrent.ConcurrentHashMap<String, PikPakApi.Share>()

    fun shareOf(e: Entry?): PikPakApi.Share? = e?.nasId?.takeIf { it.startsWith("s:") }?.let { shares[it.substring(2)] }

    /** Mở link chia sẻ: hỏi PikPak luôn để biết link còn dùng được, cần mật khẩu không. Trả thư mục gốc của link và các mục. */
    fun openShare(url: String, pass: String): Pair<Entry, List<Entry>> {
        if (!api.isLoggedIn) throw IOException("đăng nhập PikPak trước (tab PikPak › Đăng nhập)")
        val s = PikPakApi.Share.parse(url, pass) ?: throw IOException("không phải link chia sẻ PikPak")
        val items = api.shareList(s, "")
        shares[s.id] = s
        val root = Entry(id, "Link chia sẻ", "", true, nasId = "s:" + s.id)
        return root to entries(items, root.nasId)
    }

    private fun entries(l: List<PikPakApi.PFile>, nasId: String) = l
        .filter { it.isFolder || it.isVideo || it.isAudio }
        .map { Entry(id, it.name ?: "?", it.id, it.isFolder, it.size, it.durationSec, nasId = nasId, mtime = it.mtime, thumb = it.thumbnail ?: "") }

    override fun list(folder: Entry?): List<Entry> {
        if (!api.isLoggedIn) throw IOException("Chưa đăng nhập PikPak. Bấm Đăng nhập ở dưới, hoặc Sửa > Tài khoản PikPak…")
        val s = shareOf(folder)
        return if (s != null) entries(api.shareList(s, folder!!.loc), folder.nasId) else entries(api.list(folder?.loc ?: ""), "")
    }

    /** Thông tin file của [e], kèm link phát. */
    fun file(e: Entry): PikPakApi.PFile {
        if (!e.nasId.startsWith("s:")) return api.getFile(e.loc)
        val s = shareOf(e) ?: throw IOException("mở lại link chia sẻ của phim này trước")
        return api.shareFile(s, e.loc)
    }

    /** Lưu phim [e] của link chia sẻ vào PikPak của Sơn, trả mục mới. Có thể mất tới 90 giây. */
    fun saveShared(e: Entry): Entry {
        val s = shareOf(e) ?: throw IOException("mở lại link chia sẻ của phim này trước")
        return entries(listOf(api.saveFromShare(s, api.shareFile(s, e.loc))), "").firstOrNull() ?: throw IOException("PikPak lưu xong nhưng không trả phim")
    }

    override fun playUrl(e: Entry): String {
        val f = file(e)
        val url = if (f.hasOriginal()) f.originalLink() else f.bestLink(true)
        if (url.isNullOrEmpty()) throw IOException("PikPak chưa cho link phát của file này. Thử lại sau ít phút.")
        return url
    }

    override fun playOptions(e: Entry) = listOf(
        ":http-user-agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:129.0) Gecko/20100101 Firefox/129.0",
    )
}
