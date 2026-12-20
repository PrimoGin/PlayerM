package app.playerm

import app.playerm.data.SubAi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.MenuScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.playerm.data.Settings
import app.playerm.player.VideoPlayer
import app.playerm.player.VlcSetup
import app.playerm.ui.AppDialogs
import app.playerm.ui.ChromeButton
import app.playerm.ui.ContextMenuLayer
import app.playerm.ui.CustomTitleBar
import app.playerm.ui.DarkTitleBar
import app.playerm.ui.Dlg
import app.playerm.ui.Glyph
import app.playerm.ui.LibraryPanel
import app.playerm.ui.LocalMenu
import app.playerm.ui.LocalTips
import app.playerm.ui.MenuEntry
import app.playerm.ui.MenuHost
import app.playerm.ui.Pal
import app.playerm.ui.PaletteItem
import app.playerm.ui.PaletteLayer
import app.playerm.ui.PlayerMColors
import app.playerm.ui.PlayerPane
import app.playerm.ui.ResizeEdges
import app.playerm.ui.TipHost
import app.playerm.ui.TooltipLayer
import app.playerm.ui.WindowCtl
import app.playerm.ui.dragWindow
import kotlinx.coroutines.delay
import java.awt.Frame
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyAdapter
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JPopupMenu
import javax.swing.ToolTipManager
import javax.swing.UIManager

/** Cửa sổ danh sách tách riêng dính vào cạnh phải cửa sổ chính, đi theo khi cửa sổ chính di chuyển (như PotPlayer). */
class Dock {
    var main: Window? = null
    var list: Window? = null
    var docked by mutableStateOf(Settings.string("libDocked") != "0")
        private set

    fun sync() {
        if (!docked) return
        val m = main ?: return
        val l = list ?: return
        if (!l.isShowing) return
        l.setBounds(m.x + m.width, m.y, l.width, m.height)
    }

    fun undock() {
        docked = false
    }

    /** Thả cửa sổ danh sách: nếu sát cạnh phải cửa sổ chính (< 28 px) thì dính lại. */
    fun afterDrag() {
        val m = main ?: return
        val l = list ?: return
        val gap = l.x - (m.x + m.width)
        docked = kotlin.math.abs(gap) < 28 && l.y < m.y + m.height && l.y + l.height > m.y
        Settings.putString("libDocked", if (docked) "1" else "0")
        sync()
    }
}

fun main() {
    VlcSetup.configure()
    // Cách vẽ native: menu Swing phải là cửa sổ nặng để không bị khung video che.
    JPopupMenu.setDefaultLightWeightPopupEnabled(false)
    ToolTipManager.sharedInstance().isLightWeightPopupEnabled = false
    try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) } catch (_: Exception) { }

    application {
        val app = remember { AppState() }
        val player = remember { VideoPlayer(direct = Settings.string("render") != "native") }
        val scope = rememberCoroutineScope()
        val frameRef = remember { arrayOfNulls<Frame>(1) }
        val actions = remember { Actions(app, player, scope) { frameRef[0] } }
        remember { wire(app, player, actions); 0 }
        val winState = rememberWindowState(size = DpSize(1280.dp, 800.dp))
        val prevPlacement = remember { arrayOf(WindowPlacement.Floating) }
        val chrome = remember { WindowCtl { frameRef[0] } }
        val dock = remember { Dock() }
        val mainMenu = remember { MenuHost() }
        val fsMenu = remember { MenuHost() }
        val mainTips = remember { TipHost(scope) }
        val listTips = remember { TipHost(scope) }

        fun quit() {
            actions.saveResume()
            runCatching { app.ai.off() }
            runCatching { SubAi.stop() }
            player.release()
            exitApplication()
        }

        val menuOf: () -> List<MenuEntry> = { buildMenu(app, actions, player) { quit() } }
        val paletteOf: () -> List<PaletteItem> = { paletteItems(app, actions, menuOf()) }
        val directFs = player.direct && app.fullscreen
        val showList = app.libDetached && app.libVisible && !app.fullscreen && !winState.isMinimized

        Window(
            onCloseRequest = { quit() },
            title = app.current?.let { "PlayerM — ${it.name}" } ?: "PlayerM",
            state = winState,
            visible = !directFs,
            undecorated = player.direct,
            onPreviewKeyEvent = { handleKey(it, app, actions) },
        ) {
            frameRef[0] = window
            dock.main = window
            DisposableEffect(window) {
                val l = object : ComponentAdapter() {
                    override fun componentMoved(e: ComponentEvent) = dock.sync()
                    override fun componentResized(e: ComponentEvent) = dock.sync()
                }
                window.addComponentListener(l)
                onDispose { window.removeComponentListener(l) }
            }
            LaunchedEffect(directFs) {
                if (!directFs && !player.direct) {
                    delay(80)
                    DarkTitleBar.apply(window)
                }
            }
            if (!player.direct) {
                LaunchedEffect(app.fullscreen) {
                    if (app.fullscreen) {
                        if (winState.placement != WindowPlacement.Fullscreen) prevPlacement[0] = winState.placement
                        winState.placement = WindowPlacement.Fullscreen
                    } else if (winState.placement == WindowPlacement.Fullscreen) {
                        winState.placement = prevPlacement[0]
                    }
                }
                if (!app.fullscreen) SwingMenu(menuOf())
            }
            MaterialTheme(colors = PlayerMColors) {
                CompositionLocalProvider(LocalMenu provides mainMenu, LocalTips provides mainTips) {
                    if (player.direct) {
                        Box(Modifier.fillMaxSize().background(Pal.bg).border(1.dp, Pal.line)) {
                            Column(Modifier.fillMaxSize()) {
                                CustomTitleBar(
                                    title = app.current?.name ?: "PlayerM",
                                    ctl = chrome,
                                    menus = emptyList(),
                                    onFullscreen = { actions.fs() },
                                    onClose = { quit() },
                                )
                                MainScreen(app, player, actions)
                            }
                            ResizeEdges(chrome, enabled = !chrome.maximized)
                            TooltipLayer(mainTips)
                        }
                        ContextMenuLayer(mainMenu, menuOf)
                        PaletteLayer(app.paletteOpen && !directFs, { app.paletteOpen = false }, paletteOf)
                    } else {
                        MainScreen(app, player, actions)
                    }
                }
            }
        }

        // ---- Danh sách tách riêng
        if (app.libDetached) {
            val listCtl = remember { WindowCtl { dock.list } }
            Window(
                onCloseRequest = { app.libVisible = false },
                title = "Danh sách — PlayerM",
                undecorated = true,
                visible = showList,
                state = rememberWindowState(size = DpSize(360.dp, 800.dp)),
                onPreviewKeyEvent = { handleKey(it, app, actions) },
            ) {
                dock.list = window
                LaunchedEffect(showList) {
                    if (showList) {
                        delay(30)
                        if (dock.docked) dock.sync() else dock.main?.let { m -> window.setLocation(m.x + m.width + 8, m.y) }
                    }
                }
                MaterialTheme(colors = PlayerMColors) {
                    CompositionLocalProvider(LocalTips provides listTips) {
                        Box(Modifier.fillMaxSize().background(Pal.surface).border(1.dp, Pal.line)) {
                            Column(Modifier.fillMaxSize()) {
                                Row(
                                    Modifier.fillMaxWidth().height(32.dp).background(Pal.surface),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .dragWindow({ dock.list }, onStart = { dock.undock() }, onEnd = { dock.afterDrag() })
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Text(
                                            if (dock.docked) "Danh sách · đang dính" else "Danh sách",
                                            color = Pal.text,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    ChromeButton(Glyph.Dock, tip = "Gắn lại vào cửa sổ chính") { actions.toggleDetach() }
                                    ChromeButton(Glyph.Close, danger = true, tip = "Ẩn danh sách", hint = "Tab") { app.libVisible = false }
                                }
                                LibraryPanel(app, actions, Modifier.fillMaxWidth())
                            }
                            ResizeEdges(listCtl, enabled = true, minW = 260, minH = 320)
                            TooltipLayer(listTips)
                        }
                    }
                }
            }
        }

        // ---- Toàn màn hình (cách vẽ trực tiếp): cửa sổ riêng không viền
        if (directFs) {
            Window(
                onCloseRequest = { app.fullscreen = false },
                title = app.current?.name ?: "PlayerM",
                undecorated = true,
                state = rememberWindowState(placement = WindowPlacement.Fullscreen),
                onPreviewKeyEvent = { handleKey(it, app, actions) },
            ) {
                MaterialTheme(colors = PlayerMColors) {
                    CompositionLocalProvider(LocalMenu provides fsMenu) {
                        PlayerPane(app, player, actions, Modifier.fillMaxSize())
                        ContextMenuLayer(fsMenu, menuOf)
                        PaletteLayer(app.paletteOpen, { app.paletteOpen = false }, paletteOf)
                    }
                }
            }
        }
        AppDialogs(app)
    }
}

@Composable
private fun MainScreen(app: AppState, player: VideoPlayer, actions: Actions) {
    Row(Modifier.fillMaxSize().background(Pal.bg)) {
        if (app.libVisible && !app.fullscreen && !app.libDetached) {
            LibraryPanel(app, actions)
            Box(Modifier.width(1.dp).fillMaxHeight().background(Pal.line))
        }
        PlayerPane(app, player, actions, Modifier.weight(1f))
    }
}

/** Menu kiểu PotPlayer: một cột, nhóm có menu con. Dựng lại mỗi lần mở để dấu chọn và danh sách track luôn đúng. */
private fun buildMenu(app: AppState, a: Actions, player: VideoPlayer, quit: () -> Unit): List<MenuEntry> {
    val has = app.current != null
    val spu = if (has) runCatching { player.spuTracks() }.getOrDefault(emptyList()) else emptyList()
    val curSpu = if (has) runCatching { player.spuTrack() }.getOrDefault(-1) else -1
    val aud = if (has) runCatching { player.audioTracks() }.getOrDefault(emptyList()) else emptyList()
    val curAud = if (has) runCatching { player.audioTrack() }.getOrDefault(-1) else -1
    return listOf(
        MenuEntry("Mở video…", "Ctrl+O") { a.openFile() },
        MenuEntry("Mở thư mục…") { a.openFolder() },
        MenuEntry("Mở link…", "Ctrl+L") { app.dialog = Dlg.OpenLink },
        MenuEntry("Đóng video", enabled = has) { a.closeVideo() },
        MenuEntry(sep = true),
        MenuEntry(
            "Phát",
            children = listOf(
                MenuEntry(if (app.playing) "Tạm dừng" else "Phát", "Space", enabled = has) { a.toggle() },
                MenuEntry("Tua lùi 10 giây", "←", enabled = has) { a.seek(-10_000) },
                MenuEntry("Tua tới 10 giây", "→", enabled = has) { a.seek(10_000) },
                MenuEntry(sep = true),
                MenuEntry("Tập trước", "PgUp", enabled = has) { a.prev() },
                MenuEntry("Tập kế tiếp", "PgDn", enabled = has) { a.next() },
                MenuEntry("Tự phát tập kế tiếp", checked = app.autoNext) { a.toggleAutoNext() },
                MenuEntry(sep = true),
                MenuEntry("Không lặp lại", checked = app.repeat == "off") { a.setRepeat("off") },
                MenuEntry("Lặp lại một video", checked = app.repeat == "one") { a.setRepeat("one") },
                MenuEntry("Lặp lại cả danh sách", checked = app.repeat == "all") { a.setRepeat("all") },
                MenuEntry(sep = true),
            ) + SPEEDS.mapIndexed { i, sp ->
                MenuEntry("Tốc độ ${sp}x", checked = app.speedIdx == i) {
                    app.speedIdx = i
                    player.setRate(sp)
                    app.status = "Tốc độ ${sp}x"
                }
            },
        ),
        MenuEntry(
            "Phụ đề",
            children = listOf(
                MenuEntry("Bật / tắt phụ đề", checked = app.ccOn, enabled = has) { a.cc() },
                MenuEntry("Nạp phụ đề từ file…", enabled = has) { a.subtitleFile() },
                MenuEntry(sep = true),
            ) + (if (spu.isEmpty()) listOf(MenuEntry("(Video không có phụ đề)", enabled = false))
            else spu.map { (id, name) -> MenuEntry(if (id == -1) "Tắt" else name, checked = id == curSpu) { a.setSubTrack(id, name) } }) +
                listOf(
                    MenuEntry(sep = true),
                    MenuEntry("Phụ đề AI và mô hình…") { app.dialog = Dlg.Models },
                ),
        ),
        aiMenu(app, a),
        MenuEntry(
            "Video",
            children = listOf(
                "auto" to "Tỉ lệ tự động",
                "16:9" to "16:9",
                "4:3" to "4:3",
                "21:9" to "21:9",
                "fill" to "Kéo giãn vừa khung",
            ).map { (k, l) -> MenuEntry(l, checked = app.aspect == k) { a.setAspect(k) } },
        ),
        MenuEntry(
            "Âm thanh",
            children = listOf(
                MenuEntry("Tắt tiếng", "M", checked = app.muted) { a.mute() },
                MenuEntry("Tăng âm lượng", "↑") { a.volume(10) },
                MenuEntry("Giảm âm lượng", "↓") { a.volume(-10) },
                MenuEntry(sep = true),
            ) + (if (aud.isEmpty()) listOf(MenuEntry("(Chưa có track âm thanh)", enabled = false))
            else aud.filter { it.first != -1 }.map { (id, name) -> MenuEntry(name, checked = id == curAud) { a.setAudioTrack(id, name) } }),
        ),
        MenuEntry(sep = true),
        MenuEntry("Toàn màn hình", "F", checked = app.fullscreen) { a.fs() },
        MenuEntry("Danh sách", "Tab", checked = app.libVisible) { a.lib() },
        MenuEntry(if (app.libDetached) "Gắn danh sách vào cửa sổ chính" else "Tách danh sách ra cửa sổ riêng") { a.toggleDetach() },
        MenuEntry("Tìm nhanh…", "Ctrl+K") { a.palette() },
        MenuEntry(sep = true),
        MenuEntry("Tài khoản PikPak…") { app.dialog = Dlg.PikPak },
        MenuEntry("NAS (SMB / WebDAV / FTP)…") { app.dialog = Dlg.NasEdit },
        MenuEntry("Thư mục trên máy…") { app.dialog = Dlg.Folders },
        MenuEntry("Khoá Gemini…") { app.dialog = Dlg.Gemini },
        MenuEntry("Cài đặt…") { app.dialog = Dlg.Prefs },
        MenuEntry(sep = true),
        MenuEntry("Phím tắt") { app.dialog = Dlg.Info("Phím tắt", SHORTCUTS) },
        MenuEntry("Giới thiệu PlayerM") { app.dialog = Dlg.Info("Giới thiệu PlayerM", ABOUT) },
        MenuEntry(sep = true),
        MenuEntry("Thoát", "Alt+F4") { quit() },
    )
}

/** Kết quả cho ô tìm nhanh: mọi lệnh trong menu (kèm đường dẫn nhóm) và các mục trong thư mục đang mở. */
private fun paletteItems(app: AppState, a: Actions, menu: List<MenuEntry>): List<PaletteItem> {
    val out = ArrayList<PaletteItem>()
    fun walk(list: List<MenuEntry>, path: String) {
        for (e in list) {
            if (e.sep || !e.enabled) continue
            val kids = e.children
            if (kids != null) walk(kids, if (path.isEmpty()) e.text else "$path › ${e.text}")
            else if (e.text != "Tìm nhanh…") out += PaletteItem(e.text, path, e.hint, e.action)
        }
    }
    walk(menu, "")
    val src = TABS.firstOrNull { it.first == app.tab }?.second ?: ""
    val items = app.listing
    for (e in items) {
        out += if (e.dir) PaletteItem(e.name, "Mở thư mục · $src") { app.enter(e) }
        else PaletteItem(e.name, "Phát · $src") { a.play(e, items) }
    }
    return out
}

/** Menu Swing của Windows (chỉ dùng ở cách vẽ native, vì menu Compose sẽ bị video che). */
@Composable
private fun FrameWindowScope.SwingMenu(list: List<MenuEntry>) {
    MenuBar {
        Menu("PlayerM") { swingItems(list) }
    }
}

@Composable
private fun MenuScope.swingItems(list: List<MenuEntry>) {
    for (it in list) {
        val kids = it.children
        when {
            it.sep -> Separator()
            kids != null -> Menu(it.text) { swingItems(kids) }
            it.checked != null -> CheckboxItem(it.text, checked = it.checked, enabled = it.enabled, onCheckedChange = { _ -> it.action() })
            it.hint == "Ctrl+O" -> Item(it.text, enabled = it.enabled, shortcut = KeyShortcut(Key.O, ctrl = true), onClick = it.action)
            it.hint.isNotEmpty() -> Item("${it.text}   (${it.hint})", enabled = it.enabled, onClick = it.action)
            else -> Item(it.text, enabled = it.enabled, onClick = it.action)
        }
    }
}

private const val SHORTCUTS =
    "Space: phát / dừng\n" +
        "← / →: tua 10 giây\n" +
        "↑ / ↓: âm lượng\n" +
        "M: tắt / bật tiếng\n" +
        "PgUp / PgDn: tập trước / tập kế tiếp\n" +
        "F hoặc Enter: toàn màn hình (Esc để thoát)\n" +
        "A: bật / tắt phụ đề AI\n" +
        "Tab: hiện / ẩn danh sách\n" +
        "Ctrl+O: mở video\n" +
        "Ctrl+L: mở link · Ctrl+V: dán link để phát\n" +
        "Ctrl+K: tìm nhanh lệnh và phim\n" +
        "Chuột phải lên video: menu\n" +
        "Nhấp đúp vào video: toàn màn hình"

/** Menu "Phụ đề AI": bật/tắt, kiểu, mô hình nghe, dịch, cách hiện, mô hình và máy chủ AI. */
private fun aiMenu(app: AppState, a: Actions): MenuEntry {
    val ai = app.ai
    val has = app.current != null
    val conns = SubAi.conns()
    fun set(block: () -> Unit) { block(); ai.changed() }
    val asrIds = listOf("auto", "sensevoice", "parakeet", "haas-ja", "qwen3-asr", "zipformer-vi") + conns.filter { it.kind == "asr" }.map { "conn:" + it.id }
    val mtIds = listOf("gemini", "groq", "hy-mt3") + conns.filter { it.kind == "mt" }.map { "conn:" + it.id }
    return MenuEntry(
        "Phụ đề AI",
        children = listOf(
            MenuEntry(if (app.aiOn) "Tắt phụ đề AI" else "Bật phụ đề AI", "A", enabled = has) { a.ai() },
            MenuEntry(sep = true),
            MenuEntry("Nghe tiếng phim", checked = ai.mode == "hear") { set { ai.mode = "hear" }; if (!app.aiOn && has) ai.on() },
            MenuEntry("Dịch phụ đề có sẵn…", checked = ai.mode == "subs", enabled = has) { app.dialog = Dlg.AiSubPick },
            MenuEntry("Phụ đề AI của PikPak", checked = ai.mode == "pikpak", enabled = app.current?.src == "pk") {
                set { ai.mode = "pikpak" }; if (!app.aiOn) ai.on()
            },
            MenuEntry(sep = true),
            MenuEntry("Mô hình nghe", children = asrIds.map { id -> MenuEntry(ai.asrLabel(id), checked = ai.asr == id) { set { ai.asr = id } } }),
            MenuEntry("Nghe lại bằng Parakeet", enabled = has && ai.mode == "hear" && ai.asr != "parakeet") {
                set { ai.asr = "parakeet" }
                if (!app.aiOn) ai.on()
            },
            MenuEntry(
                "Dịch sang",
                children = listOf("vi" to "Tiếng Việt", "en" to "Tiếng Anh", "" to "Không dịch").map { (k, l) ->
                    MenuEntry(l, checked = ai.target == k) { set { ai.target = k } }
                },
            ),
            MenuEntry("Bộ dịch", children = mtIds.map { id -> MenuEntry(ai.mtLabel(id), checked = ai.translator == id) { set { ai.translator = id } } }),
            MenuEntry(
                "Card đồ hoạ (Hy-MT3)",
                children = (listOf("auto") + ai.gpus.map { it.name } + listOf("cpu")).map { k ->
                    MenuEntry(ai.gpus.firstOrNull { it.name == k }?.let { ai.gpuChipLabel(it) } ?: ai.gpuLabel(k), checked = ai.gpuCard == k) { set { ai.gpuCard = k } }
                },
            ),
            MenuEntry(
                "Cách hiện",
                children = listOf("both", "trTop", "tr", "orig").map { k ->
                    MenuEntry(ai.showLabel(k), checked = ai.show == k) { ai.show = k; ai.changed(restart = false) }
                },
            ),
            MenuEntry("Dừng chờ phụ đề khi tua", checked = ai.waitOnSeek) { ai.waitOnSeek = !ai.waitOnSeek; ai.changed(restart = false) },
            MenuEntry(sep = true),
            MenuEntry("Mô hình và máy chủ AI…") { app.dialog = Dlg.Models },
            MenuEntry("Lọc nhạc nền (DPDFNet)", checked = ai.denoise) { ai.denoise = !ai.denoise; ai.changed() },
            MenuEntry(sep = true),
            MenuEntry("Mô hình và máy chủ AI…") { app.dialog = Dlg.Models },
            MenuEntry("Khoá Gemini…") { app.dialog = Dlg.Gemini },
            MenuEntry("Khoá Groq…") { app.dialog = Dlg.Groq },
        ),
    )
}

private const val ABOUT =
    "PlayerM: trình phát video cho Windows, tách từ readerPM.\n\n" +
        "Phát phim trên máy, trên NAS (SMB, WebDAV, FTP) và PikPak.\n" +
        "Phát bằng VLC (libVLC) qua thư viện vlcj.\n" +
        "Một số phần giao diện chuyển từ Lucian UX/UI Prompt (MIT).\n" +
        "Dữ liệu và cài đặt lưu ở %LOCALAPPDATA%\\PlayerM."

/** Phím tắt khi cửa sổ giao diện có tiêu điểm. */
private fun handleKey(ev: KeyEvent, app: AppState, a: Actions): Boolean {
    if (ev.type != KeyEventType.KeyDown) return false
    if (ev.isCtrlPressed && ev.key == Key.O) { a.openFile(); return true }
    if (ev.isCtrlPressed && ev.key == Key.L) { app.dialog = Dlg.OpenLink; return true }
    // Ctrl+V khi không gõ chữ: dán link để phát (ô tìm kiếm vẫn dán bình thường)
    if (ev.isCtrlPressed && ev.key == Key.V && !app.typing && app.dialog == null && !app.paletteOpen) { if (a.pasteLink()) return true }
    if (ev.isCtrlPressed && ev.key == Key.K) { a.palette(); return true }
    if (ev.isCtrlPressed || ev.isAltPressed) return false
    if (app.typing) return false
    when (ev.key) {
        Key.Spacebar -> a.toggle()
        Key.DirectionLeft -> a.seek(-10_000)
        Key.DirectionRight -> a.seek(10_000)
        Key.DirectionUp -> a.volume(10)
        Key.DirectionDown -> a.volume(-10)
        Key.PageUp -> a.prev()
        Key.PageDown -> a.next()
        Key.M -> a.mute()
        Key.F, Key.Enter -> a.fs()
        Key.A -> a.ai()
        Key.Tab -> a.lib()
        Key.Escape -> if (app.fullscreen) a.fs() else return false
        else -> return false
    }
    return true
}

/** Nối sự kiện của VLC vào trạng thái, và phím/chuột trên khung video native. */
private fun wire(app: AppState, player: VideoPlayer, a: Actions) {
    player.onTime = { if (!app.dragging) app.time = it }
    player.onLength = { app.length = it }
    player.onPlaying = { playing ->
        app.playing = playing
        if (playing) {
            player.setVolume(app.volume)
            player.setRate(app.speed)
            player.setMute(app.muted)
        }
    }
    player.onFinished = { a.onFinished() }
    player.onError = { app.status = "VLC không phát được video này." }

    val surface = player.surface ?: return
    surface.addKeyListener(object : KeyAdapter() {
        override fun keyPressed(e: java.awt.event.KeyEvent) {
            if (e.isControlDown || e.isAltDown) return
            when (e.keyCode) {
                java.awt.event.KeyEvent.VK_SPACE -> a.toggle()
                java.awt.event.KeyEvent.VK_LEFT -> a.seek(-10_000)
                java.awt.event.KeyEvent.VK_RIGHT -> a.seek(10_000)
                java.awt.event.KeyEvent.VK_UP -> a.volume(10)
                java.awt.event.KeyEvent.VK_DOWN -> a.volume(-10)
                java.awt.event.KeyEvent.VK_PAGE_UP -> a.prev()
                java.awt.event.KeyEvent.VK_PAGE_DOWN -> a.next()
                java.awt.event.KeyEvent.VK_M -> a.mute()
                java.awt.event.KeyEvent.VK_F, java.awt.event.KeyEvent.VK_ENTER -> a.fs()
                java.awt.event.KeyEvent.VK_A -> a.ai()
                java.awt.event.KeyEvent.VK_TAB -> a.lib()
                java.awt.event.KeyEvent.VK_ESCAPE -> if (app.fullscreen) a.fs()
                else -> return
            }
            e.consume()
        }
    })
    surface.focusTraversalKeysEnabled = false
    surface.addMouseListener(object : MouseAdapter() {
        override fun mouseClicked(e: MouseEvent) {
            surface.requestFocusInWindow()
            if (e.clickCount == 2) a.fs()
        }
    })
}
