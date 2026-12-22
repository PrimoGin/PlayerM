package app.playerm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.AppState
import app.playerm.data.NaturalOrder
import app.playerm.data.Settings
import app.playerm.data.humanSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.rememberCoroutineScope
import java.io.File
import javax.swing.filechooser.FileSystemView

/**
 * Yêu cầu chọn file/thư mục (HANDOFF mục 30): thay hộp Mở của Windows (FileDialog) và JFileChooser của Swing bằng hộp
 * cùng giao diện PlayerM. [exts] rỗng = mọi file. [kind]: khoá nhớ thư mục mở lần trước (Cài đặt "pick.<kind>").
 */
class PickReq(
    val title: String,
    val dirs: Boolean,
    val exts: Set<String> = emptySet(),
    val kind: String = "file",
    val start: File? = null,
    val onPick: (File) -> Unit,
)

/** Đuôi file hay dùng khi chọn. */
object PickExt {
    val video = setOf("mkv", "mp4", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "m2ts", "mts", "mpg", "mpeg", "3gp", "ogv", "rmvb", "vob", "mp3", "flac", "m4a", "aac", "wav", "ogg", "opus", "wma", "divx")
    val subs = setOf("srt", "ass", "ssa", "vtt", "sub", "idx", "smi", "sup")
    val json = setOf("json")
}

@Composable
fun FilePickerHost(app: AppState) {
    val req = app.pick ?: return
    androidx.compose.runtime.CompositionLocalProvider(LocalInPicker provides true) { FilePicker(req, onDone = { f ->
        app.pick = null
        if (f != null) {
            runCatching { Settings.putString("pick." + req.kind, (if (f.isDirectory) f else f.parentFile ?: f).absolutePath) }
            req.onPick(f)
        }
    }) }
}

private class Row1(val file: File, val dir: Boolean, val label: String = file.name.ifEmpty { file.path }, val size: Long = 0)

/** Đọc một thư mục (null = các ổ đĩa). Chạy ở luồng nền: ổ mạng / NAS đã ngắt có thể chờ hàng chục giây. */
private fun readDir(d: File?, req: PickReq): List<Row1>? {
    if (d == null) {
        val fsv = FileSystemView.getFileSystemView()
        return File.listRoots().map { r ->
            val name = runCatching { fsv.getSystemDisplayName(r) }.getOrNull()?.takeIf { it.isNotBlank() } ?: r.path
            Row1(r, true, name)
        }
    }
    val fs = d.listFiles() ?: return null
    return fs.map { Row1(it, it.isDirectory, size = it.length()) }
        .filter { !it.file.isHidden && !(it.dir && junk(it.file)) && (it.dir || (!req.dirs && (req.exts.isEmpty() || it.file.extension.lowercase() in req.exts))) }
        .sortedWith(compareBy<Row1> { !it.dir }.thenBy(NaturalOrder) { it.file.name })
}

/** Thư mục không phải của người dùng: ".cache", hay lối nối hệ thống như "Application Data". */
private fun junk(f: File): Boolean = f.name.startsWith(".") || f.name.startsWith("$") || runCatching {
    java.nio.file.Files.readAttributes(f.toPath(), java.nio.file.attribute.DosFileAttributes::class.java, java.nio.file.LinkOption.NOFOLLOW_LINKS).isSystem
}.getOrDefault(false)

/** Lối tắt: các thư mục hay dùng và thư mục phim đã thêm, chỉ lấy chỗ đang mở được. */
private fun places(): List<Pair<File, String>> {
    val home = File(System.getProperty("user.home"))
    return (listOf("Desktop" to "Màn hình", "Downloads" to "Tải về", "Videos" to "Video", "Documents" to "Tài liệu")
        .map { File(home, it.first) to it.second } +
        Settings.folders().take(4).map { File(it) }.map { it to it.name.ifEmpty { it.path } })
        .filter { it.first.isDirectory }.distinctBy { it.first.absolutePath }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilePicker(req: PickReq, onDone: (File?) -> Unit) {
    val scope = rememberCoroutineScope()
    var dir by remember(req) { mutableStateOf<File?>(null) } // null = danh sách ổ đĩa
    var ready by remember(req) { mutableStateOf(false) } // đã biết thư mục mở đầu chưa
    var path by remember(req) { mutableStateOf("") }
    var selected by remember(req) { mutableStateOf<File?>(null) }
    var err by remember(req) { mutableStateOf("") }
    var loading by remember(req) { mutableStateOf(true) }
    var rows by remember(req) { mutableStateOf<List<Row1>>(emptyList()) }
    var shortcuts by remember(req) { mutableStateOf<List<Pair<File, String>>>(emptyList()) }
    val list = rememberLazyListState()

    // mọi việc đọc đĩa ở luồng nền (HANDOFF mục 31): ổ mạng ngắt thì chỉ chỗ này chờ, cửa sổ không đơ
    LaunchedEffect(req) {
        val home = File(System.getProperty("user.home"))
        val remembered = Settings.string("pick." + req.kind).takeIf { it.isNotBlank() }?.let { File(it) }
        // hỏi ổ đĩa không ngắt giữa chừng được: để nó chạy riêng, quá 3 giây thì mở thư mục nhà
        val ask = scope.async(Dispatchers.IO) { listOfNotNull(req.start, remembered).firstOrNull { it.isDirectory } }
        val start = withTimeoutOrNull(3000) { ask.await() }
        dir = start ?: home
        ready = true
    }
    LaunchedEffect(req) { shortcuts = withContext(Dispatchers.IO) { runCatching { places() }.getOrDefault(emptyList()) } }
    LaunchedEffect(dir, ready) {
        if (!ready) return@LaunchedEffect
        val d = dir
        selected = null
        err = ""
        rows = emptyList()
        path = d?.absolutePath ?: ""
        loading = true
        val r = withContext(Dispatchers.IO) { runCatching { readDir(d, req) }.getOrNull() }
        rows = r ?: emptyList()
        if (r == null) err = "Không đọc được thư mục này."
        loading = false
        list.scrollToItem(0)
    }

    fun go(f: File?) { dir = f }

    /** Mở đường dẫn đang gõ: thư mục thì vào, file thì chọn luôn. */
    fun openTyped(orElse: String) {
        val f = File(path.trim())
        scope.launch {
            val kind = withContext(Dispatchers.IO) { if (f.isDirectory) 1 else if (f.isFile) 2 else 0 }
            when {
                kind == 1 -> go(f)
                kind == 2 && !req.dirs -> onDone(f)
                else -> err = orElse
            }
        }
    }
    fun confirm() {
        val sel = selected
        when {
            req.dirs -> (sel ?: dir)?.let { onDone(it) }
            sel == null -> openTyped("Chọn một file.")
            rows.any { it.file == sel && it.dir } -> go(sel)
            else -> onDone(sel)
        }
    }

    PmDialog(req.title, 640.dp, 600.dp, { onDone(null) }) {
        // đường dẫn: gõ rồi Enter để tới
        Row(verticalAlignment = Alignment.CenterVertically) {
            PickIcon("↑", "Lên một cấp", enabled = dir != null) { go(dir?.parentFile) }
            Spacer(Modifier.width(6.dp))
            PmField(
                path, { path = it },
                Modifier.weight(1f).onPreviewKeyEvent {
                    if (it.type == KeyEventType.KeyDown && it.key == Key.Enter) {
                        openTyped("Không thấy đường dẫn này.")
                        true
                    } else false
                },
                placeholder = "Đường dẫn…",
            )
        }
        Spacer(Modifier.height(8.dp))
        // chỗ hay dùng
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PlaceChip("Máy tính") { go(null) }
            shortcuts.forEach { (f, n) -> PlaceChip(n) { go(f) } }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(6.dp)).background(Pal.bg)) {
            if (rows.isEmpty()) {
                Text(
                    if (loading) "Đang đọc…" else err.ifEmpty { if (req.dirs) "Không có thư mục con." else "Không có file phù hợp ở đây." },
                    color = Pal.muted, fontSize = 12.sp, modifier = Modifier.padding(12.dp),
                )
            }
            LazyColumn(state = list) {
                items(rows, key = { it.file.absolutePath }) { r ->
                    val sel = selected == r.file
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (sel) Pal.accent.copy(alpha = 0.2f) else androidx.compose.ui.graphics.Color.Transparent)
                            .pointerClicks(onClick = { selected = r.file }, onDouble = { if (r.dir) go(r.file) else onDone(r.file) })
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (r.dir) FolderGlyph(Modifier.size(width = 22.dp, height = 18.dp))
                        else Text("▶", color = Pal.accent2, fontSize = 12.sp, modifier = Modifier.width(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(r.label, color = Pal.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (!r.dir) Text(humanSize(r.size), color = Pal.muted, fontSize = 11.sp)
                    }
                }
            }
        }
        if (err.isNotEmpty() && rows.isNotEmpty()) NoteText(err, Pal.accent)
        Text(
            if (req.dirs) "Nhấp đúp để vào thư mục. \"Chọn\" lấy thư mục đang chọn, hoặc thư mục đang mở nếu chưa chọn."
            else "Nhấp đúp để mở. Gõ đường dẫn rồi Enter để tới nhanh.",
            color = Pal.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
        )
        ButtonRow {
            PmButton("Huỷ", { onDone(null) })
            PmButton(if (req.dirs) "Chọn thư mục" else "Mở", { confirm() }, primary = true)
        }
    }
}

@Composable
private fun PlaceChip(text: String, onClick: () -> Unit) {
    Text(
        text, color = Pal.text, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Pal.surface2).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun PickIcon(text: String, hint: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)).background(Pal.surface2)
            .clickable(enabled = enabled, onClick = onClick).tip(hint),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) Pal.text else Pal.muted.copy(alpha = 0.4f), fontSize = 15.sp)
    }
}

/** Nhấp chọn, nhấp đúp mở (nhấp chọn báo ngay khi nhả, không chờ xem có nhấp đúp không). */
private fun Modifier.pointerClicks(onClick: () -> Unit, onDouble: () -> Unit): Modifier = composed {
    val click by rememberUpdatedState(onClick)
    val double by rememberUpdatedState(onDouble)
    pointerInput(Unit) {
        var last = 0L
        awaitEachGesture {
            awaitFirstDown()
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            val now = up.uptimeMillis
            if (now - last < 400) {
                last = 0L
                double()
            } else {
                last = now
                click()
            }
        }
    }
}
