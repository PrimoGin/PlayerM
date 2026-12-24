package app.playerm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import app.playerm.core.SubCat
import app.playerm.data.AppDirs
import app.playerm.data.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Tìm phụ đề trên SubtitleCat: gõ tên hoặc mã phim, chọn bản, chọn tiếng. Bản không phải tiếng Việt thì dịch được bằng AI. */
@Composable
fun SubCatDialog(app: AppState) {
    val film = remember { app.current }
    if (film == null) { app.dialog = null; return }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(SubCat.guess(film.name)) }
    var results by remember { mutableStateOf<List<SubCat.Result>?>(null) }
    var picked by remember { mutableStateOf<SubCat.Result?>(null) }
    var langs by remember { mutableStateOf<List<SubCat.Lang>>(emptyList()) }
    var busy by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var used by remember { mutableStateOf(Settings.subFile(film.key).let { it.isNotEmpty() && File(it).isFile }) }
    val job = remember { arrayOfNulls<Job>(1) }

    fun run(what: String, block: suspend () -> Unit) {
        job[0]?.cancel()
        busy = what
        err = ""
        job[0] = scope.launch {
            try {
                block()
                busy = ""
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                busy = ""
                err = e.message ?: e.toString()
            }
        }
    }
    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        picked = null
        results = null
        run("Đang tìm \"$q\"…") { results = withContext(Dispatchers.IO) { SubCat.search(q) } }
    }
    fun open(r: SubCat.Result) = run("Đang đọc các tiếng có sẵn…") {
        val l = withContext(Dispatchers.IO) { SubCat.languages(r.url) }
        langs = l
        picked = r
    }
    fun take(l: SubCat.Lang, translate: Boolean) = run("Đang tải ${l.label}…") {
        val f = withContext(Dispatchers.IO) { SubCat.download(l, File(AppDirs.base, "subs")) }
        app.actions.useFoundSub(film, f, l.label)
        app.dialog = null
        if (translate && app.current?.key == film.key) app.ai.translateSub(f.absolutePath)
    }
    LaunchedEffect(Unit) { search() }

    PmDialog("Tìm phụ đề trên mạng", 620.dp, 620.dp, { app.dialog = null }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LabeledField("Tên phim hoặc mã phim", query, { query = it }, Modifier.weight(1f), onEnter = { search() })
            Spacer(Modifier.width(8.dp))
            PmButton("Tìm", { search() }, primary = true, enabled = query.isNotBlank())
        }
        NoteText("Nguồn: SubtitleCat. Nhiều bản ở đây do máy dịch.")
        if (used) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Phim này đang nhớ một phụ đề đã tải.", color = Pal.ok, fontSize = 12.sp, modifier = Modifier.weight(1f))
            PmButton("Bỏ", { Settings.setSubFile(film.key, ""); used = false })
        }
        if (busy.isNotEmpty()) NoteText(busy, Pal.accent2)
        if (err.isNotEmpty()) NoteText("Lỗi: $err", Pal.accent)
        val r = picked
        if (r != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                PmButton("← Kết quả", { picked = null; err = "" })
                Spacer(Modifier.width(10.dp))
                Text(r.title, color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            if (langs.isEmpty()) NoteText("Bản này chưa có file tải sẵn, chọn bản khác.")
            langs.forEach { l ->
                Row(line().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.label, color = Pal.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (!l.vi()) { PmButton("Dịch sang tiếng Việt", { take(l, true) }, enabled = busy.isEmpty()); Spacer(Modifier.width(6.dp)) }
                    PmButton("Dùng", { take(l, false) }, primary = l.vi(), enabled = busy.isEmpty())
                }
            }
        } else results?.let { list ->
            if (list.isEmpty()) NoteText("Không thấy phụ đề nào. Thử bớt chữ, hoặc gõ tên tiếng Anh.")
            list.take(60).forEach { x ->
                Column(line().clickable(enabled = busy.isEmpty()) { open(x) }.padding(10.dp)) {
                    Text(x.title, color = Pal.text, fontSize = 13.sp)
                    if (x.info.isNotEmpty()) Text(x.info, color = Pal.muted, fontSize = 11.sp)
                }
            }
        }
        ButtonRow { PmButton("Đóng", { app.dialog = null }) }
    }
}

private fun line(): Modifier {
    val shape = RoundedCornerShape(6.dp)
    return Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(shape).background(Pal.bg).border(1.dp, Pal.line, shape)
}
