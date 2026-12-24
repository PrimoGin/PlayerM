package app.playerm.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.text.selection.SelectionContainer
import app.playerm.SubStyle
import app.playerm.data.DataMove
import app.playerm.data.Thumbs
import app.playerm.data.AppDirs
import org.json.JSONObject
import app.playerm.data.SubAi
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
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.Image
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindow
import app.playerm.AppState
import app.playerm.core.Nas
import app.playerm.core.NasFs
import app.playerm.core.PikPakApi
import app.playerm.data.Services
import app.playerm.data.Settings
import app.playerm.subai.Groq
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

/** Hộp thoại đang mở. Mỗi hộp thoại là một cửa sổ riêng (để không bị khung video che). */
sealed class Dlg {
    object PikPak : Dlg()
    object NasEdit : Dlg()
    object Folders : Dlg()
    object Models : Dlg()
    object Gemini : Dlg()
    object Groq : Dlg()
    object OpenLink : Dlg()
    object JumpTime : Dlg()
    object Prefs : Dlg()
    object AiSubPick : Dlg()
    object AsrBench : Dlg()
    object AiPanel : Dlg()
    object SubLook : Dlg()
    object NameTable : Dlg()
    object SubCat : Dlg()
    data class SharePass(val url: String, val wrong: Boolean) : Dlg()
    data class ConnEdit(val conn: SubAi.Conn?) : Dlg()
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
        Dlg.Groq -> GroqDialog(app)
        Dlg.OpenLink -> OpenLinkDialog(app)
        Dlg.JumpTime -> JumpTimeDialog(app)
        Dlg.Prefs -> PrefsDialog(app)
        Dlg.AiSubPick -> AiSubPickDialog(app)
        Dlg.AsrBench -> AsrBenchDialog(app)
        Dlg.SubLook -> SubLookDialog(app)
        Dlg.NameTable -> NameTableDialog(app)
        Dlg.SubCat -> SubCatDialog(app)
        is Dlg.SharePass -> SharePassDialog(app, d)
        // cả bảng cao theo nội dung, chỉ hộp thoại cuộn (hai lớp cuộn lồng nhau thì khó lăn tới cuối)
        Dlg.AiPanel -> PmDialog("Phụ đề AI", 470.dp, 760.dp, { app.dialog = null }) { AiPanel(app, app.actions, null) { app.dialog = null } }
        is Dlg.ConnEdit -> ConnEditDialog(app, d.conn)
        is Dlg.Info -> PmDialog(d.title, 460.dp, 380.dp, { app.dialog = null }) {
            Text(d.text, color = Pal.text, fontSize = 13.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(14.dp))
            ButtonRow { PmButton("Đóng", { app.dialog = null }, primary = true) }
        }
    }
}

/** Cửa sổ chính đang "luôn nằm trên" (Ctrl+T) thì hộp thoại cũng vậy. */
val LocalDialogTop = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Cửa sổ mà hộp thoại thuộc về (cửa sổ chính, cửa sổ toàn màn hình, hay hộp thoại đã mở hộp chọn file). Có chủ thì Windows
 * luôn giữ hộp thoại phía trước chủ, thu nhỏ và hiện lại cùng chủ. Trước đây không có chủ: bấm lại vào PlayerM, hay sang
 * chương trình khác rồi quay lại, là hộp chìm ra sau (HANDOFF mục 45).
 */
val LocalDialogOwner = androidx.compose.runtime.compositionLocalOf<java.awt.Window?> { null }

/** Hộp thoại (AppDialogs) đang mở, để hộp chọn file mở từ đó nằm trên nó. */
var openDialogWindow by mutableStateOf<java.awt.Window?>(null)
    private set

@Composable
internal fun PmDialog(
    title: String,
    width: Dp,
    height: Dp,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val owner = LocalDialogOwner.current
    val top = LocalDialogTop.current
    val close by rememberUpdatedState(onClose)
    val inPicker = LocalInPicker.current
    // Hộp thoại không dùng khung Windows (HANDOFF mục 30): thanh tiêu đề riêng màu PlayerM, kéo được, nút ×, Esc đóng.
    // Không khoá cửa sổ chính: đang mở hộp vẫn tua, dừng phim được.
    key(owner) { DialogWindow(
        create = {
            androidx.compose.ui.awt.ComposeDialog(owner, java.awt.Dialog.ModalityType.MODELESS).apply {
                isUndecorated = true
                this.title = title
                defaultCloseOperation = javax.swing.JDialog.DO_NOTHING_ON_CLOSE
                addWindowListener(object : java.awt.event.WindowAdapter() {
                    override fun windowClosing(e: java.awt.event.WindowEvent) = close()
                })
                bounds = dialogBounds(owner, width.value.toInt(), height.value.toInt())
                if (!inPicker) openDialogWindow = this
            }
        },
        dispose = {
            if (openDialogWindow === it) openDialogWindow = null
            // trả bàn phím về cửa sổ chủ trước khi hộp biến mất, để Esc và phím tắt dùng được ngay; đóng trước thì có khi
            // hệ thống đưa sang chương trình khác
            if (it.isActive && owner != null && owner.isShowing) {
                owner.toFront()
                app.playerm.focusInside(owner)
            }
            it.dispose()
        },
        update = {
            it.title = title
            if (it.isAlwaysOnTop != top) it.isAlwaysOnTop = top
        },
        onKeyEvent = {
            if (it.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && it.key == androidx.compose.ui.input.key.Key.Escape) {
                onClose()
                true
            } else false
        },
    ) {
        // mở bằng phím từ cửa sổ danh sách tách riêng thì hộp cũng phải lên trước cửa sổ đó
        LaunchedEffect(Unit) { window.toFront() } // không gọi window.requestFocus(): khung ngoài sẽ giữ bàn phím, Esc không tới Compose
        MaterialTheme(colors = PlayerMColors) {
            Column(Modifier.fillMaxSize().background(Pal.surface).border(1.dp, Pal.line)) {
                WindowDraggableArea {
                    Row(
                        Modifier.fillMaxWidth().height(40.dp).background(Pal.bg).padding(start = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(AppIcon.painter, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(title, color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            modifier = Modifier.weight(1f))
                        DialogCloseButton(onClose)
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val scroll = rememberScrollState()
                    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp)) { content() }
                    PmScrollbar(scroll)
                }
            }
        }
    } }
}

/** true trong hộp chọn file: hộp này nằm trên hộp thoại đã gọi nó. */
internal val LocalInPicker = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Giữa cửa sổ [owner], không ra khỏi màn hình chứa nó; màn hình thấp thì hộp thấp lại (bên trong cuộn được). */
private fun dialogBounds(owner: java.awt.Window?, w: Int, h: Int): java.awt.Rectangle {
    val gc = owner?.graphicsConfiguration
        ?: java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
    val ins = runCatching { java.awt.Toolkit.getDefaultToolkit().getScreenInsets(gc) }.getOrDefault(java.awt.Insets(0, 0, 0, 0))
    val s = gc.bounds
    val left = s.x + ins.left
    val top = s.y + ins.top
    val maxW = s.width - ins.left - ins.right
    val maxH = s.height - ins.top - ins.bottom
    val ww = minOf(w, maxW)
    val hh = minOf(h, maxH - 16)
    val o = owner?.bounds ?: java.awt.Rectangle(left, top, maxW, maxH)
    return java.awt.Rectangle(
        (o.x + (o.width - ww) / 2).coerceIn(left, left + maxW - ww),
        (o.y + (o.height - hh) / 2).coerceIn(top, top + maxH - hh),
        ww, hh,
    )
}

/** Nút × đỏ khi trỏ chuột, giống nút đóng của thanh tiêu đề cửa sổ chính. */
@Composable
private fun DialogCloseButton(onClose: () -> Unit) {
    val hover = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val on by hover.collectIsHoveredAsState()
    Box(
        Modifier.size(46.dp, 40.dp).hoverable(hover).background(if (on) Color(0xFFE81123) else Color.Transparent)
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Text("✕", color = if (on) Color.White else Pal.muted, fontSize = 13.sp)
    }
}

@Composable
internal fun ButtonRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        content()
    }
}

@Composable
internal fun NoteText(text: String, color: androidx.compose.ui.graphics.Color = Pal.muted) {
    Text(text, color = color, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
internal fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, text: String) {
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
                app.pick = PickReq("Chọn thư mục phim", dirs = true, kind = "folder") { f ->
                    val p = f.absolutePath
                    if (p !in folders) set(folders + p)
                }
            }, primary = true)
        }
    }
}

// ------------------------------------------------------------------ Khoá Gemini

@Composable
private fun GeminiDialog(app: AppState) {
    var key by remember { mutableStateOf("") }
    var has by remember { mutableStateOf(Settings.secret("gemini").isNotEmpty()) }
    var info by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PmDialog("Khoá Gemini", 500.dp, 400.dp, { app.dialog = null }) {
        NoteText(if (has) "Đã có khoá. Nhập khoá mới để thay." else "Chưa có khoá.", if (has) Pal.ok else Pal.muted)
        LabeledField("Khoá API Gemini (AI Studio)", key, { key = it }, password = true)
        NoteText("Khoá chỉ lưu trên máy này, mã hoá bằng Windows (DPAPI). Dùng để dịch phụ đề AI, chỉ mô hình miễn phí (Flash, Flash Lite, Gemma), tự chuyển mô hình khi quá tải hay hết lượt trong ngày.")
        if (info.isNotEmpty()) NoteText(info, if (info.startsWith("Lỗi")) Pal.accent else Pal.ok)
        ButtonRow {
            if (has) PmButton("Xoá khoá", {
                Settings.putSecret("gemini", "")
                app.dialog = null
            })
            PmButton(if (busy) "Đang thử…" else "Kiểm tra", {
                val k = key.trim().ifEmpty { Settings.secret("gemini") }
                busy = true
                info = ""
                scope.launch {
                    info = try {
                        val r = withContext(Dispatchers.IO) { SubAi.post("/gemini/check", JSONObject().put("key", k), 60) }
                        "Dùng được: " + r.optString("chain") + "\n" + r.optString("usage")
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        "Lỗi: ${e.message ?: e}"
                    }
                    busy = false
                }
            }, enabled = !busy && (key.isNotBlank() || has))
            PmButton("Đóng", { app.dialog = null })
            PmButton("Lưu", {
                Settings.putSecret("gemini", key.trim())
                has = true
                app.dialog = null
            }, primary = true, enabled = key.isNotBlank())
        }
    }
}

// ------------------------------------------------------------------ Kiểu chữ phụ đề AI

/** Đổi là thấy ngay trên hình; ô xem thử dành cho lúc phim chưa có câu nào. */
@Composable
private fun SubLookDialog(app: AppState) {
    val st = app.subStyle
    @Composable
    fun line(name: String, value: String, frac: Float, onChange: (Float) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
            Text(name, color = Pal.text, fontSize = 13.sp, modifier = Modifier.width(110.dp))
            BubbleSlider(frac, true, { value }, onChange, onChange, Modifier.weight(1f), hoverBubble = false)
            Text(value, color = Pal.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp).width(46.dp))
        }
    }
    @Composable
    fun colors(name: String, now: String, pick: (String) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 5.dp)) {
            Text(name, color = Pal.text, fontSize = 13.sp, modifier = Modifier.width(102.dp))
            for (c in SubStyle.COLORS) Box(
                Modifier.size(26.dp).clip(RoundedCornerShape(99.dp)).background(SubStyle.color(c))
                    .border(if (c == now) 3.dp else 1.dp, if (c == now) Pal.accent else Pal.line, RoundedCornerShape(99.dp)).clickable { pick(c) },
            )
        }
    }
    PmDialog("Kiểu chữ phụ đề AI", 520.dp, 500.dp, { app.dialog = null }) {
        Box(
            Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(8.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF5B7A99), Color(0xFFB88A6A)))),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { SubLines("Where have you been?", "Anh đã ở đâu vậy?", st, (st.scale / 100f).coerceAtMost(1.8f)) }
        }
        Spacer(Modifier.height(14.dp))
        line("Cỡ chữ", "${st.scale}%", (st.scale - 50) / 200f) { app.actions.style(app.subStyle.copy(scale = (50 + it * 200).toInt() / 5 * 5)) }
        line("Cách đáy hình", "${st.bottom}%", st.bottom / 80f) { app.actions.style(app.subStyle.copy(bottom = (it * 80).toInt())) }
        line("Nền đen", "${st.back}%", st.back / 100f) { app.actions.style(app.subStyle.copy(back = (it * 100).toInt() / 5 * 5)) }
        colors("Màu dòng trên", st.color1) { app.actions.style(app.subStyle.copy(color1 = it)) }
        colors("Màu dòng dưới", st.color2) { app.actions.style(app.subStyle.copy(color2 = it)) }
        NoteText("Chữ tự lớn theo khung hình. Phím: Alt+PgUp / PgDn đổi cỡ, Alt+↑ / ↓ đổi chỗ, Alt+Home về mặc định. Phụ đề có sẵn trong phim do VLC vẽ nên không đổi theo.")
        ButtonRow {
            PmButton("Về mặc định", { app.actions.style(SubStyle()) })
            PmButton("Đóng", { app.dialog = null }, primary = true)
        }
    }
}

// ------------------------------------------------------------------ Tới thời điểm (phím G)

@Composable
private fun JumpTimeDialog(app: AppState) {
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    fun go() {
        val t = text.trim()
        val len = app.actions.length()
        val ms: Long? = when {
            t.endsWith("%") -> t.dropLast(1).trim().toDoubleOrNull()?.let { (len * it / 100).toLong() }
            else -> t.split(":").map { it.trim().toLongOrNull() }.let { p ->
                if (p.any { it == null } || p.isEmpty() || p.size > 3) null
                else p.fold(0L) { acc, v -> acc * 60 + v!! } * 1000
            }
        }
        if (ms == null || ms < 0 || (len > 0 && ms > len)) { err = "Gõ giờ kiểu 1:23:45, 23:45, 90 (giây) hoặc 50%"; return }
        app.actions.seekTo(ms)
        app.dialog = null
    }
    PmDialog("Tới thời điểm", 420.dp, 260.dp, { app.dialog = null }) {
        LabeledField("Thời điểm (h:mm:ss, mm:ss, giây hoặc %)", text, { text = it; err = "" }, placeholder = "1:05:30",
            autoFocus = true, onEnter = { if (text.isNotBlank()) go() })
        if (err.isNotEmpty()) NoteText(err, Pal.accent)
        ButtonRow {
            PmButton("Huỷ", { app.dialog = null })
            PmButton("Tới", { go() }, primary = true, enabled = text.isNotBlank())
        }
    }
}

// ------------------------------------------------------------------ Mở link

@Composable
private fun OpenLinkDialog(app: AppState) {
    val clip = remember {
        runCatching {
            (java.awt.Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as String).trim()
        }.getOrNull()?.takeIf { (it.startsWith("http://", true) || it.startsWith("https://", true)) && !it.contains(' ') }.orEmpty()
    }
    var url by remember { mutableStateOf(clip) }
    var referer by remember { mutableStateOf("") }
    fun go() {
        if (url.isBlank()) return
        app.dialog = null
        app.actions.openLink(url, referer)
    }
    PmDialog("Mở link", 560.dp, 420.dp, { app.dialog = null }) {
        LabeledField("Link video, trang web, hoặc link chia sẻ PikPak", url, { url = it }, placeholder = "https://… (.mp4, .m3u8, YouTube, mypikpak.com/s/…)",
            autoFocus = true, onEnter = { go() })
        if (clip.isNotEmpty()) NoteText("Đã lấy link trong bộ nhớ tạm.", Pal.ok)
        LabeledField("Trang gốc (Referer, nếu link cần)", referer, { referer = it }, placeholder = "để trống nếu không cần", onEnter = { go() })
        NoteText(
            "Link video trực tiếp phát luôn. Link HLS (.m3u8) đi qua bộ chuyển trên máy: giải mã, bỏ \"đầu giả\", giữ Referer. " +
                "Trang YouTube và trang phim khác thì yt-dlp lấy link video. Ngoài hộp này: Ctrl+V trong cửa sổ để dán link phát ngay.",
        )
        ButtonRow {
            PmButton("Huỷ", { app.dialog = null })
            PmButton("Phát", { go() }, primary = true, enabled = url.isNotBlank())
        }
    }
}

/** Link chia sẻ PikPak có mật khẩu. */
@Composable
private fun SharePassDialog(app: AppState, d: Dlg.SharePass) {
    var pass by remember { mutableStateOf("") }
    fun go() {
        if (pass.isBlank()) return
        app.dialog = null
        app.actions.openShare(d.url.replace(Regex("[?&](pwd|password|pass_code|code)=[^&#\\s]*"), ""), pass.trim())
    }
    PmDialog("Mật khẩu link chia sẻ", 440.dp, 230.dp, { app.dialog = null }) {
        if (d.wrong) NoteText("Mật khẩu chưa đúng, thử lại.", Pal.accent)
        LabeledField("Link này cần mật khẩu", pass, { pass = it }, autoFocus = true, onEnter = { go() })
        ButtonRow {
            PmButton("Huỷ", { app.dialog = null })
            PmButton("Mở", { go() }, primary = true, enabled = pass.isNotBlank())
        }
    }
}

// ------------------------------------------------------------------ Khoá Groq

@Composable
private fun GroqDialog(app: AppState) {
    var key by remember { mutableStateOf("") }
    var has by remember { mutableStateOf(Settings.secret("groq").isNotEmpty()) }
    var model by remember { mutableStateOf(Settings.string("groqModel").let { if (it in Groq.MODELS) it else Groq.DEFAULT_MODEL }) }
    var info by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PmDialog("Khoá Groq", 520.dp, 560.dp, { app.dialog = null }) {
        NoteText(if (has) "Đã có khoá. Nhập khoá mới để thay." else "Chưa có khoá.", if (has) Pal.ok else Pal.muted)
        LabeledField("Khoá API Groq (console.groq.com)", key, { key = it }, password = true)
        Text("Mô hình", color = Pal.muted, fontSize = 12.sp)
        Row(Modifier.padding(top = 6.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Groq.MODELS.forEach { m -> PmButton(m.substringAfter('/') + if (m == Groq.DEFAULT_MODEL) " (mặc định)" else "", { model = m }, on = m == model) }
        }
        NoteText("Khoá chỉ lưu trên máy này, mã hoá bằng Windows (DPAPI). Groq dịch qua mạng, khoá miễn phí được 100 lượt mỗi ngày, mỗi lượt khoảng 50 câu. " +
            "Chọn Groq làm bộ dịch, hoặc để nó thay Gemini khi Gemini hết lượt (và ngược lại).")
        if (info.isNotEmpty()) NoteText(info, if (info.startsWith("Lỗi")) Pal.accent else Pal.ok)
        ButtonRow {
            if (has) PmButton("Xoá khoá", {
                Settings.putSecret("groq", "")
                app.dialog = null
            })
            PmButton(if (busy) "Đang thử…" else "Kiểm tra", {
                val k = key.trim().ifEmpty { Settings.secret("groq") }
                busy = true
                info = ""
                scope.launch {
                    info = try {
                        val r = withContext(Dispatchers.IO) { SubAi.post("/groq/check", JSONObject().put("key", k), 60) }
                        val a = r.optJSONArray("models")
                        val on = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }
                        if (on.isNotEmpty() && model !in on) "Khoá dùng được nhưng Groq không còn mô hình " + model.substringAfter('/') + ", chọn mô hình kia"
                        else "Dùng được · " + r.optString("usage")
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        "Lỗi: ${e.message ?: e}"
                    }
                    busy = false
                }
            }, enabled = !busy && (key.isNotBlank() || has))
            PmButton("Đóng", { app.dialog = null })
            PmButton("Lưu", {
                if (key.isNotBlank()) Settings.putSecret("groq", key.trim())
                Settings.putString("groqModel", model.trim())
                has = has || key.isNotBlank()
                app.dialog = null
                app.ai.changed()
            }, primary = true, enabled = key.isNotBlank() || has)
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
    PmDialog("Cài đặt", 560.dp, 780.dp, { app.dialog = null }) {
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
        var hwDec by remember { mutableStateOf(Settings.string("hwDecode") != "0") }
        CheckRow(hwDec, {
            hwDec = it
            Settings.putString("hwDecode", if (it) "1" else "0")
        }, "Giải mã phim bằng card đồ hoạ (nhẹ CPU; tắt nếu hình bị sai màu hay đứng, áp dụng từ phim mở sau)")
        Spacer(Modifier.height(10.dp))
        Text("Thư viện", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        var thumbs by remember { mutableStateOf(Thumbs.enabled) }
        CheckRow(thumbs, {
            thumbs = it
            Settings.putString("thumbs", if (it) "1" else "0")
        }, "Hiện ảnh nhỏ và thời lượng (ffmpeg đọc một khung hình của mỗi phim trên máy và NAS)")
        var peek by remember { mutableStateOf(Settings.string("seekPreview") != "0") }
        CheckRow(peek, {
            peek = it
            Settings.putString("seekPreview", if (it) "1" else "0")
        }, "Hiện ảnh xem trước khi rê trên thanh tua (phim trên máy và NAS)")
        Row {
            PmButton("Xoá ảnh nhỏ đã lưu", { Thumbs.clear(); app.status = "Đã xoá ảnh nhỏ đã lưu" })
        }
        Spacer(Modifier.height(10.dp))
        Text("Thư mục mô hình AI", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(
            AppDirs.models().absolutePath + if (Settings.string("modelsDir").isBlank()) " (mặc định)" else "",
            color = Pal.muted, fontSize = 11.sp, lineHeight = 16.sp,
        )
        Row {
            PmButton("Đổi thư mục…", { app.dialog = Dlg.Models })
        }
        Text(
            "Bộ nhớ đệm CUDA (Hy-MT3 trên card NVIDIA, tối đa 4 GB) nằm trong thư mục mô hình, đổi thư mục là chuyển theo.",
            color = Pal.muted, fontSize = 11.sp, lineHeight = 16.sp,
        )
        Spacer(Modifier.height(10.dp))
        Text("Thư mục dữ liệu", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(
            AppDirs.base.absolutePath + if (AppDirs.portable) " (portable, trong thư mục app)" else "",
            color = Pal.muted, fontSize = 11.sp, lineHeight = 16.sp,
        )
        var dataNote by remember { mutableStateOf("") }
        if (AppDirs.portableDir != null) {
            Row {
                if (AppDirs.portable) PmButton("Về lại %LOCALAPPDATA%", { dataNote = DataMove.disablePortable() })
                else PmButton("Lưu trong thư mục app (portable)", { dataNote = DataMove.enablePortable() })
            }
            Text(
                "Portable: cài đặt, khoá, NAS, ảnh nhỏ, nhật ký nằm trong thư mục data cạnh PlayerM.exe, ổ C không còn gì. " +
                    "Mô hình không chép (dùng Đổi thư mục… để chuyển). Khoá Gemini/Groq/PikPak mã hoá theo tài khoản Windows: " +
                    "chép app sang máy khác phải nhập lại. Lên bản mới: giải nén đè lên thư mục cũ, hoặc chép thư mục data sang thư mục mới.",
                color = Pal.muted, fontSize = 11.sp, lineHeight = 16.sp,
            )
        }
        if (dataNote.isNotEmpty()) NoteText(dataNote, Pal.accent2)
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

/** Bảng tên riêng khi dịch: tên trong tiếng gốc → cách viết tiếng Việt, dùng chung cho cả thư mục phim. */
@Composable
private fun NameTableDialog(app: AppState) {
    val e = app.current
    if (e == null) { app.dialog = null; return }
    val ai = app.ai
    val (scope, place) = remember { ai.nameScope(e) }
    val rows = remember { mutableStateListOf<Pair<String, String>>().apply { addAll(Settings.names(scope)); repeat((4 - size).coerceAtLeast(1)) { add("" to "") } } }
    LaunchedEffect(Unit) { ai.loadAll() }
    val list = ai.allCues
    // vài câu quanh chỗ đang xem, để bôi đen chép tên (chữ Trung, Nhật, Hàn khó gõ tay)
    val near = remember(list) {
        val at = lastStarted(list, app.time - app.subDelayMs)
        list.subList((at - 9).coerceIn(0, list.size), (at + 4).coerceIn(0, list.size))
    }

    fun save() {
        val clean = rows.map { it.first.trim() to it.second.trim() }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() }.distinctBy { it.first }
        val changed = clean != Settings.names(scope)
        app.dialog = null
        if (!changed) return
        Settings.setNames(scope, clean)
        app.status = if (clean.isEmpty()) "Đã xoá bảng tên riêng" else "Đã lưu ${clean.size} tên riêng, các câu có tên sẽ được dịch lại"
        if (app.aiOn && ai.target == "vi" && ai.mode != "pikpak") ai.changed()
    }

    PmDialog("Tên riêng khi dịch", 640.dp, 620.dp, { app.dialog = null }) {
        NoteText("Nhập tên nhân vật, địa danh một lần, bản dịch tiếng Việt sẽ luôn viết đúng như vậy. Dùng chung cho $place.")
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tên trong phụ đề gốc", color = Pal.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("Viết trong bản dịch", color = Pal.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(30.dp))
        }
        Column(Modifier.fillMaxWidth().height(190.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { i, (a, b) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PmField(a, { rows[i] = it to rows[i].second }, Modifier.weight(1f), placeholder = if (i == 0) "沈长风" else "")
                    PmField(b, { rows[i] = rows[i].first to it }, Modifier.weight(1f), placeholder = if (i == 0) "Thẩm Trường Phong" else "")
                    Text("✕", color = Pal.muted, fontSize = 13.sp, modifier = Modifier.width(30.dp).clip(RoundedCornerShape(4.dp))
                        .clickable { rows.removeAt(i); if (rows.isEmpty()) rows.add("" to "") }.padding(horizontal = 9.dp, vertical = 4.dp))
                }
            }
        }
        Row(Modifier.padding(top = 8.dp)) { PmButton("+ Thêm tên", { rows.add("" to "") }) }
        Text(
            if (near.isEmpty()) "Bật phụ đề AI thì các câu vừa nghe hiện ở đây để chép tên." else "Câu gần chỗ đang xem (bôi đen, Ctrl+C để chép tên)",
            color = Pal.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
        )
        Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(8.dp)).background(Pal.bg).padding(10.dp)) {
            SelectionContainer {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    for (c in near) {
                        Text(c.text, color = Pal.text, fontSize = 13.sp)
                        if (!c.tr.isNullOrBlank()) Text(c.tr, color = Pal.accent2, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
        ButtonRow {
            PmButton("Huỷ", { app.dialog = null })
            PmButton("Lưu", { save() }, primary = true)
        }
    }
}
