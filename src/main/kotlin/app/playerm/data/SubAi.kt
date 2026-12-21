package app.playerm.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Nối PlayerM với SubAI: chương trình riêng (app.playerm.subai.Server) chạy bằng Java đi kèm, nói chuyện qua HTTP
 * trên 127.0.0.1 với một mã ngẫu nhiên. SubAI tự tắt khi PlayerM đóng (stdin của nó hết). Chết giữa chừng thì lần
 * gọi sau mở lại. Mọi hàm chạy chặn: gọi ở luồng nền.
 */
object SubAi {
    private var proc: Process? = null
    private var port = 0
    private var token = ""
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    @Volatile var lastError = ""
        private set
    /** Card nghe tiếng SubAI đang mở với ("" = nghe bằng CPU). Đổi card thì mở lại SubAI (một onnxruntime/tiến trình). */
    private var runningAsrCard = ""
    /** Thư mục mô hình SubAI đang mở với. Đổi thư mục (hộp Mô hình) thì mở lại SubAI. */
    private var runningModels = ""

    /** Card chọn trong PlayerM nếu nghe được bằng card (có bản sherpa-dml và không chọn "Chỉ CPU"), không thì "". */
    private fun wantedAsrCard(): String {
        // nghe bằng card chỉ khi Sơn bật "Nghe tiếng bằng card"; mặc định CPU, card để cho Hy-MT3 (HANDOFF mục 26)
        if (Settings.string("aiAsrCard") != "1") return ""
        val card = Settings.string("aiGpuCard").ifEmpty { "auto" }
        if (card == "cpu") return ""
        return if (File(File(home(), "sherpa-dml"), "sherpa-onnx-jni.dll").isFile) card else ""
    }

    /** Thư mục chương trình đi kèm (ffmpeg, sherpa, llama-cpu, llama-vulkan) trong bản zip. */
    private fun home(): File {
        val res = System.getProperty("compose.application.resources.dir")
        if (res != null) return File(res, "subai")
        return File("build/subai-tools")
    }

    /** java/javaw của runtime đi kèm (CI chép vào runtime\bin), không thì java trong PATH. */
    private fun javaExe(): String {
        val bin = File(System.getProperty("java.home"), "bin")
        for (n in listOf("javaw.exe", "java.exe", "java")) {
            val f = File(bin, n)
            if (f.isFile) return f.absolutePath
        }
        return "java"
    }

    /** Thư mục chứa các jar của PlayerM (classpath cho SubAI). */
    private fun classPath(): String {
        val loc = File(SubAi::class.java.protectionDomain.codeSource.location.toURI())
        return if (loc.isDirectory) System.getProperty("java.class.path") else loc.parentFile.absolutePath + File.separator + "*"
    }

    /** Đang đổi thư mục mô hình (ModelsMove): không mở lại SubAI để nó khỏi giữ file đang chuyển. */
    @Volatile var hold = false

    @Synchronized
    fun ensure() {
        if (hold) throw IOException("Đang đổi thư mục mô hình, đợi chút rồi thử lại")
        val p = proc
        if (p != null && p.isAlive && port > 0) {
            if (runningAsrCard == wantedAsrCard() && runningModels == AppDirs.models().absolutePath) return
            stop() // đóng êm (SubAI tắt llama-server của nó) rồi mở lại với bộ nghe mới
        }
        start()
    }

    private var cleaned = false

    @Synchronized
    private fun start() {
        proc?.destroy()
        // lần đầu: tắt SubAI / llama-server cũ còn sót từ lần trước (HANDOFF mục 26)
        if (!cleaned) { cleaned = true; ProcGuard.cleanLeftovers() }
        val asrCard = wantedAsrCard()
        val cmd = mutableListOf(
            javaExe(), "-Xmx2g", "-Dfile.encoding=UTF-8", "-cp", classPath(), "app.playerm.subai.Server",
            "--data", AppDirs.base.absolutePath, "--home", home().absolutePath, "--watch-stdin",
            "--models", AppDirs.models().absolutePath,
        )
        if (asrCard.isNotEmpty()) cmd += "--asr-gpu"
        val pb = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD)
        // DLL của sherpa-onnx / onnxruntime tìm được nhau. Nghe bằng card: bản DirectML (sherpa-dml) và
        // PLAYERM_DML_ADAPTER = tên card chọn (bản sherpa-dml đã vá để chọn card theo tên; "auto" = card nhiều VRAM nhất).
        val sherpa = File(home(), if (asrCard.isNotEmpty()) "sherpa-dml" else "sherpa").absolutePath
        val env = pb.environment()
        if (asrCard.isNotEmpty()) env["PLAYERM_DML_ADAPTER"] = asrCard
        // bản sherpa-dml vá lần 2 ghi danh sách card và card DirectML thật sự dùng vào subai.log
        env["PLAYERM_DML_LOG"] = File(AppDirs.base, "subai.log").absolutePath
        val key = env.keys.firstOrNull { it.equals("PATH", ignoreCase = true) } ?: "PATH"
        env[key] = sherpa + File.pathSeparator + (env[key] ?: "")
        val p = pb.start()
        // vào Job Object: PlayerM thoát kiểu gì thì Windows cũng tắt SubAI và mọi thứ SubAI mở (llama-server, lượt đo)
        ProcGuard.adopt(p)
        val r = BufferedReader(InputStreamReader(p.inputStream, StandardCharsets.UTF_8))
        val line = runCatching { r.readLine() }.getOrNull()
        if (line == null || !line.startsWith("SUBAI ")) {
            p.destroyForcibly()
            lastError = "Không mở được SubAI (xem ${AppDirs.base}\\subai.log)"
            throw IOException(lastError)
        }
        val parts = line.split(" ")
        port = parts[1].toInt()
        token = parts[2]
        proc = p
        ProcGuard.remember(p)
        runningAsrCard = asrCard
        runningModels = AppDirs.models().absolutePath
        // đọc hết stdout còn lại để SubAI không bị nghẽn
        Thread({ runCatching { while (r.readLine() != null) Unit } }, "subai-stdout").apply { isDaemon = true }.start()
        lastError = ""
        runCatching { pushConnections() }
    }

    fun stop() {
        proc?.let {
            runCatching { it.outputStream.close() }
            if (!it.waitFor(3, TimeUnit.SECONDS)) {
                // SubAI không tự tắt kịp: tắt cả cây (llama-server, lượt đo) để không còn sót
                it.toHandle().descendants().forEach { d -> runCatching { d.destroyForcibly() } }
                it.destroyForcibly()
            }
        }
        proc = null
        ProcGuard.forget()
    }

    private fun call(timeoutSec: Long, make: () -> HttpRequest.Builder): JSONObject {
        ensure()
        val r = try {
            http.send(make().header("X-SubAI-Token", token).timeout(Duration.ofSeconds(timeoutSec)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        } catch (e: IOException) {
            // SubAI chết: mở lại một lần
            synchronized(this) { if (proc?.isAlive != true) port = 0 }
            throw IOException("SubAI không trả lời: ${e.message ?: e}")
        }
        val j = runCatching { JSONObject(r.body()) }.getOrElse { JSONObject() }
        if (r.statusCode() != 200) throw IOException(j.optString("error", "SubAI trả ${r.statusCode()}"))
        return j
    }

    fun get(path: String, timeoutSec: Long = 20): JSONObject =
        call(timeoutSec) { HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$path")).GET() }

    fun post(path: String, body: JSONObject = JSONObject(), timeoutSec: Long = 30): JSONObject =
        call(timeoutSec) {
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$path"))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
        }

    fun enc(s: String): String = URLEncoder.encode(s, StandardCharsets.UTF_8)

    // ------------------------------------------------------------------ kết nối máy chủ AI (lưu ở PlayerM)

    /** Một máy chủ AI trên máy theo chuẩn OpenAI (Ollama, LM Studio, llama-server, whisper server…). */
    data class Conn(
        val id: String,
        val title: String,
        /** "asr" (nghe) hoặc "mt" (dịch). */
        val kind: String,
        val baseUrl: String,
        val model: String,
        val apiKey: String = "",
    ) {
        fun json(withKey: Boolean = true) = JSONObject().put("id", id).put("title", title).put("kind", kind)
            .put("baseUrl", baseUrl).put("model", model).apply { if (withKey) put("apiKey", apiKey) }
    }

    fun conns(): List<Conn> {
        val a = runCatching { JSONArray(Settings.string("aiConns")) }.getOrElse { JSONArray() }
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Conn(o.optString("id"), o.optString("title"), o.optString("kind", "mt"), o.optString("baseUrl"),
                o.optString("model"), Settings.secret("aiConnKey." + o.optString("id")))
        }
    }

    /** Lưu danh sách (khoá API mã hoá DPAPI, tách riêng) và gửi sang SubAI. */
    fun saveConns(list: List<Conn>) {
        val a = JSONArray()
        list.forEach {
            a.put(it.json(withKey = false))
            Settings.putSecret("aiConnKey." + it.id, it.apiKey)
        }
        Settings.putString("aiConns", a.toString())
        runCatching { pushConnections() }
    }

    fun pushConnections() {
        val a = JSONArray()
        conns().forEach { a.put(it.json()) }
        post("/connections", JSONObject().put("list", a))
    }

    /** Thử kết nối: trả danh sách mô hình máy chủ báo. */
    fun test(c: Conn): List<String> {
        val j = post("/connections/test", JSONObject().put("conn", c.json()), 20)
        val a = j.optJSONArray("models") ?: JSONArray()
        return (0 until a.length()).map { a.optString(it) }
    }
}
