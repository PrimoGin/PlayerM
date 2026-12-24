package app.playerm.data

import app.playerm.core.Web
import app.playerm.core.WebSubs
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

    /**
     * yt-dlp.exe: gói "ytdlp" SubAI tải về <dữ liệu>/models/ytdlp lần đầu mở link trang web (từ build-22); bản cũ có
     * yt-dlp đi kèm (app/resources/subai/ytdlp) thì vẫn dùng.
     */
    private fun ytdlp(): File? {
        val pack = File(AppDirs.models(), "ytdlp")
        val exe = File(pack, "yt-dlp.exe")
        if (exe.isFile && File(pack, "yt-dlp.exe.ok").isFile && File(pack, "deno-x86_64-pc-windows-msvc.zip.unzipped").isFile) return exe
        val res = System.getProperty("compose.application.resources.dir") ?: return null
        return File(res, "subai/ytdlp/yt-dlp.exe").takeIf { it.isFile }
    }

    /** Tải gói yt-dlp + deno qua SubAI (lần đầu, khoảng 70 MB), báo tiến độ qua [status]; đợi tới khi xong hoặc lỗi. */
    private fun fetchYtdlp(status: (String) -> Unit) {
        status("Lần đầu mở link trang web: đang tải yt-dlp và deno (khoảng 70 MB)…")
        SubAi.post("/models/download", JSONObject().put("id", "ytdlp"))
        val until = System.currentTimeMillis() + 15 * 60_000L
        while (System.currentTimeMillis() < until) {
            Thread.sleep(1000)
            val a = SubAi.get("/models", 30).optJSONArray("packs") ?: JSONArray()
            val p = (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("id") == "ytdlp" }
                ?: throw java.io.IOException("bản này không có gói yt-dlp")
            if (p.optBoolean("ready")) return
            if (p.optBoolean("running")) {
                val got = p.optLong("got")
                val total = p.optLong("total")
                if (total > 0) status("Đang tải yt-dlp và deno: ${got * 100 / total}%")
            } else if (p.optString("error").isNotEmpty()) {
                throw java.io.IOException("không tải được yt-dlp: " + p.optString("error"))
            }
        }
        throw java.io.IOException("tải yt-dlp quá lâu")
    }

    override fun list(folder: Entry?): List<Entry> = recent().map { (url, title, at) ->
        Entry("web", title.ifEmpty { Web.nameOf(url) }, url, dir = false, mtime = at, note = hostOf(url))
    }

    private fun hostOf(url: String) = runCatching { java.net.URI(url).host ?: "" }.getOrDefault("")

    /** Lấy link phát (yt-dlp với trang web). Nhớ 1 giờ: link YouTube hết hạn sau vài giờ. */
    fun resolve(url: String, referer: String = "", status: (String) -> Unit = {}): Web.Resolved {
        resolved[url]?.let { if (System.currentTimeMillis() - it.at < 3_600_000) return it }
        val h = LinkedHashMap<String, String>()
        if (referer.isNotBlank()) h["Referer"] = referer.trim()
        val r = try {
            Web.resolve(url, h, ytdlp())
        } catch (e: Web.NeedYtdlp) {
            fetchYtdlp(status)
            status("Đang lấy link…")
            Web.resolve(url, h, ytdlp())
        }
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

    /** Phụ đề và chương trang web có sẵn cho link đã mở (YouTube…). */
    fun subs(url: String): List<WebSubs.Sub> = resolved[url]?.subs ?: emptyList()

    fun chapters(url: String): List<WebSubs.Chapter> = resolved[url]?.chapters ?: emptyList()

    /** Tải phụ đề [s] về máy, trả file. Chạy chặn. */
    fun fetchSub(url: String, s: WebSubs.Sub): File {
        val dir = File(AppDirs.base, "websubs")
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 14 * 86_400_000L }?.forEach { it.delete() }
        return WebSubs.fetch(s, url, resolved[url]?.headers ?: emptyMap(), dir)
    }

    /** Cho phụ đề AI: link gốc của tiếng (không qua proxy), header, HLS hay không. */
    fun forSubAi(url: String): Triple<String, Map<String, String>, Boolean>? {
        val r = resolved[url] ?: return null
        return if (r.audio.isNotEmpty()) Triple(r.audio, r.headers, r.audioHls) else Triple(r.video, r.headers, r.hls)
    }
}
