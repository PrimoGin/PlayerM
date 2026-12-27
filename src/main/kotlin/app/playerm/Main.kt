package app.playerm

import app.playerm.data.fmtTime
import app.playerm.data.KeepAwake
import androidx.compose.ui.window.WindowPosition
import app.playerm.ui.CueList
import app.playerm.data.DataMove
import app.playerm.ui.LocalDialogTop
import app.playerm.ui.LocalDialogOwner
import app.playerm.ui.openDialogWindow
import app.playerm.ui.FileDrop
import app.playerm.ui.AppIcon
import app.playerm.data.AppDirs
import java.io.File
import javax.swing.SwingUtilities
import app.playerm.data.SingleInstance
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
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.nativeKeyCode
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
import app.playerm.ui.FilePickerHost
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

fun main(args: Array<String>) {
    // Chữ gửi sang VLC phải là UTF-8. Không đặt thì JNA dùng bảng mã Windows, tiếng Việt / Nhật thành "?" (phụ đề AI ở
    // cách vẽ native, đường dẫn phụ đề có dấu). Phải đứng trước mọi lời gọi JNA (HANDOFF mục 42).
    System.setProperty("jna.encoding", "UTF-8")
    // đã có PlayerM đang chạy: đưa file (Open with / nhấp đúp) sang cửa sổ đó rồi thoát
    val startPaths = args.map { File(it).absolutePath }
    if (SingleInstance.handOff(startPaths)) return
    AppDirs.base // chọn thư mục dữ liệu (portable hay LOCALAPPDATA) và chép dữ liệu nếu vừa bật/tắt, trước mọi thứ khác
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
        // màn hình nhỏ thì mở nhỏ lại cho vừa (chừa thanh tác vụ)
        val firstSize = remember {
            val b = runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull()
            DpSize(minOf(1280, (b?.width ?: 1280) - 40).coerceAtLeast(700).dp, minOf(800, (b?.height ?: 800) - 40).coerceAtLeast(480).dp)
        }
        val winState = rememberWindowState(size = firstSize, position = WindowPosition(androidx.compose.ui.Alignment.Center))
        val prevPlacement = remember { arrayOf(WindowPlacement.Floating) }
        val chrome = remember { WindowCtl { frameRef[0] } }
        val dock = remember { Dock() }
        val mainMenu = remember { MenuHost() }
        val fsMenu = remember { MenuHost() }
        var fsWindow by remember { mutableStateOf<java.awt.Window?>(null) }
        var mainWindow by remember { mutableStateOf<java.awt.Window?>(null) }
        val mainTips = remember { TipHost(scope) }
        val listTips = remember { TipHost(scope) }

        fun quit() {
            exitGuard()
            SingleInstance.release()
            KeepAwake.set(false)
            actions.saveResume()
            runCatching { app.ai.off() }
            SubAi.hold = true // không để lệnh đóng phiên chạy nền mở lại SubAI lúc đang thoát
            runCatching { SubAi.stop() }
            player.release()
            exitApplication()
        }

        LaunchedEffect(Unit) { app.ai.prepare() }
        LaunchedEffect(app.quitAsked) { if (app.quitAsked) quit() }
        LaunchedEffect(app.playing, winState.isMinimized) { KeepAwake.set(app.playing, !winState.isMinimized) }
        // lưu chỗ xem dở mỗi 30 giây: máy tắt ngang hay app văng cũng chỉ mất tối đa 30 giây
        LaunchedEffect(Unit) {
            while (true) {
                delay(30_000)
                if (app.playing) actions.saveResume()
            }
        }

        val menuOf: () -> List<MenuEntry> = { buildMenu(app, actions, player) { quit() } }
        val paletteOf: () -> List<PaletteItem> = { paletteItems(app, actions, menuOf()) }
        val directFs = player.direct && app.fullscreen
        val showList = app.libDetached && app.libVisible && !app.fullscreen && !winState.isMinimized

        Window(
            onCloseRequest = { quit() },
            title = app.current?.let { "PlayerM — ${it.name}" } ?: "PlayerM",
            state = winState,
            icon = AppIcon.painter,
            visible = !directFs,
            undecorated = player.direct,
            alwaysOnTop = app.onTop,
            // ô tìm / ô link nằm trong danh sách: danh sách tách riêng thì chữ đang gõ là ở cửa sổ kia
            onPreviewKeyEvent = { handleKey(it, app, actions, typingHere = (app.typing && !app.libDetached) || app.typingCue, menu = mainMenu) },
        ) {
            frameRef[0] = window
            dock.main = window
            DisposableEffect(window) { mainWindow = window; onDispose { mainWindow = null } }
            CloseOnLeave(window, app, mainMenu)
            // kéo thả file / thư mục / phụ đề vào cửa sổ; file truyền vào lúc mở; PlayerM mở sau gửi sang
            LaunchedEffect(window) {
                FileDrop.install(window) { actions.openPaths(it) }
                if (DataMove.failed > 0) app.status = "Không chép được ${DataMove.failed} file dữ liệu; bản cũ còn ở ${DataMove.from}"
                actions.openPaths(startPaths.map { File(it) }.filter { it.exists() })
                SingleInstance.listen { fs ->
                    SwingUtilities.invokeLater {
                        if (winState.isMinimized) winState.isMinimized = false
                        // Windows không cho chương trình nền tự lên trước: bật "luôn nằm trên" một nhịp rồi trả lại
                        window.isAlwaysOnTop = true
                        window.toFront()
                        focusInside(window)
                        window.isAlwaysOnTop = app.onTop
                        actions.openPaths(fs)
                    }
                }
            }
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
                icon = AppIcon.painter,
                onCloseRequest = { app.libVisible = false },
                title = "Danh sách — PlayerM",
                undecorated = true,
                visible = showList,
                state = rememberWindowState(size = DpSize(360.dp, 800.dp)),
                onPreviewKeyEvent = { handleKey(it, app, actions, typingHere = app.typing) },
            ) {
                dock.list = window
                // Ctrl+F từ cửa sổ chính: đưa cửa sổ danh sách lên trước để gõ được vào ô tìm
                LaunchedEffect(app.focusSearch) {
                    if (app.focusSearch > 0) {
                        window.toFront()
                        focusInside(window)
                    }
                }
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
        // Không dùng WindowPlacement.Fullscreen: Java mở kiểu "độc quyền", hễ mất tiêu điểm (mở hộp thoại, bấm sang màn
        // hình khác) là Windows thu nhỏ mất cửa sổ (thử trên Windows 22/12, HANDOFF mục 36). Cửa sổ không viền phủ kín
        // màn hình đang chứa cửa sổ chính thì không bị.
        if (directFs) {
            val fsAt = remember { (frameRef[0]?.graphicsConfiguration ?: java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration).bounds }
            Window(
                icon = AppIcon.painter,
                onCloseRequest = { app.fullscreen = false },
                title = app.current?.name ?: "PlayerM",
                undecorated = true,
                resizable = false,
                alwaysOnTop = app.onTop,
                state = rememberWindowState(
                    position = WindowPosition(fsAt.x.dp, fsAt.y.dp),
                    size = DpSize(fsAt.width.dp, fsAt.height.dp),
                ),
                // toàn màn hình không có danh sách nên không bao giờ "đang gõ chữ"
                onPreviewKeyEvent = { handleKey(it, app, actions, typingHere = false, menu = fsMenu) },
            ) {
                DisposableEffect(window) { fsWindow = window; onDispose { fsWindow = null } }
                CloseOnLeave(window, app, fsMenu)
                LaunchedEffect(window) {
                    FileDrop.install(window) { actions.openPaths(it) }
                    window.toFront()
                    focusInside(window)
                }
                MaterialTheme(colors = PlayerMColors) {
                    CompositionLocalProvider(LocalMenu provides fsMenu) {
                        PlayerPane(app, player, actions, Modifier.fillMaxSize())
                        ContextMenuLayer(fsMenu, menuOf)
                        PaletteLayer(app.paletteOpen, { app.paletteOpen = false }, paletteOf)
                    }
                }
            }
        }
        // hộp thoại là cửa sổ con của cửa sổ đang xem, để không chìm ra sau nó
        val owner = if (directFs) fsWindow else mainWindow
        if (owner != null) CompositionLocalProvider(LocalDialogTop provides app.onTop, LocalDialogOwner provides owner) {
            AppDialogs(app)
            CompositionLocalProvider(LocalDialogOwner provides (openDialogWindow ?: owner)) { FilePickerHost(app) }
        }
    }
}

@Composable
private fun MainScreen(app: AppState, player: VideoPlayer, actions: Actions) {
    androidx.compose.foundation.layout.BoxWithConstraints {
        val lib = app.libVisible && !app.fullscreen && !app.libDetached
        // cửa sổ nhỏ mà mở cả hai danh sách: hai cột hẹp lại, không để các nút dưới hình bị cắt mất
        val squeeze = lib && app.cueList && maxWidth < 1000.dp
        Row(Modifier.fillMaxSize().background(Pal.bg)) {
        if (lib) {
            LibraryPanel(app, actions, Modifier.width(if (squeeze) 262.dp else 300.dp))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Pal.line))
        }
        PlayerPane(app, player, actions, Modifier.weight(1f))
        if (app.cueList && !app.fullscreen) {
            Box(Modifier.width(1.dp).fillMaxHeight().background(Pal.line))
            CueList(app, actions, if (squeeze) 230.dp else 320.dp)
        }
    } }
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
        MenuEntry("Mở thư mục…", "F2") { a.openFolder() },
        MenuEntry("Mở link…", "Ctrl+U") { app.dialog = Dlg.OpenLink },
        MenuEntry("Đóng video", "F4", enabled = has) { a.closeVideo() },
        MenuEntry(sep = true),
        MenuEntry(
            "Phát",
            children = listOf(
                MenuEntry(if (app.playing) "Tạm dừng" else "Phát", "Space", enabled = has) { a.toggle() },
                MenuEntry("Tua lùi 5 giây", "←", enabled = has) { a.seek(-5_000) },
                MenuEntry("Tua tới 5 giây", "→", enabled = has) { a.seek(5_000) },
                MenuEntry(sep = true),
                MenuEntry("Tập trước", "PgUp", enabled = has) { a.prev() },
                MenuEntry("Tập kế tiếp", "PgDn", enabled = has) { a.next() },
                MenuEntry("Tự phát tập kế tiếp", checked = app.autoNext) { a.toggleAutoNext() },
                MenuEntry(sep = true),
                MenuEntry("Bỏ qua mở đầu / kết thúc", "S", enabled = has && app.skip != null) { a.skipNow() },
                MenuEntry("Chương", enabled = has && app.chapters.isNotEmpty(), children = if (app.chapters.isEmpty()) listOf(MenuEntry("(Phim không có chương)", enabled = false))
                else app.chapters.take(80).map { c -> MenuEntry("${fmtTime(c.start)}  ${c.name.take(60)}", checked = Chapters.at(app.chapters, app.time) === c) { a.toChapter(c) } }),
                MenuEntry(
                    "Lặp đoạn A–B",
                    children = listOf(
                        MenuEntry("Đặt điểm đầu (A)", "[", enabled = has) { a.abSet(false) },
                        MenuEntry("Đặt điểm cuối (B)", "]", enabled = has && app.abA >= 0) { a.abSet(true) },
                        MenuEntry("Thôi lặp đoạn", "\\", enabled = app.abA >= 0) { a.abOff() },
                    ),
                ),
                MenuEntry(sep = true),
                MenuEntry("Không lặp lại", checked = app.repeat == "off") { a.setRepeat("off") },
                MenuEntry("Lặp lại một video", checked = app.repeat == "one") { a.setRepeat("one") },
                MenuEntry("Lặp lại cả danh sách", checked = app.repeat == "all") { a.setRepeat("all") },
                MenuEntry(sep = true),
                MenuEntry(
                    "Hẹn giờ tắt" + when {
                        app.sleepAtEnd -> " (hết phim này)"
                        app.sleepAt > 0 -> " (còn ${((app.sleepAt - System.currentTimeMillis()) / 60_000 + 1).coerceAtLeast(1)} phút)"
                        else -> ""
                    },
                    children = listOf(15, 30, 45, 60, 90, 120).map { m -> MenuEntry("Sau $m phút", enabled = has) { a.sleep(m) } } + listOf(
                        MenuEntry("Hết phim này", checked = app.sleepAtEnd, enabled = has) { a.sleep(-1) },
                        MenuEntry("Thôi hẹn giờ", enabled = app.sleepAt > 0 || app.sleepAtEnd) { a.sleep(0) },
                        MenuEntry(sep = true),
                        MenuEntry("Đến giờ thì đóng PlayerM", checked = app.sleepQuit) {
                            app.sleepQuit = !app.sleepQuit
                            Settings.putString("sleepQuit", if (app.sleepQuit) "1" else "0")
                        },
                    ),
                ),
                // danh sách tốc độ nằm ở nhánh riêng, không thì menu Phát cao hơn cửa sổ nhỏ
                MenuEntry("Tốc độ (${app.speed}x)", children = SPEEDS.mapIndexed { i, sp ->
                    MenuEntry("Tốc độ ${sp}x", checked = app.speedIdx == i) {
                        app.speedIdx = i
                        player.setRate(sp)
                        app.status = "Tốc độ ${sp}x"
                    }
                }),
            ),
        ),
        MenuEntry(
            "Phụ đề",
            children = listOf(
                MenuEntry("Bật / tắt phụ đề", checked = app.ccOn, enabled = has) { a.cc() },
                MenuEntry("Nạp phụ đề từ file…", enabled = has) { a.subtitleFile() },
                MenuEntry("Tìm phụ đề trên mạng…", enabled = has) { app.dialog = Dlg.SubCat },
            ) + (app.current?.takeIf { it.src == "web" }?.let { app.web.subs(it.loc) }?.takeIf { it.isNotEmpty() }?.let { l ->
                listOf(MenuEntry("Phụ đề của trang web", children = l.map { s -> MenuEntry(s.label) { a.webSub(s) } }))
            } ?: emptyList()) + listOf(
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
                MenuEntry("Tăng âm lượng", "↑") { a.volume(5) },
                MenuEntry("Giảm âm lượng", "↓") { a.volume(-5) },
                MenuEntry(sep = true),
            ) + (if (aud.isEmpty()) listOf(MenuEntry("(Chưa có track âm thanh)", enabled = false))
            else aud.filter { it.first != -1 }.map { (id, name) -> MenuEntry(name, checked = id == curAud) { a.setAudioTrack(id, name) } }),
        ),
        MenuEntry(sep = true),
        MenuEntry("Toàn màn hình", "Enter", checked = app.fullscreen) { a.fs() },
        MenuEntry("Danh sách", "Tab", checked = app.libVisible) { a.lib() },
        MenuEntry(if (app.libDetached) "Gắn danh sách vào cửa sổ chính" else "Tách danh sách ra cửa sổ riêng", "Ctrl+F6") { a.toggleDetach() },
        MenuEntry("Tìm nhanh…", "Ctrl+K") { a.palette() },
        MenuEntry(sep = true),
        MenuEntry("Tài khoản PikPak…") { app.dialog = Dlg.PikPak },
        MenuEntry("NAS (SMB / WebDAV / FTP)…") { app.dialog = Dlg.NasEdit },
        MenuEntry("Thư mục trên máy…") { app.dialog = Dlg.Folders },
        MenuEntry("Khoá Gemini…") { app.dialog = Dlg.Gemini },
        MenuEntry("Cài đặt…", "F5") { app.dialog = Dlg.Prefs },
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

private val SHORTCUTS: String get() = Shortcuts.helpText()

/** Menu "Phụ đề AI": bật/tắt, kiểu, mô hình nghe, dịch, cách hiện, mô hình và máy chủ AI. */
private fun aiMenu(app: AppState, a: Actions): MenuEntry {
    val ai = app.ai
    val has = app.current != null
    val conns = SubAi.conns()
    fun set(block: () -> Unit) { block(); ai.changed() }
    val asrIds = listOf("auto", "sensevoice", "parakeet", "haas-ja", "cohere-nano", "qwen3-asr", "zipformer-vi") + conns.filter { it.kind == "asr" }.map { "conn:" + it.id }
    val mtIds = listOf("gemini", "groq", "hy-mt3") + conns.filter { it.kind == "mt" }.map { "conn:" + it.id }
    return MenuEntry(
        "Phụ đề AI",
        children = listOf(
            MenuEntry(if (app.aiOn) "Tắt phụ đề AI" else "Bật phụ đề AI", "Alt+I", enabled = has) { a.ai() },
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
            MenuEntry("Dừng chờ phụ đề khi mở phim và tua", checked = ai.waitOnSeek) { ai.waitOnSeek = !ai.waitOnSeek; ai.changed(restart = false) },
            MenuEntry("Danh sách câu", "Alt+E", checked = app.cueList) { a.cueList() },
            MenuEntry("Kiểu chữ (cỡ, vị trí, màu)…") { app.dialog = Dlg.SubLook },
            MenuEntry("Tên riêng khi dịch…", enabled = has) { app.dialog = Dlg.NameTable },
            MenuEntry("Về đầu câu / câu trước", "Home", enabled = has && app.aiOn) { a.cueJump(false) },
            MenuEntry("Tới câu kế", "End", enabled = has && app.aiOn) { a.cueJump(true) },
            MenuEntry("Lặp lại câu đang nói", "R", enabled = has && app.aiOn, checked = app.loopCue != null) { a.cueRepeat() },
            MenuEntry(sep = true),
            MenuEntry("Đo tốc độ nghe (card / CPU)…", enabled = has) { app.dialog = Dlg.AsrBench },
            MenuEntry("Lọc nhạc nền (DPDFNet)", checked = ai.denoise) { ai.denoise = !ai.denoise; ai.changed() },
            MenuEntry("Bắt giọng nhỏ, tiếng Nhật (WhisperSeg)", checked = ai.softVoice) { ai.flipSoftVoice() },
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
        "Biểu tượng app (cuộn phim): Flaticon, flaticon.com.\n" +
        "Dữ liệu và cài đặt lưu ở %LOCALAPPDATA%\\PlayerM, hoặc thư mục data cạnh PlayerM.exe khi bật portable (Cài đặt)."

/** Phím tắt khi cửa sổ giao diện có tiêu điểm (bảng phím ở Shortcuts.kt). */
/**
 * Đưa bàn phím vào phần Compose vẽ của [w]. Gọi thẳng requestFocus() trên cửa sổ đang ở trước thì khung ngoài giữ bàn phím,
 * Compose không nhận phím nào cho tới khi bấm chuột (thử trên Windows 22/12, HANDOFF mục 37).
 */
internal fun focusInside(w: java.awt.Window) {
    fun find(c: java.awt.Component): java.awt.Component? {
        if (c !== w && c.isShowing && c.isFocusable && c.keyListeners.isNotEmpty()) return c
        return (c as? java.awt.Container)?.components?.firstNotNullOfOrNull { find(it) }
    }
    SwingUtilities.invokeLater { (find(w) ?: w.mostRecentFocusOwner ?: w).requestFocus() }
}

/** Sang cửa sổ khác thì menu chuột phải và ô Tìm nhanh tự đóng, như menu của Windows (HANDOFF mục 45). */
@Composable
private fun CloseOnLeave(w: java.awt.Window, app: AppState, menu: MenuHost) {
    DisposableEffect(w) {
        val l = object : java.awt.event.WindowAdapter() {
            override fun windowLostFocus(e: java.awt.event.WindowEvent) {
                menu.close()
                app.paletteOpen = false
            }
        }
        w.addWindowFocusListener(l)
        onDispose { w.removeWindowFocusListener(l) }
    }
}

private fun handleKey(ev: KeyEvent, app: AppState, a: Actions, typingHere: Boolean, menu: MenuHost? = null): Boolean {
    if (ev.type != KeyEventType.KeyDown) return false
    // Esc đóng thứ đang nổi trước, rồi lần sau mới thoát toàn màn hình
    if (ev.key == androidx.compose.ui.input.key.Key.Escape && !app.paletteOpen) {
        if (menu?.open == true) { menu.close(); return true }
        if (app.aiPanel) { app.aiPanel = false; return true }
    }
    return Shortcuts.handle(ev.key.nativeKeyCode, ev.isCtrlPressed, ev.isShiftPressed, ev.isAltPressed, app, a, typingHere)
}

private val quitting = java.util.concurrent.atomic.AtomicBoolean(false)

/**
 * Thoát mà quá 6 giây chưa xong (VLC hay SubAI kẹt lúc đóng, gặp một lần trong bài thử build-30) thì tự tắt hẳn. Trước đó
 * ghi các luồng đang chạy vào exit-stuck.txt trong thư mục dữ liệu, để biết kẹt ở đâu. Chỗ xem dở đã lưu ở đầu quit().
 */
private fun exitGuard() {
    if (quitting.getAndSet(true)) return
    Thread({
        Thread.sleep(6000)
        runCatching {
            val b = StringBuilder(java.time.LocalDateTime.now().toString()).append('\n')
            for ((t, st) in Thread.getAllStackTraces()) if (!t.isDaemon || st.any { it.className.startsWith("app.playerm") || it.className.contains("vlcj") }) {
                b.append(t.name).append('\n')
                st.take(25).forEach { b.append("    ").append(it).append('\n') }
            }
            java.io.File(app.playerm.data.AppDirs.base, "exit-stuck.txt").writeText(b.toString())
        }
        app.playerm.data.ProcGuard.killSelf()
    }, "exit-guard").apply { isDaemon = true }.start()
}

/** Nối sự kiện của VLC vào trạng thái, và phím/chuột trên khung video native. */
private fun wire(app: AppState, player: VideoPlayer, a: Actions) {
    player.onTime = { if (!app.dragging) app.time = it }
    player.onLength = { app.length = it; a.loadChapters() }
    player.onPlaying = { playing ->
        app.playing = playing
        if (playing) {
            player.setVolume(app.volume)
            player.setRate(app.speed)
            if (app.chapters.isEmpty()) a.loadChapters()
            a.loadPendingSub()
            app.ai.onStarted()
            player.setMute(app.muted)
        }
    }
    player.onFinished = { a.onFinished() }
    player.onError = { app.status = "VLC không phát được video này." }

    val surface = player.surface ?: return
    surface.addKeyListener(object : KeyAdapter() {
        override fun keyPressed(e: java.awt.event.KeyEvent) {
            // cách vẽ native: ô video của VLC giữ bàn phím, dùng cùng bảng phím với cửa sổ
            if (Shortcuts.handle(e.keyCode, e.isControlDown, e.isShiftDown, e.isAltDown, app, a, typing = false)) e.consume()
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
