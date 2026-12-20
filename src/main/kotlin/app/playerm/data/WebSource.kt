package app.playerm.data

import app.playerm.core.Web
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Link web (tab "Link"): link video trực tiếp, link HLS (đi qua proxy HLS của PlayerM để VLC phát được cả luồng có
 * đầu giả, có khoá AES, cần Referer/Cookie), và link trang (YouTube…) qua yt-dlp đi kèm. Nhớ 20 link gần đây.
 */
class WebSource : MediaSource {
    override val id = "web"
    override val label = "Link"

    private val resolved = ConcurrentHashMap<String, Web.Resolved>()

    /** yt-dlp.exe đi kèm (app/resources/subai/ytdlp). */
    private fun ytdlp(): File? {
        val res = System.getProperty("compose.application.resources.dir") ?: return null
        return File(res, "subai/ytdlp/yt-dlp.exe").takeIf { it.isFile }
    }

    override fun list(folder: Entry?): List<Entry> = recent().map { (url, title, at) ->
        Entry("web", title.ifEmpty { Web.nameOf(url) }, url, dir = false, mtime = at, note = hostOf(url))
    }

    private fun hostOf(url: String) = runCatching { java.net.URI(url).host ?: "" }.getOrDefault("")

    /** Lấy link phát (yt-dlp với trang web). Nhớ 1 giờ: link YouTube hết hạn sau vài giờ. */
    fun resolve(url: String, referer: String = ""): Web.Resolved {
        resolved[url]?.let { if (System.currentTimeMillis() - it.at < 3_600_000) return it }
        val h = LinkedHashMap<String, String>()
        if (referer.isNotBlank()) h["Referer"] = referer.trim()
        val r = Web.resolve(url, h, ytdlp())
        resolved[url] = r
        return r
    }

    fun referer(url: String): String = recentJson().let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("url") == url }?.optString("referer").orEmpty()
    }

    override fun playUrl(e: Entry): String {
        val r = resolve(e.loc, referer(e.loc))
        // HLS luôn qua proxy (giải mã, cắt đầu giả, giữ header); link thường cần Cookie cũng không qua được VLC → proxy không làm
        return if (r.hls) StreamServer.hls(r.video, r.headers) else r.video
    }

    override fun playOptions(e: Entry): List<String> {
        val r = resolved[e.loc] ?: return emptyList()
        val out = ArrayList<String>()
        if (!r.hls) {
            r.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.let { out += ":http-user-agent=${it.value}" }
            r.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.let { out += ":http-referrer=${it.value}" }
        }
        // YouTube…: hình và tiếng là hai luồng riêng → VLC phát tiếng kèm (input-slave)
        if (r.audio.isNotEmpty()) {
            val a = if (r.audioHls) StreamServer.hls(r.audio, r.headers) else r.audio
            out += ":input-slave=$a"
        }
        return out
    }

    // ------------------------------------------------------------------ link gần đây

    private fun recentJson(): JSONArray = runCatching { JSONArray(Settings.string("webRecent")) }.getOrElse { JSONArray() }

    /** (link, tên, lúc mở) — mới nhất trước. */
    fun recent(): List<Triple<String, String, Long>> {
        val a = recentJson()
        return (0 until a.length()).map { a.getJSONObject(it) }.map { Triple(it.optString("url"), it.optString("title"), it.optLong("at")) }
    }

    fun remember(url: String, title: String, referer: String = "") {
        val a = recentJson()
        val keep = JSONArray()
        keep.put(JSONObject().put("url", url).put("title", title).put("at", System.currentTimeMillis()).put("referer", referer))
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            if (o.optString("url") != url && keep.length() < 20) keep.put(o)
        }
        Settings.putString("webRecent", keep.toString())
    }

    fun forget(url: String) {
        val a = recentJson()
        val keep = JSONArray()
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("url") != url) keep.put(a.getJSONObject(i))
        Settings.putString("webRecent", keep.toString())
    }

    /** Cho phụ đề AI: link gốc của tiếng (không qua proxy), header, HLS hay không. */
    fun forSubAi(url: String): Triple<String, Map<String, String>, Boolean>? {
        val r = resolved[url] ?: return null
        return if (r.audio.isNotEmpty()) Triple(r.audio, r.headers, r.audioHls) else Triple(r.video, r.headers, r.hls)
    }
}
