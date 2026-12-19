package app.playerm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.RadioButton
import androidx.compose.material.RadioButtonDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.AppState
import app.playerm.data.AppDirs
import app.playerm.data.SubAi
import app.playerm.data.humanSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

// ------------------------------------------------------------------ Mô hình và máy chủ AI

private data class PackRow(
    val id: String, val title: String, val kind: String, val use: String, val license: String,
    val languages: List<String>, val ready: Boolean, val running: Boolean, val got: Long, val total: Long,
    val onDisk: Long, val download: Long, val error: String, val builtIn: Boolean, val hidden: Boolean, val folder: String,
)

private fun packs(j: JSONObject): List<PackRow> {
    val a = j.optJSONArray("packs") ?: JSONArray()
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        val langs = o.optJSONArray("languages") ?: JSONArray()
        PackRow(
            o.optString("id"), o.optString("title"), o.optString("kind"), o.optString("use"), o.optString("license"),
            (0 until langs.length()).map { langs.optString(it) }, o.optBoolean("ready"), o.optBoolean("running"),
            o.optLong("got"), o.optLong("total"), o.optLong("onDisk"), o.optLong("download"), o.optString("error"),
            o.optBoolean("builtIn"), o.optBoolean("hidden"), o.optString("folder"),
        )
    }
}

@Composable
fun ModelsDialog(app: AppState) {
    var rows by remember { mutableStateOf<List<PackRow>>(emptyList()) }
    var folder by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var conns by remember { mutableStateOf(SubAi.conns()) }
    var tick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val ai = app.ai

    LaunchedEffect(tick) {
        while (true) {
            try {
                val j = withContext(Dispatchers.IO) { SubAi.get("/models", 30) }
                rows = packs(j)
                folder = j.optString("folder")
                err = ""
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                err = e.message ?: e.toString()
            }
            delay(if (rows.any { it.running }) 700 else 2500)
        }
    }

    fun act(path: String, id: String) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { SubAi.post(path, JSONObject().put("id", id)) }
                tick++
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                app.status = "Lỗi: ${e.message ?: e}"
            }
        }
    }

    PmDialog("Phụ đề AI: mô hình và máy chủ AI", 660.dp, 700.dp, { app.dialog = null }) {
        if (err.isNotEmpty()) NoteText("SubAI chưa chạy được: $err", Pal.accent)
        Text("Gói mô hình", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        rows.filter { !it.hidden }.forEach { p -> PackCard(p, ::act) }
        val vad = rows.firstOrNull { it.id == "silero-vad" }
        if (vad != null) NoteText(
            "Silero VAD (cắt câu, ${humanSize(vad.download)}) tự tải kèm mô hình nghe. " + if (vad.ready) "Đã có." else "Chưa có.",
        )
        ButtonRow {
            PmButton("Mở thư mục mô hình", {
                runCatching { Desktop.getDesktop().open(File(folder.ifEmpty { File(AppDirs.base, "models").absolutePath }).apply { mkdirs() }) }
            })
            PmButton("Thêm gói từ file .json…", {
                val d = FileDialog(null as Frame?, "Chọn file gói mô hình (.json)", FileDialog.LOAD)
                d.isVisible = true
                val name = d.file
                if (name != null) scope.launch {
                    try {
                        val text = withContext(Dispatchers.IO) { File(d.directory, name).readText(Charsets.UTF_8) }
                        val r = withContext(Dispatchers.IO) { SubAi.post("/models/addPack", JSONObject().put("json", text)) }
                        app.status = "Đã thêm gói ${r.optString("id")}"
                        tick++
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        app.status = "Không thêm được gói: ${e.message ?: e}"
                    }
                }
            })
        }
        GpuChooser(app)

        HLine()
        Text("Máy chủ AI trên máy (chuẩn OpenAI)", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        NoteText("Ollama, LM Studio, llama-server, whisper server… đang chạy trên máy này. Kiểu “nghe” gọi /v1/audio/transcriptions, kiểu “dịch” gọi /v1/chat/completions.")
        if (conns.isEmpty()) NoteText("Chưa có máy chủ nào.")
        conns.forEach { c ->
            val shape = RoundedCornerShape(6.dp)
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(shape).background(Pal.bg).border(1.dp, Pal.line, shape).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(c.title, color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text((if (c.kind == "asr") "Nghe" else "Dịch") + " · ${c.baseUrl} · ${c.model.ifEmpty { "(mô hình mặc định)" }}", color = Pal.muted, fontSize = 11.sp)
                }
                PmButton("Sửa", { app.dialog = Dlg.ConnEdit(c) })
                Spacer(Modifier.width(6.dp))
                PmButton("Xoá", {
                    val left = SubAi.conns().filter { it.id != c.id }
                    scope.launch(Dispatchers.IO) { SubAi.saveConns(left) }
                    conns = left
                    if (ai.asr == "conn:" + c.id) { ai.asr = "auto"; ai.changed() }
                    if (ai.translator == "conn:" + c.id) { ai.translator = "gemini"; ai.changed() }
                })
            }
        }
        ButtonRow {
            PmButton("Thêm máy chủ…", { app.dialog = Dlg.ConnEdit(null) })
            PmButton("Đóng", { app.dialog = null }, primary = true)
        }
    }
}

@Composable
private fun PackCard(p: PackRow, act: (String, String) -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(shape).background(Pal.bg).border(1.dp, if (p.ready) Pal.accent2 else Pal.line, shape).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    p.title + (when (p.kind) { "mt" -> " · dịch"; "runtime" -> " · tăng tốc"; else -> " · nghe" }) + (if (!p.builtIn) " · gói thêm" else ""),
                    color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
                Text(p.use, color = Pal.muted, fontSize = 11.sp)
            }
            when {
                p.running -> PmButton("Dừng", { act("/models/cancel", p.id) })
                !p.ready -> PmButton("Tải", { act("/models/download", p.id) }, primary = true)
            }
            if (p.onDisk > 0 && !p.running) {
                Spacer(Modifier.width(6.dp))
                PmButton("Xoá", { act("/models/delete", p.id) })
            }
            if (!p.builtIn) {
                Spacer(Modifier.width(6.dp))
                PmButton("Bỏ gói", { act("/models/removePack", p.id) })
            }
        }
        val state = when {
            p.running && p.total > 0 -> "Đang tải ${humanSize(p.got)} / ${humanSize(p.total)}"
            p.running -> "Đang tải…"
            p.ready -> "Đã có · ${humanSize(p.onDisk)}"
            p.error.isNotEmpty() -> "Lỗi: ${p.error}"
            else -> "Chưa tải · cần tải ${humanSize(p.download)}"
        }
        Text(state, color = if (p.ready) Pal.ok else if (p.error.isNotEmpty() && !p.running) Pal.accent else Pal.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        if (p.running && p.total > 0) {
            val frac = (p.got.toFloat() / p.total).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Pal.surface2)) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Pal.accent))
            }
        }
        if (p.languages.isNotEmpty() && p.languages.size <= 30) Text("Tiếng: " + p.languages.joinToString(", "), color = Pal.muted, fontSize = 10.sp)
        if (p.license.isNotEmpty()) Text("Giấy phép: " + p.license, color = Pal.muted, fontSize = 10.sp)
    }
}

// ------------------------------------------------------------------ Sửa / thêm máy chủ AI

@Composable
fun ConnEditDialog(app: AppState, conn: SubAi.Conn?) {
    var title by remember { mutableStateOf(conn?.title ?: "") }
    var kind by remember { mutableStateOf(conn?.kind ?: "mt") }
    var base by remember { mutableStateOf(conn?.baseUrl ?: "http://127.0.0.1:11434") }
    var model by remember { mutableStateOf(conn?.model ?: "") }
    var key by remember { mutableStateOf(conn?.apiKey ?: "") }
    var found by remember { mutableStateOf<List<String>>(emptyList()) }
    var info by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun current() = SubAi.Conn(conn?.id ?: ("c" + System.currentTimeMillis().toString(36)), title.trim().ifEmpty { base }, kind, base.trim(), model.trim(), key.trim())

    PmDialog(if (conn == null) "Thêm máy chủ AI" else "Sửa máy chủ AI", 540.dp, 620.dp, { app.dialog = Dlg.Models }) {
        LabeledField("Tên", title, { title = it }, placeholder = "Ví dụ: Ollama Qwen")
        Text("Dùng để", color = Pal.muted, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf("mt" to "Dịch phụ đề", "asr" to "Nghe tiếng phim").forEach { (k, l) ->
                RadioButton(kind == k, { kind = k }, colors = RadioButtonDefaults.colors(selectedColor = Pal.accent, unselectedColor = Pal.muted))
                Text(l, color = Pal.text, fontSize = 13.sp, modifier = Modifier.clickable { kind = k }.padding(end = 14.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        LabeledField("Địa chỉ", base, { base = it }, placeholder = "http://127.0.0.1:11434")
        NoteText("Ollama: cổng 11434 · LM Studio: 1234 · llama-server: 8080.")
        LabeledField("Mô hình", model, { model = it }, placeholder = if (kind == "asr") "whisper-1" else "qwen2.5:7b")
        if (found.isNotEmpty()) {
            Text("Máy chủ có (bấm để chọn):", color = Pal.muted, fontSize = 12.sp)
            found.take(30).forEach { m ->
                Text(m, color = if (m == model) Pal.accent2 else Pal.text, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().clickable { model = m }.padding(vertical = 3.dp, horizontal = 6.dp))
            }
        }
        LabeledField("Khoá API (nếu máy chủ cần)", key, { key = it }, password = true)
        if (info.isNotEmpty()) NoteText(info, if (info.startsWith("Lỗi")) Pal.accent else Pal.ok)
        ButtonRow {
            PmButton("Thử kết nối", {
                info = "Đang thử…"
                scope.launch {
                    try {
                        found = withContext(Dispatchers.IO) { SubAi.test(current()) }
                        info = "Nối được · ${found.size} mô hình"
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        info = "Lỗi: ${e.message ?: e}"
                    }
                }
            })
            PmButton("Huỷ", { app.dialog = Dlg.Models })
            PmButton("Lưu", {
                val c = current()
                val list = SubAi.conns().filter { it.id != c.id } + c
                scope.launch(Dispatchers.IO) { runCatching { SubAi.saveConns(list) } }
                app.dialog = Dlg.Models
            }, primary = true, enabled = base.isNotBlank())
        }
    }
}

// ------------------------------------------------------------------ Chọn phụ đề có sẵn để dịch

@Composable
fun AiSubPickDialog(app: AppState) {
    var items by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var err by remember { mutableStateOf("") }
    val ai = app.ai
    LaunchedEffect(Unit) {
        items = try {
            ai.subChoices()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            err = e.message ?: e.toString()
            emptyList()
        }
    }
    fun pick(src: String) {
        ai.subSource = src
        ai.mode = "subs"
        if (ai.target.isEmpty()) ai.target = "vi"
        ai.save()
        app.dialog = null
        if (app.aiOn) ai.restart() else ai.on()
    }
    PmDialog("Dịch phụ đề có sẵn", 520.dp, 460.dp, { app.dialog = null }) {
        NoteText("Chọn phụ đề để dịch sang " + (if (ai.target == "en") "tiếng Anh" else "tiếng Việt") + " bằng " + ai.mtLabel() + ". Phụ đề gốc của VLC tạm tắt để không hiện hai lần.")
        val list = items
        when {
            list == null -> NoteText("Đang tìm phụ đề trong phim…")
            list.isEmpty() -> NoteText(if (err.isNotEmpty()) "Lỗi: $err" else "Không thấy phụ đề chữ trong phim hay file bên cạnh.")
            else -> list.forEach { (src, label) ->
                val shape = RoundedCornerShape(6.dp)
                Text(
                    label, color = Pal.text, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(shape).background(Pal.bg).border(1.dp, Pal.line, shape)
                        .clickable { pick(src) }.padding(10.dp),
                )
            }
        }
        ButtonRow {
            PmButton("Chọn file phụ đề khác…", {
                val d = FileDialog(null as Frame?, "Chọn file phụ đề", FileDialog.LOAD)
                d.isVisible = true
                val name = d.file
                if (name != null) pick(File(d.directory, name).absolutePath)
            })
            PmButton("Đóng", { app.dialog = null }, primary = true)
        }
    }
}

/** Chọn card đồ hoạ cho Hy-MT3 (3 chế độ) và hiện card SubAI thấy được. */
@Composable
fun GpuChooser(app: AppState) {
    val ai = app.ai
    var cards by remember { mutableStateOf("Đang dò card…") }
    LaunchedEffect(Unit) {
        cards = try {
            val j = withContext(Dispatchers.IO) { SubAi.get("/gpu", 90) }
            val a = j.optJSONArray("devices") ?: JSONArray()
            val names = (0 until a.length()).map { a.getJSONObject(it).optString("name") }.distinct()
            val run = j.optString("running")
            (if (names.isEmpty()) "Không thấy card đồ hoạ nào (Hy-MT3 sẽ chạy bằng CPU)" else "Card: " + names.joinToString(", ")) +
                if (run.isNotEmpty()) " · Hy-MT3 đang chạy bằng $run" else ""
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            "Chưa dò được card: ${e.message ?: e}"
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("Card đồ hoạ cho Hy-MT3", color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    Row(verticalAlignment = Alignment.CenterVertically) {
        listOf("auto", "on", "off").forEach { k ->
            RadioButton(ai.gpuMode == k, { ai.gpuMode = k; ai.changed() }, colors = RadioButtonDefaults.colors(selectedColor = Pal.accent, unselectedColor = Pal.muted))
            Text(ai.gpuLabel(k), color = Pal.text, fontSize = 13.sp, modifier = Modifier.clickable { ai.gpuMode = k; ai.changed() }.padding(end = 12.dp))
        }
    }
    NoteText(
        "Tự động: có card thì dùng, lỗi thì chạy CPU. Chỉ dùng card: lỗi thì báo. Chỉ CPU: nhường card cho phim, game. " +
            "Thứ tự thử: CUDA (gói \"Tăng tốc NVIDIA\", tải thêm) → Vulkan (có sẵn) → CPU. Nghe tiếng luôn chạy bằng CPU.",
    )
    NoteText(cards, Pal.accent2)
}
