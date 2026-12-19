package app.playerm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Checkbox
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.MaterialTheme
import androidx.compose.material.RadioButton
import androidx.compose.material.RadioButtonDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import app.playerm.AppState
import app.playerm.core.Nas
import app.playerm.core.NasFs
import app.playerm.core.PikPakApi
import app.playerm.data.Services
import app.playerm.data.Settings
import app.playerm.data.humanSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import javax.swing.JFileChooser

/** Hộp thoại đang mở. Mỗi hộp thoại là một cửa sổ riêng (để không bị khung video che). */
sealed class Dlg {
    object PikPak : Dlg()
    object NasEdit : Dlg()
    object Folders : Dlg()
    object Models : Dlg()
    object Gemini : Dlg()
    object Prefs : Dlg()
    data class Info(val title: String, val text: String) : Dlg()
}

@Composable
fun AppDialogs(app: AppState) {
    when (val d = app.dialog) {
        null -> {}
        Dlg.PikPak -> PikPakDialog(app)
        Dlg.NasEdit -> NasDialog(app)
        Dlg.Folders -> FoldersDialog(app)
        Dlg.Models -> ModelsDialog(app)
        Dlg.Gemini -> GeminiDialog(app)
        Dlg.Prefs -> PrefsDialog(app)
        is Dlg.Info -> PmDialog(d.title, 460.dp, 380.dp, { app.dialog = null }) {
            Text(d.text, color = Pal.text, fontSize = 13.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(14.dp))
            ButtonRow { PmButton("Đóng", { app.dialog = null }, primary = true) }
        }
    }
}

@Composable
private fun PmDialog(
    title: String,
    width: Dp,
    height: Dp,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DialogWindow(
        onCloseRequest = onClose,
        state = rememberDialogState(size = DpSize(width, height)),
        title = title,
    ) {
        MaterialTheme(colors = PlayerMColors) {
            Column(
                Modifier.fillMaxSize().background(Pal.surface).verticalScroll(rememberScrollState()).padding(20.dp),
            ) {
                Text(title, color = Pal.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                content()
            }
        }
    }
}

@Composable
private fun ButtonRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        content()
    }
}

@Composable
private fun NoteText(text: String, color: androidx.compose.ui.graphics.Color = Pal.muted) {
    Text(text, color = color, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onChange(!checked) }) {
        Checkbox(checked, onChange, colors = CheckboxDefaults.colors(checkedColor = Pal.accent, uncheckedColor = Pal.muted))
        Text(text, color = Pal.text, fontSize = 13.sp)
    }
}

// ------------------------------------------------------------------ PikPak

private fun extractCaptchaToken(s: String): String {
    val m = Regex("captcha_token=([^&#\\s]+)").find(s)
    return m?.groupValues?.get(1)?.let { URLDecoder.decode(it, StandardCharsets.UTF_8) } ?: s.trim()
}

@Composable
private fun PikPakDialog(app: AppState) {
    val api = Services.pikpak
    val scope = rememberCoroutineScope()
    var loggedIn by remember { mutableStateOf(api.isLoggedIn) }
    var user by remember { mutableStateOf(api.username().let { if (it == "refresh token") "" else it }) }
    var pass by remember { mutableStateOf("") }
    var keepPass by remember { mutableStateOf(true) }
    var captchaUrl by remember { mutableStateOf<String?>(null) }
    var pasted by remember { mutableStateOf("") }
    var showRt by remember { mutableStateOf(false) }
    var rt by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    fun attempt(block: () -> Unit) {
        scope.launch {
            busy = true
            msg = ""
            try {
                withContext(Dispatchers.IO) { block() }
                app.stacks["pk"] = emptyList()
                app.invalidate("pk")
                app.tab = "pk"
                app.libVisible = true
                app.dialog = null
            } catch (e: PikPakApi.NeedCaptchaException) {
                captchaUrl = e.url
                msg = "PikPak cần xác minh bạn không phải máy. Làm theo bước xác minh bên dưới."
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                msg = e.message ?: e.toString()
            } finally {
                busy = false
            }
        }
    }

    PmDialog("Tài khoản PikPak", 480.dp, 640.dp, { app.dialog = null }) {
        if (loggedIn) {
            NoteText("Đang đăng nhập: ${api.username()}", Pal.ok)
            ButtonRow {
                PmButton("Đăng xuất", {
                    api.logout()
                    loggedIn = false
                    app.invalidate("pk")
                })
            }
            HLine()
            NoteText("Đăng nhập tài khoản khác:")
        }
        LabeledField("Email hoặc số điện thoại", user, { user = it }, placeholder = "ten@gmail.com")
        LabeledField("Mật khẩu", pass, { pass = it }, password = true)
        CheckRow(keepPass, { keepPass = it }, "Nhớ mật khẩu để tự đăng nhập lại")
        NoteText("Mật khẩu và token được mã hoá bằng Windows (DPAPI) trước khi lưu trên máy này.")

        val cu = captchaUrl
        if (cu != null) {
            HLine()
            Text("Xác minh", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            NoteText(
                "1. Bấm Mở trang xác minh, làm theo trang PikPak trong trình duyệt.\n" +
                    "2. Xong bước xác minh, trình duyệt chuyển sang một địa chỉ có chữ captcha_token=… " +
                    "(có thể báo không mở được ứng dụng). Chép cả địa chỉ đó dán vào ô dưới.\n" +
                    "Nếu không lấy được địa chỉ, dùng refresh token ở dưới.",
            )
            ButtonRow {
                PmButton("Mở trang xác minh", {
                    try { Desktop.getDesktop().browse(URI(cu)) } catch (e: Exception) { msg = "Không mở được trình duyệt: ${e.message}" }
                })
            }
            LabeledField("Địa chỉ sau khi xác minh", pasted, { pasted = it }, placeholder = "xlaccsdk01://…captcha_token=…")
            ButtonRow {
                PmButton("Tiếp tục đăng nhập", {
                    val tok = extractCaptchaToken(pasted)
                    attempt {
                        api.login(user.trim(), pass, tok)
                        api.rememberPassword(if (keepPass) pass else "")
                    }
                }, primary = true, enabled = !busy && pasted.isNotBlank() && user.isNotBlank() && pass.isNotEmpty())
            }
        }

        HLine()
        Text(
            if (showRt) "Ẩn đăng nhập bằng refresh token" else "Dùng refresh token thay mật khẩu",
            color = Pal.accent2,
            fontSize = 12.sp,
            modifier = Modifier.clickable { showRt = !showRt }.padding(vertical = 4.dp),
        )
        if (showRt) {
            LabeledField("Refresh token", rt, { rt = it }, password = true)
            ButtonRow {
                PmButton("Đăng nhập bằng refresh token", {
                    attempt { api.loginWithRefreshToken(rt) }
                }, enabled = !busy && rt.isNotBlank())
            }
        }

        if (msg.isNotEmpty()) NoteText(msg, Pal.accent)
        Spacer(Modifier.height(6.dp))
        ButtonRow {
            PmButton("Đóng", { app.dialog = null })
            PmButton(
                if (busy) "Đang đăng nhập…" else "Đăng nhập",
                {
                    attempt {
                        api.login(user.trim(), pass, null)
                        api.rememberPassword(if (keepPass) pass else "")
                    }
                },
                primary = true,
                enabled = !busy && user.isNotBlank() && pass.isNotEmpty(),
            )
        }
    }
}

// ------------------------------------------------------------------ NAS

@Composable
private fun NasDialog(app: AppState) {
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf(Nas.all()) }
    var editId by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(Nas.SMB) }
    var name by remember { mutableStateOf("NAS nhà") }
    var lan by remember { mutableStateOf("") }
    var ts by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var https by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var resultOk by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }

    fun fill(n: Nas?) {
        editId = n?.id ?: ""
        type = n?.type ?: Nas.SMB
        name = n?.name ?: "NAS nhà"
        lan = n?.lan ?: ""
        ts = n?.ts ?: ""
        path = n?.path ?: ""
        port = if (n != null && n.port > 0) n.port.toString() else ""
        user = n?.user ?: ""
        pass = n?.pass ?: ""
        https = n?.https ?: false
        result = ""
    }

    fun build(): Nas = Nas().also {
        it.id = editId
        it.type = type
        it.name = name.trim()
        it.lan = lan.trim()
        it.ts = ts.trim()
        it.path = path.trim()
        it.port = port.trim().toIntOrNull() ?: 0
        it.user = user.trim()
        it.pass = pass
        it.https = https
    }

    val defaultPort = when (type) {
        Nas.FTP -> "21"
        Nas.DAV -> if (https) "443" else "80"
        else -> "445"
    }

    PmDialog("NAS (SMB / WebDAV / FTP)", 540.dp, 760.dp, { app.dialog = null }) {
        if (saved.isNotEmpty()) {
            NoteText("NAS đã lưu")
            saved.forEach { n ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${n.name} · ${n.typeLabel()} · ${n.lan}",
                        color = if (n.id == editId) Pal.accent2 else Pal.text,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    PmButton("Sửa", { fill(n) })
                    Spacer(Modifier.width(6.dp))
                    PmButton("Xoá", {
                        Nas.remove(n.id)
                        saved = Nas.all()
                        if (editId == n.id) fill(null)
                        app.stacks["nas"] = emptyList()
                        app.invalidate("nas")
                    })
                }
            }
            HLine()
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (editId.isEmpty()) "Thêm NAS mới" else "Sửa NAS",
                color = Pal.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (editId.isNotEmpty()) PmButton("Thêm mới", { fill(null) })
        }
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            for ((t, label) in listOf(Nas.SMB to "SMB", Nas.DAV to "WebDAV", Nas.FTP to "FTP")) {
                val on = type == t
                val shape = RoundedCornerShape(6.dp)
                Text(
                    label,
                    color = if (on) Pal.text else Pal.muted,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(if (on) Pal.accent else Pal.bg)
                        .border(1.dp, if (on) Pal.accent else Pal.line, shape)
                        .clickable { type = t; result = "" }
                        .padding(vertical = 7.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        LabeledField("Tên hiển thị", name, { name = it })
        LabeledField("Địa chỉ ở nhà (mạng nhà)", lan, { lan = it }, placeholder = "192.168.1.20")
        LabeledField("Địa chỉ Tailscale (tuỳ chọn)", ts, { ts = it }, placeholder = "100.x.x.x")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabeledField(
                if (type == Nas.SMB) "Thư mục chia sẻ" else "Đường dẫn gốc (tuỳ chọn)",
                path,
                { path = it },
                modifier = Modifier.weight(1f),
                placeholder = if (type == Nas.SMB) "Media" else "/",
            )
            LabeledField("Cổng", port, { port = it }, modifier = Modifier.width(100.dp), placeholder = defaultPort)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabeledField("Tên đăng nhập", user, { user = it }, modifier = Modifier.weight(1f), placeholder = "để trống = khách")
            LabeledField("Mật khẩu", pass, { pass = it }, modifier = Modifier.weight(1f), password = true)
        }
        if (type == Nas.DAV) CheckRow(https, { https = it }, "Dùng HTTPS")
        NoteText("Đường vào tự chọn: thử mạng nhà trước, không được thì dùng Tailscale. Mật khẩu được mã hoá bằng Windows (DPAPI).")
        if (result.isNotEmpty()) NoteText(result, if (resultOk) Pal.ok else Pal.accent)

        ButtonRow {
            PmButton("Đóng", { app.dialog = null })
            PmButton(
                if (busy) "Đang thử…" else "Thử kết nối",
                {
                    val n = build().also { if (it.id.isEmpty()) it.id = "test-connection" }
                    scope.launch {
                        busy = true
                        result = ""
                        try {
                            result = withContext(Dispatchers.IO) {
                                NasFs.forget(n.id)
                                try {
                                    val items = NasFs.list(n, "")
                                    val space = try { NasFs.space(n) } catch (e: Exception) { null }
                                    buildString {
                                        append("Kết nối được")
                                        if (n.route().isNotEmpty()) append(" ").append(n.route())
                                        append(" · ${items.size} mục")
                                        if (space != null) append(" · còn trống ${humanSize(space[1])}")
                                    }
                                } finally {
                                    NasFs.forget(n.id)
                                }
                            }
                            resultOk = true
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            result = e.message ?: e.toString()
                            resultOk = false
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && (lan.isNotBlank() || ts.isNotBlank()),
            )
            PmButton(
                "Lưu",
                {
                    val n = build()
                    if (n.name.isBlank()) n.name = n.lan.ifBlank { n.ts }
                    Nas.save(n)
                    editId = n.id
                    saved = Nas.all()
                    app.stacks["nas"] = emptyList()
                    app.invalidate("nas")
                    app.tab = "nas"
                    app.libVisible = true
                    result = "Đã lưu ${n.name}."
                    resultOk = true
                },
                primary = true,
                enabled = !busy && (lan.isNotBlank() || ts.isNotBlank()),
            )
        }
    }
}

// ------------------------------------------------------------------ Thư mục trên máy

@Composable
private fun FoldersDialog(app: AppState) {
    var folders by remember { mutableStateOf(Settings.folders()) }

    fun set(list: List<String>) {
        Settings.setFolders(list)
        folders = list
        app.stacks["local"] = emptyList()
        app.invalidate("local")
    }

    PmDialog("Thư mục phim trên máy", 520.dp, 460.dp, { app.dialog = null }) {
        if (folders.isEmpty()) NoteText("Chưa có thư mục nào.")
        folders.forEach { f ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(f, color = Pal.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (!File(f).isDirectory) {
                    Text("không thấy", color = Pal.accent, fontSize = 11.sp)
                    Spacer(Modifier.width(6.dp))
                }
                PmButton("Bỏ", { set(folders - f) })
            }
        }
        NoteText("Bỏ một thư mục khỏi danh sách không xoá file nào trên máy.")
        ButtonRow {
            PmButton("Đóng", { app.dialog = null })
            PmButton("Thêm thư mục…", {
                val c = JFileChooser().apply {
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                    dialogTitle = "Chọn thư mục phim"
                }
                if (c.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    val p = c.selectedFile?.absolutePath
                    if (p != null && p !in folders) set(folders + p)
                }
            }, primary = true)
        }
    }
}

// ------------------------------------------------------------------ Mô hình AI

@Composable
private fun ModelsDialog(app: AppState) {
    var model by remember { mutableStateOf(app.asrModel) }
    val models = listOf(
        "SenseVoice" to "Nhanh, nhiều ngôn ngữ (Anh, Trung, Nhật, Hàn…)",
        "Parakeet Ultra" to "Chính xác nhất cho phim tiếng Anh",
        "Zipformer tiếng Việt" to "Dành cho phim nói tiếng Việt",
    )
    PmDialog("Phụ đề AI và mô hình", 480.dp, 440.dp, { app.dialog = null }) {
        models.forEach { (id, desc) ->
            val shape = RoundedCornerShape(6.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(shape)
                    .background(Pal.bg)
                    .border(1.dp, if (model == id) Pal.accent2 else Pal.line, shape)
                    .clickable { model = id }
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(model == id, { model = id }, colors = RadioButtonDefaults.colors(selectedColor = Pal.accent, unselectedColor = Pal.muted))
                Column {
                    Text(id, color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(desc, color = Pal.muted, fontSize = 11.sp)
                }
            }
        }
        NoteText("Phụ đề AI (nhận giọng và dịch) sẽ chạy từ đợt 2. Lựa chọn ở đây được lưu sẵn.")
        ButtonRow {
            PmButton("Đóng", { app.dialog = null })
            PmButton("Lưu", {
                app.asrModel = model
                Settings.putString("asrModel", model)
                app.dialog = null
            }, primary = true)
        }
    }
}

// ------------------------------------------------------------------ Khoá Gemini

@Composable
private fun GeminiDialog(app: AppState) {
    var key by remember { mutableStateOf("") }
    val has = remember { Settings.secret("gemini").isNotEmpty() }
    PmDialog("Khoá Gemini", 460.dp, 340.dp, { app.dialog = null }) {
        NoteText(if (has) "Đã có khoá. Nhập khoá mới để thay." else "Chưa có khoá.", if (has) Pal.ok else Pal.muted)
        LabeledField("Khoá API Gemini", key, { key = it }, password = true)
        NoteText("Khoá chỉ lưu trên máy này, mã hoá bằng Windows (DPAPI). Dùng để dịch phụ đề ở đợt 2.")
        ButtonRow {
            if (has) PmButton("Xoá khoá", {
                Settings.putSecret("gemini", "")
                app.dialog = null
            })
            PmButton("Đóng", { app.dialog = null })
            PmButton("Lưu", {
                Settings.putSecret("gemini", key.trim())
                app.dialog = null
            }, primary = true, enabled = key.isNotBlank())
        }
    }
}

// ------------------------------------------------------------------ Cài đặt

@Composable
private fun PrefsDialog(app: AppState) {
    val start = remember { Settings.string("render").ifEmpty { "direct" } }
    var render by remember { mutableStateOf(start) }
    val options = listOf(
        "direct" to ("PlayerM vẽ hình (mặc định)" to "Vẽ đè được chip AI, phụ đề AI, thông báo và thanh điều khiển tự ẩn khi toàn màn hình. Tốn CPU hơn một chút."),
        "native" to ("VLC vẽ trực tiếp" to "Nhẹ nhất, hợp với phim 4K trên máy yếu. Không vẽ đè được gì lên video."),
    )
    PmDialog("Cài đặt", 500.dp, 420.dp, { app.dialog = null }) {
        Text("Cách vẽ video", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        options.forEach { (id, label) ->
            val shape = RoundedCornerShape(6.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(shape)
                    .background(Pal.bg)
                    .border(1.dp, if (render == id) Pal.accent2 else Pal.line, shape)
                    .clickable { render = id }
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(render == id, { render = id }, colors = RadioButtonDefaults.colors(selectedColor = Pal.accent, unselectedColor = Pal.muted))
                Column {
                    Text(label.first, color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(label.second, color = Pal.muted, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
        }
        if (render != start) NoteText("Đóng rồi mở lại PlayerM để áp dụng.", Pal.accent2)
        ButtonRow {
            PmButton("Đóng", { app.dialog = null })
            PmButton("Lưu", {
                Settings.putString("render", render)
                if (render != start) app.status = "Đã lưu. Mở lại PlayerM để đổi cách vẽ video."
                app.dialog = null
            }, primary = true)
        }
    }
}
