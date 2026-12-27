package app.playerm.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.Actions
import app.playerm.AiSubs
import app.playerm.AppState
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

/**
 * Bảng phụ đề AI: mọi lựa chọn hiện ra cùng lúc dưới dạng nút chọn (chip), chọn là áp dụng ngay.
 * Có dòng trạng thái trực tiếp, và báo khi mô hình / bộ dịch đang chọn chưa tải hoặc chưa có khoá.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AiPanel(app: AppState, actions: Actions, maxHeight: androidx.compose.ui.unit.Dp?, onClose: () -> Unit) {
    val ai = app.ai
    val scope = rememberCoroutineScope()
    // gói đã tải: id -> (ready, đang tải %, cỡ cần tải)
    var packs by remember { mutableStateOf<Map<String, Triple<Boolean, Int, Long>>>(emptyMap()) }
    var subAiErr by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    val hasKey = remember(tick) { Settings.secret("gemini").isNotEmpty() }
    val hasGroq = remember(tick) { Settings.secret("groq").isNotEmpty() }
    LaunchedEffect(Unit) { ai.loadGpus() }
    val conns = remember(tick) { SubAi.conns() }

    LaunchedEffect(tick) {
        while (true) {
            try {
                val j = withContext(Dispatchers.IO) { SubAi.get("/models", 30) }
                val a = j.optJSONArray("packs") ?: JSONArray()
                packs = (0 until a.length()).associate { i ->
                    val o = a.getJSONObject(i)
                    val pct = if (o.optBoolean("running") && o.optLong("total") > 0) (o.optLong("got") * 100 / o.optLong("total")).toInt() else -1
                    o.optString("id") to Triple(o.optBoolean("ready"), pct, o.optLong("download"))
                }
                // nghe tiếng đang chạy bằng card hay CPU (SubAI có thể đã tự về CPU)
                runCatching { withContext(Dispatchers.IO) { SubAi.get("/health", 10) } }.getOrNull()?.let { h ->
                    ai.asrDml = h.optBoolean("sherpaDml")
                    ai.asrRunning = h.optString("asrRunning")
                }
                subAiErr = ""
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                subAiErr = e.message ?: e.toString()
            }
            delay(if (packs.values.any { it.second >= 0 }) 800 else 3000)
        }
    }

    fun download(id: String) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { SubAi.post("/models/download", JSONObject().put("id", id)) } }
            tick++
        }
    }

    val pk = app.current?.src == "pk"
    Box(Modifier.width(420.dp)) {
        val scroll = rememberScrollState()
        Column((if (maxHeight == null) Modifier else Modifier.heightIn(max = maxHeight).verticalScroll(scroll)).padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = if (maxHeight == null) 8.dp else 16.dp)) {
            // ---- đầu: tên + công tắc
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Phụ đề AI", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    val st = when {
                        subAiErr.isNotEmpty() -> "SubAI chưa chạy: $subAiErr"
                        app.aiOn && ai.statusText.isNotEmpty() -> ai.statusText
                        app.aiOn -> "Đang bật"
                        app.current == null -> "Mở một video để bật"
                        else -> "Đang tắt · bấm Bật hoặc Alt+I"
                    }
                    Text(st, color = if (subAiErr.isNotEmpty()) Pal.accent else Pal.muted, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(10.dp))
                Toggle(app.aiOn, enabled = app.current != null) { actions.ai() }
                if (app.aiPanel) Text(
                    "✕", color = Pal.muted, fontSize = 14.sp,
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onClose).padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }

            // ---- làm gì
            Section("Làm gì")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Nghe tiếng phim", ai.mode == "hear") { ai.mode = "hear"; ai.changed(); if (!app.aiOn) ai.on() }
                Chip("Dịch phụ đề có sẵn…", ai.mode == "subs", enabled = app.current != null) { onClose(); app.dialog = Dlg.AiSubPick }
                if (pk) Chip("Phụ đề AI PikPak", ai.mode == "pikpak") { ai.mode = "pikpak"; ai.changed(); if (!app.aiOn) ai.on() }
            }

            // ---- mô hình nghe
            if (ai.mode == "hear") {
                Section("Mô hình nghe")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "auto" to "Tự chọn", "sensevoice" to "SenseVoice", "parakeet" to "Parakeet", "haas-ja" to "Haas-ja (Nhật)",
                        "cohere-nano" to "Cohere Nano", "qwen3-asr" to "Qwen3-ASR", "zipformer-vi" to "Zipformer tiếng Việt",
                    ).forEach { (id, label) ->
                        val packId = if (id == "auto") "sensevoice" else id
                        Chip(label, ai.asr == id, dot = packs[packId]?.first == false) { ai.asr = id; ai.changed() }
                    }
                    conns.filter { it.kind == "asr" }.forEach { c ->
                        Chip(c.title, ai.asr == "conn:" + c.id) { ai.asr = "conn:" + c.id; ai.changed() }
                    }
                }
                Hint(
                    when (ai.asr) {
                        "auto" -> "SenseVoice nhận tiếng phim, rồi tự chuyển: Parakeet (Anh, châu Âu), Haas-ja (Nhật), Moonshine (Nhật, Hàn, Trung, Việt khi xem PikPak) nếu đã tải.\nMoonshine có thể chậm hơn nếu nghe bằng card (GPU)."
                        "haas-ja" -> "Haas-ja: chỉ tiếng Nhật, chính xác hơn SenseVoice."
                        "qwen3-asr" -> "Qwen3-ASR: 30 thứ tiếng kể cả tiếng Việt, chịu nhạc nền, chậm hơn.\nCó thể chậm hơn nếu nghe bằng card (GPU)."
                        "cohere-nano" -> "Cohere Nano: Việt, Anh, Nhật, Hàn, Trung và 9 tiếng châu Âu, Ả Rập; tự nhận tiếng, nhanh hơn Qwen3-ASR nhiều. Mới thêm, đang thử; tốn khoảng 1,5 GB RAM, nghe bằng CPU."
                        "parakeet" -> "Parakeet: tiếng Anh và 24 tiếng châu Âu, chính xác hơn, chậm hơn."
                        "zipformer-vi" -> "Zipformer: chỉ phim nói tiếng Việt."
                        "sensevoice" -> "SenseVoice: không tự chuyển sang Parakeet."
                        else -> "Nghe bằng máy chủ AI trên máy."
                    },
                )
                val need = if (ai.asr.startsWith("conn:")) null else if (ai.asr == "auto") "sensevoice" else ai.asr
                if (need != null) NeedPack(need, packs, ::download)
                if (ai.asr == "auto") {
                    val extra = listOf("parakeet", "haas-ja").filter { packs[it]?.first == false }
                    if (extra.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Nên tải thêm: " + extra.joinToString(", ") { ai.asrLabel(it) }, color = Pal.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        PmButton("Mô hình…", { onClose(); app.dialog = Dlg.Models })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Lọc nhạc nền (DPDFNet)", color = Pal.text, fontSize = 13.sp)
                        Text(
                            if (packs["denoise"]?.first == false) "Chưa tải (10 MB) · lọc tiếng ồn, nhạc trước khi nghe" else "Lọc tiếng ồn, nhạc nền trước khi nghe",
                            color = Pal.muted, fontSize = 11.sp,
                        )
                    }
                    if (packs["denoise"]?.first == false) PmButton("Tải", { download("denoise") })
                    else Toggle(ai.denoise) { ai.denoise = !ai.denoise; ai.changed() }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Bắt giọng nhỏ (WhisperSeg)", color = Pal.text, fontSize = 13.sp)
                        Text(
                            if (packs["whisperseg"]?.first == false) "Chưa tải (119 MB) · phim tiếng Nhật nói nhỏ" else "Phim tiếng Nhật: bớt sót câu nói nhỏ, thì thầm",
                            color = Pal.muted, fontSize = 11.sp,
                        )
                    }
                    if (packs["whisperseg"]?.first == false) PmButton("Tải", { download("whisperseg") })
                    else Toggle(ai.softVoice) { ai.flipSoftVoice() }
                }
                // nghe tiếng mặc định bằng CPU; bằng card (DirectML, card chọn ở mục Card đồ hoạ) chỉ khi bật
                if (!ai.asr.startsWith("conn:")) {
                    if (ai.asrDml) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Nghe tiếng bằng card (thử)", color = Pal.text, fontSize = 13.sp)
                                Text("Tắt: nghe bằng CPU, đủ nhanh và chắc. Bật: dùng card chọn ở dưới", color = Pal.muted, fontSize = 11.sp)
                            }
                            Toggle(ai.asrOnCard) { ai.asrOnCard = !ai.asrOnCard; ai.changed() }
                        }
                        if (ai.asrOnCard) {
                            Section(if (ai.translator == "hy-mt3") "Card đồ hoạ (nghe + Hy-MT3)" else "Card đồ hoạ nghe tiếng")
                            GpuChips(ai)
                        }
                        if (ai.asrOnCard) Hint(
                            when {
                                ai.gpuCard == "cpu" -> "Card đồ hoạ đang để Chỉ CPU nên vẫn nghe bằng CPU."
                                ai.asrRunning == "card" -> "Đang nghe bằng card (DirectML). Mô hình nào không chạy được trên card thì tự về CPU."
                                ai.asrRunning == "cpu" -> "Mô hình này đang nghe bằng CPU (không chạy được trên card)."
                                else -> "Nghe bằng card (DirectML) khi bắt đầu nghe; đổi card thì SubAI mở lại."
                            },
                        )
                    }
                }
            }

            // ---- dịch
            Section("Dịch sang")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("vi" to "Tiếng Việt", "en" to "Tiếng Anh", "" to "Không dịch").forEach { (k, l) ->
                    Chip(l, ai.target == k) { ai.target = k; ai.changed() }
                }
            }
            if (ai.target.isNotEmpty() && ai.mode != "pikpak") {
                Section("Bộ dịch")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Gemini (mạng)", ai.translator == "gemini", dot = !hasKey) { ai.translator = "gemini"; ai.changed() }
                    Chip("Groq (mạng)", ai.translator == "groq", dot = !hasGroq) { ai.translator = "groq"; ai.changed() }
                    Chip("Hy-MT3 (trên máy)", ai.translator == "hy-mt3", dot = packs["hy-mt3"]?.first == false) { ai.translator = "hy-mt3"; ai.changed() }
                    conns.filter { it.kind == "mt" }.forEach { c ->
                        Chip(c.title, ai.translator == "conn:" + c.id) { ai.translator = "conn:" + c.id; ai.changed() }
                    }
                }
                when {
                    ai.translator == "gemini" && !hasKey -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Chưa có khoá Gemini", color = Pal.accent, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        PmButton("Nhập khoá", { onClose(); app.dialog = Dlg.Gemini })
                    }
                    ai.translator == "gemini" -> Hint("Gemini miễn phí theo khoá AI Studio, tự đổi mô hình khi hết lượt trong ngày; hết hẳn thì sang Groq (nếu có khoá), rồi Hy-MT3.")
                    ai.translator == "groq" && !hasGroq -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Chưa có khoá Groq", color = Pal.accent, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        PmButton("Nhập khoá", { onClose(); app.dialog = Dlg.Groq })
                    }
                    ai.translator == "groq" -> Hint("Groq dịch qua mạng (mặc định gpt-oss-120b), khoá miễn phí 100 lượt mỗi ngày; hết lượt thì sang Gemini (nếu có khoá), rồi Hy-MT3.")
                    ai.translator == "hy-mt3" -> {
                        Hint("Hy-MT3 dịch không cần mạng, chạy trên card đồ hoạ nếu có.")
                        NeedPack("hy-mt3", packs, ::download)
                        // chọn card đã hiện ở mục nghe khi đang nghe bằng card; không thì hiện ở đây
                        val shared = ai.mode == "hear" && !ai.asr.startsWith("conn:") && ai.asrDml && ai.asrOnCard
                        if (!shared) {
                            Section("Card chạy Hy-MT3")
                            GpuChips(ai)
                        }
                        if (ai.gpuRunning.isNotEmpty()) Hint("Hy-MT3 đang chạy bằng ${ai.gpuRunning}")
                        if (packs["llama-cuda"]?.first == false && ai.gpuCard != "cpu" && ai.gpus.any { it.vendor == "NVIDIA" }) {
                            val p = packs["llama-cuda"]
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                                Text(
                                    if (p != null && p.second >= 0) "Đang tải tăng tốc NVIDIA (CUDA) ${p.second}%"
                                    else "Card NVIDIA: tải thêm gói CUDA (~770 MB) cho nhanh hơn Vulkan",
                                    color = Pal.muted, fontSize = 11.sp, modifier = Modifier.weight(1f),
                                )
                                if (p == null || p.second < 0) PmButton("Tải", { download("llama-cuda") })
                            }
                        }
                    }
                }
            }

            // ---- hiện
            Section("Cách hiện")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("both" to "Gốc trên · dịch dưới", "trTop" to "Dịch trên · gốc dưới", "tr" to "Chỉ bản dịch", "orig" to "Chỉ tiếng gốc").forEach { (k, l) ->
                    Chip(l, ai.show == k) { ai.show = k; ai.changed(restart = false) }
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PmButton("Kiểu chữ…", { onClose(); app.dialog = Dlg.SubLook })
                PmButton("Danh sách câu", { onClose(); actions.cueList() }, on = app.cueList)
                if (ai.target == "vi" && ai.mode != "pikpak") PmButton("Tên riêng…", { onClose(); app.dialog = Dlg.NameTable }, enabled = app.current != null)
            }
            if (ai.mode == "hear") {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Dừng chờ phụ đề", color = Pal.text, fontSize = 13.sp)
                        Text("Mở phim hay tua tới chỗ chưa nghe: tạm dừng tới khi có câu đầu", color = Pal.muted, fontSize = 11.sp)
                    }
                    Toggle(ai.waitOnSeek) { ai.waitOnSeek = !ai.waitOnSeek; ai.changed(restart = false) }
                }
                if (ai.asr != "parakeet") Row(Modifier.padding(top = 8.dp)) {
                    PmButton("Nghe lại bằng Parakeet", { ai.asr = "parakeet"; ai.changed(); if (!app.aiOn) ai.on() }, enabled = app.current != null)
                }
            }

            HLine()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PmButton("Mô hình và máy chủ AI…", { onClose(); app.dialog = Dlg.Models })
                PmButton("Đo tốc độ nghe…", { onClose(); app.dialog = Dlg.AsrBench }, enabled = app.current != null)
                PmButton("Khoá Gemini…", { onClose(); app.dialog = Dlg.Gemini })
                PmButton("Khoá Groq…", { onClose(); app.dialog = Dlg.Groq })
            }
            Spacer(Modifier.height(8.dp))
            Text("Phụ đề thường", color = Pal.muted, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PmButton(if (app.ccOn) "Tắt phụ đề (CC)" else "Bật phụ đề (CC)", { actions.cc() })
                PmButton("Nạp phụ đề từ file…", { onClose(); actions.subtitleFile() })
                PmButton("Tìm trên mạng…", { onClose(); app.dialog = Dlg.SubCat }, enabled = app.current != null)
            }
        }
        if (maxHeight != null) Box(Modifier.matchParentSize()) { PmScrollbar(scroll) }
    }
}

@Composable
private fun Section(text: String) {
    Text(text, color = Pal.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Pal.muted, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 6.dp))
}

/** Gói [id] chưa tải: dòng báo + nút Tải (hoặc phần trăm khi đang tải). */
@Composable
private fun NeedPack(id: String, packs: Map<String, Triple<Boolean, Int, Long>>, download: (String) -> Unit) {
    val p = packs[id] ?: return
    if (p.first) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Text(
            if (p.second >= 0) "Đang tải mô hình… ${p.second}%" else "Chưa tải mô hình (${humanSize(p.third)})",
            color = Pal.accent, fontSize = 11.sp, modifier = Modifier.weight(1f),
        )
        if (p.second < 0) PmButton("Tải", { download(id) }, primary = true)
    }
}

/** Nút chọn tròn: viền tím + nền sáng khi đang chọn; chấm hồng = chưa tải / chưa có khoá. */
@Composable
private fun Chip(text: String, selected: Boolean, enabled: Boolean = true, dot: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(99.dp)
    Row(
        Modifier
            .clip(shape)
            .background(if (selected) Pal.surface2 else Pal.bg)
            .border(1.dp, if (selected) Pal.accent2 else Pal.line, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) Text("✓ ", color = Pal.accent2, fontSize = 12.sp)
        Text(text, color = if (enabled) (if (selected) Pal.text else Pal.text.copy(alpha = 0.85f)) else Pal.muted, fontSize = 12.sp)
        if (dot) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(6.dp).clip(CircleShape).background(Pal.accent))
        }
    }
}

/** Công tắc bật/tắt. */
@Composable
private fun Toggle(on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        Modifier
            .width(46.dp)
            .height(26.dp)
            .clip(shape)
            .background(if (on) Pal.accent else Pal.surface2)
            .border(1.dp, Pal.line, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(if (enabled) Color.White else Pal.muted))
    }
}

/** Chọn card: Tự động, từng card SubAI thấy, Chỉ CPU. Dùng chung cho nghe tiếng (DirectML) và Hy-MT3. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GpuChips(ai: AiSubs) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip(ai.gpuLabel("auto"), ai.gpuCard == "auto") { ai.gpuCard = "auto"; ai.changed() }
        ai.gpus.forEach { g -> Chip(ai.gpuChipLabel(g), ai.gpuCard == g.name) { ai.gpuCard = g.name; ai.changed() } }
        Chip("Chỉ CPU", ai.gpuCard == "cpu") { ai.gpuCard = "cpu"; ai.changed() }
    }
    if (ai.gpus.isEmpty()) Hint("Đang dò card…")
}
