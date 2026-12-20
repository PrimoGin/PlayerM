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

class PikPakSource(private val api: PikPakApi) : MediaSource {
    override val id = "pk"
    override val label = "PikPak"

    override fun list(folder: Entry?): List<Entry> {
        if (!api.isLoggedIn) throw IOException("Chưa đăng nhập PikPak. Bấm Đăng nhập ở dưới, hoặc Sửa > Tài khoản PikPak…")
        return api.list(folder?.loc ?: "")
            .filter { it.isFolder || it.isVideo || it.isAudio }
            .map { Entry(id, it.name ?: "?", it.id, it.isFolder, it.size, it.durationSec, mtime = it.mtime, thumb = it.thumbnail ?: "") }
    }

    override fun playUrl(e: Entry): String {
        val f = api.getFile(e.loc)
        val url = if (f.hasOriginal()) f.originalLink() else f.bestLink(true)
        if (url.isNullOrEmpty()) throw IOException("PikPak chưa cho link phát của file này. Thử lại sau ít phút.")
        return url
    }

    override fun playOptions(e: Entry) = listOf(
        ":http-user-agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:129.0) Gecko/20100101 Firefox/129.0",
    )
}
