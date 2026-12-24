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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.AppState
import app.playerm.data.AppDirs
import app.playerm.data.ModelsMove
import app.playerm.data.Settings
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
import java.io.File

// ------------------------------------------------------------------ Mô hình và máy chủ AI

private data class PackRow(
    val id: String, val title: String, val kind: String, val use: String, val license: String,
    val languages: List<String>, val ready: Boolean, val running: Boolean, val got: Long, val total: Long,
    val onDisk: Long, val download: Long, val error: String, val builtIn: Boolean, val hidden: Boolean, val folder: String,
    val gpuNote: String = "",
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
            o.optBoolean("builtIn"), o.optBoolean("hidden"), o.optString("folder"), o.optString("gpuNote"),
        )
    }
}

/**
 * Thư mục mô hình: đường dẫn đang dùng, "Đổi thư mục…" (chọn thư mục, rồi hỏi chuyển mô hình đã tải sang hay để
 * nguyên), "Về mặc định". Đổi xong SubAI mở lại với thư mục mới (HANDOFF mục 25).
 */
@Composable
private fun ModelsFolder(app: AppState, changed: () -> Unit) {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val current = AppDirs.models().absolutePath // Cài đặt là chuẩn (SubAI có thể đang tắt lúc vừa đổi)
    val custom = Settings.string("modelsDir").isNotBlank()

    fun go(to: File, move: Boolean) {
        target = null
        busy = "Đang đổi thư mục…"
        note = ""
        scope.launch {
            try {
                note = withContext(Dispatchers.IO) { ModelsMove.change(to, move) { busy = it } }
                if (app.aiOn) app.ai.restart()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                note = "Không đổi được: ${e.message ?: e}"
            } finally {
                busy = ""
                changed()
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    Text("Thư mục mô hình", color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    Text(current + if (custom) "" else " (mặc định)", color = Pal.muted, fontSize = 11.sp)
    val t = target
    when {
        busy.isNotEmpty() -> NoteText(busy, Pal.accent2)
        t != null -> {
            NoteText("Đổi sang ${t.absolutePath}. Mô hình đã tải thì sao?")
            ButtonRow {
                PmButton("Chuyển mô hình sang", { go(t, true) }, primary = true)
                PmButton("Để nguyên (tải lại khi cần)", { go(t, false) })
                PmButton("Huỷ", { target = null })
            }
        }
        else -> ButtonRow {
            PmButton("Đổi thư mục…", {
                app.pick = PickReq("Chọn thư mục để mô hình", dirs = true, kind = "models", start = File(current).parentFile) { f ->
                    when {
                        f.canonicalFile == File(current).canonicalFile -> note = "Đang dùng thư mục này rồi."
                        ModelsMove.inside(f, File(current)) || ModelsMove.inside(File(current), f) ->
                            note = "Thư mục mới không được nằm trong thư mục cũ hay ngược lại."
                        else -> { note = ""; target = f }
                    }
                }
            })
            if (custom) PmButton("Về mặc định", { target = AppDirs.defaultModels })
        }
    }
    if (note.isNotEmpty()) NoteText(note, if (note.startsWith("Không")) Pal.accent else Pal.ok)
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
        ModelsFolder(app) { tick++ }
        ButtonRow {
            PmButton("Mở thư mục mô hình", {
                runCatching { Desktop.getDesktop().open(File(folder.ifEmpty { AppDirs.models().absolutePath }).apply { mkdirs() }) }
            })
            PmButton("Thêm gói từ file .json…", {
                app.pick = PickReq("Chọn file gói mô hình (.json)", dirs = false, exts = PickExt.json, kind = "pack") { pf -> scope.launch {
                    try {
                        val text = withContext(Dispatchers.IO) { pf.readText(Charsets.UTF_8) }
                        val r = withContext(Dispatchers.IO) { SubAi.post("/models/addPack", JSONObject().put("json", text)) }
                        app.status = "Đã thêm gói ${r.optString("id")}"
                        tick++
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        app.status = "Không thêm được gói: ${e.message ?: e}"
                    }
                } }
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
                    p.title + (when (p.kind) { "mt" -> " · dịch"; "runtime" -> " · tăng tốc"; "filter" -> " · lọc"; else -> " · nghe" }) + (if (!p.builtIn) " · gói thêm" else ""),
                    color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
                Text(p.use, color = Pal.muted, fontSize = 11.sp)
                if (p.gpuNote.isNotEmpty()) Text(p.gpuNote, color = Pal.accent, fontSize = 11.sp)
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
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf("") }
    fun pick(src: String, label: String = "") {
        if (busy.isNotEmpty()) return
        val e = app.current
        if (src.startsWith("web:")) {
            busy = "Đang tải ${label.removePrefix("Trên trang web: ")}…"
            err = ""
            scope.launch {
                try {
                    val f = ai.fetchChoice(src)
                    busy = ""
                    if (app.current === e) pick(f)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (ex: Exception) {
                    busy = ""
                    err = ex.message ?: ex.toString()
                }
            }
            return
        }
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
                        .clickable { pick(src, label) }.padding(10.dp),
                )
            }
        }
        if (busy.isNotEmpty()) NoteText(busy) else if (err.isNotEmpty() && !list.isNullOrEmpty()) NoteText("Lỗi: $err", Pal.accent)
        ButtonRow {
            PmButton("Chọn file phụ đề khác…", {
                app.pick = PickReq("Chọn file phụ đề", dirs = false, exts = PickExt.subs, kind = "sub") { pick(it.absolutePath) }
            })
            PmButton("Đóng", { app.dialog = null }, primary = true)
        }
    }
}

/** Chọn card cho nghe tiếng (DirectML) và Hy-MT3: Tự động, từng card SubAI thấy (ghi hãng), Chỉ CPU. */
@Composable
fun GpuChooser(app: AppState) {
    val ai = app.ai
    LaunchedEffect(Unit) { ai.loadGpus() }
    Spacer(Modifier.height(8.dp))
    Text("Card chạy Hy-MT3" + if (ai.asrDml) " (và nghe tiếng khi bật)" else "", color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    val opts = listOf("auto" to ai.gpuLabel("auto")) + ai.gpus.map { it.name to ai.gpuChipLabel(it) } + listOf("cpu" to "Chỉ CPU")
    opts.forEach { (k, label) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(ai.gpuCard == k, { ai.gpuCard = k; ai.changed() }, colors = RadioButtonDefaults.colors(selectedColor = Pal.accent, unselectedColor = Pal.muted))
            Text(label, color = Pal.text, fontSize = 13.sp, modifier = Modifier.clickable { ai.gpuCard = k; ai.changed() })
        }
    }
    NoteText(
        "Tự động: card rời mạnh nhất (NVIDIA, AMD, Intel Arc), không có thì CPU. Card tích hợp (Intel Iris/UHD) chạy được nhưng chậm. " +
            "Hy-MT3: card NVIDIA chạy bằng CUDA nếu đã tải gói \"Tăng tốc NVIDIA\", không thì Vulkan. " +
            if (ai.asrDml) "Nghe tiếng: mặc định bằng CPU; bật ô dưới thì dùng DirectML trên card đã chọn, mô hình nào không chạy được trên card thì tự về CPU." else "Nghe tiếng: bản này chạy bằng CPU.",
    )
    if (ai.asrDml) CheckRow(ai.asrOnCard, { ai.asrOnCard = it; ai.changed() }, "Nghe tiếng bằng card (thử)")
    if (ai.gpuRunning.isNotEmpty()) NoteText("Hy-MT3 đang chạy bằng ${ai.gpuRunning}", Pal.accent2)
    if (ai.asrRunning.isNotEmpty()) NoteText("Nghe tiếng đang chạy bằng " + (if (ai.asrRunning == "card") "card (DirectML)" else "CPU"), Pal.accent2)
}

// ------------------------------------------------------------------ Đo tốc độ nghe (card / CPU)

private fun secs(ms: Long): String = String.format(java.util.Locale("vi"), "%.1f giây", ms / 1000.0)

/**
 * Đo tốc độ nghe: SubAI đọc 30 giây tiếng từ chỗ đang xem, mỗi mô hình nghe đã tải nghe cùng các câu đó bằng card
 * (DirectML) rồi bằng CPU, hiện thời gian và cách nên dùng. Số đo cũng ghi vào subai.log.
 */
@Composable
fun AsrBenchDialog(app: AppState) {
    val ai = app.ai
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        // bản này có gói nghe bằng card không (bảng AI có thể chưa mở nên ai.asrDml chưa cập nhật)
        runCatching { withContext(Dispatchers.IO) { SubAi.get("/health", 15) } }.getOrNull()?.let { ai.asrDml = it.optBoolean("sherpaDml") }
    }
    LaunchedEffect(tick) {
        while (true) {
            try {
                st = withContext(Dispatchers.IO) { SubAi.get("/bench", 15) }
                err = ""
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                err = e.message ?: e.toString()
            }
            if (st?.optBoolean("running") != true) break
            delay(1000)
        }
    }

    val running = st?.optBoolean("running") == true
    PmDialog("Đo tốc độ nghe", 600.dp, 640.dp, { app.dialog = null }) {
        NoteText(
            "Đọc 30 giây tiếng từ chỗ đang xem, rồi cho từng mô hình nghe đã tải nghe cùng đoạn đó" +
                (if (ai.asrDml && ai.gpuCard != "cpu") ", một lần bằng card (DirectML) và một lần bằng CPU." else " bằng CPU.") +
                " Nên tắt phụ đề AI trong lúc đo để số đúng hơn. Mô hình lớn (Qwen3-ASR) đo mất vài phút.",
        )
        when {
            !ai.asrDml -> NoteText("Bản này chưa có gói nghe bằng card (sherpa-dml): chỉ đo được CPU.", Pal.accent)
            ai.gpuCard == "cpu" -> NoteText("Đang chọn Chỉ CPU: chọn một card trong mục Card đồ hoạ để đo cả card.", Pal.accent)
        }
        if (err.isNotEmpty()) NoteText("SubAI chưa trả lời: $err", Pal.accent)
        val s = st
        if (s != null) {
            val step = s.optString("step")
            if (step.isNotEmpty()) NoteText(step + (if (s.optString("error").isNotEmpty()) ": " + s.optString("error") else ""), if (s.optString("error").isNotEmpty()) Pal.accent else Pal.accent2)
            val measured = s.optLong("measuredMs")
            if (s.optInt("segments") > 0) NoteText(
                "Đoạn đo: ${secs(s.optLong("clipMs"))}, ${s.optInt("segments")} câu, ${secs(s.optLong("speechMs"))} tiếng nói" +
                    (if (s.optBoolean("card")) " · card: " + s.optString("cardName").ifEmpty { "tự chọn" } else ""),
            )
            val rows = s.optJSONArray("rows") ?: JSONArray()
            for (i in 0 until rows.length()) {
                val r = rows.getJSONObject(i)
                val runs = r.optJSONArray("runs") ?: JSONArray()
                val shape = RoundedCornerShape(6.dp)
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(shape).background(Pal.bg).border(1.dp, Pal.line, shape).padding(10.dp)) {
                    Text(r.optString("title"), color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    if (r.optString("gpuNote").isNotEmpty()) Text(r.optString("gpuNote"), color = Pal.accent, fontSize = 11.sp)
                    var cardMs = -1L
                    var cpuMs = -1L
                    var cardOk = false
                    for (k in 0 until runs.length()) {
                        val x = runs.getJSONObject(k)
                        val card = x.optString("how") == "card"
                        val who = if (card) "Card" else "CPU"
                        val hear = x.optLong("hearMs", -1)
                        val line = when {
                            x.optString("error").isNotEmpty() -> "$who: ${x.optString("error")}"
                            hear < 0 -> "$who: đang đo…"
                            card && x.optBoolean("fellBack") -> "$who: không chạy được trên card, đã về CPU · nghe mất ${secs(hear)}"
                            else -> "$who: nghe ${secs(measured)} tiếng mất ${secs(hear)}" +
                                (if (hear > 0 && measured > 0) String.format(java.util.Locale("vi"), " (nhanh gấp %.1f lần)", measured.toDouble() / hear) else "") +
                                " · mở ${secs(x.optLong("openMs"))} · lần đầu ${secs(x.optLong("firstMs"))}"
                        }
                        Text(line, color = Pal.text, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        if (x.optString("text").isNotEmpty()) Text(
                            "Nghe được: " + x.optString("text"), color = Pal.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (x.optString("error").isEmpty() && hear >= 0) {
                            if (card) { cardMs = hear; cardOk = !x.optBoolean("fellBack") } else cpuMs = hear
                        }
                    }
                    if (cardMs >= 0 && cpuMs >= 0) Text(
                        if (cardOk && cardMs < cpuMs) "Nên dùng card cho mô hình này" else "Nên dùng CPU cho mô hình này",
                        color = Pal.ok, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        ButtonRow {
            if (running) PmButton("Dừng", {
                scope.launch { runCatching { withContext(Dispatchers.IO) { SubAi.post("/bench/cancel") } } }
            })
            else PmButton("Bắt đầu đo", {
                scope.launch {
                    try {
                        val body = withContext(Dispatchers.IO) { ai.benchBody() } ?: throw IllegalStateException("mở một video trước")
                        withContext(Dispatchers.IO) { SubAi.post("/bench/start", body, 60) }
                        tick++
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        err = e.message ?: e.toString()
                    }
                }
            }, primary = true, enabled = app.current != null)
            PmButton("Đóng", { app.dialog = null })
        }
    }
}

