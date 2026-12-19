package app.playerm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.playerm.data.Settings
import app.playerm.player.VideoPlayer
import app.playerm.player.VlcSetup
import app.playerm.ui.AppDialogs
import app.playerm.ui.CustomTitleBar
import app.playerm.ui.ResizeEdges
import app.playerm.ui.WindowCtl
import app.playerm.ui.DarkTitleBar
import app.playerm.ui.MenuEntry
import app.playerm.ui.Dlg
import app.playerm.ui.LibraryPanel
import app.playerm.ui.Pal
import app.playerm.ui.PlayerMColors
import app.playerm.ui.PlayerPane
import kotlinx.coroutines.delay
import java.awt.Frame
import java.awt.event.KeyAdapter
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JPopupMenu
import javax.swing.ToolTipManager
import javax.swing.UIManager

fun main() {
    VlcSetup.configure()
    // Khung video là thành phần native: menu và tooltip phải là cửa sổ nặng để không bị video che.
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

        fun quit() {
            actions.saveResume()
            player.release()
            exitApplication()
        }

        val menuList = remember { menus(app, actions) { quit() } }
        val chrome = remember { WindowCtl { frameRef[0] } }
        // Cách vẽ trực tiếp: toàn màn hình là một cửa sổ riêng không viền, cửa sổ chính tạm ẩn.
        val directFs = player.direct && app.fullscreen

        Window(
            onCloseRequest = { quit() },
            title = app.current?.let { "PlayerM — ${it.name}" } ?: "PlayerM",
            state = winState,
            visible = !directFs,
            // Cách vẽ trực tiếp: bỏ khung Windows, tự vẽ thanh tiêu đề kiểu PotPlayer.
            undecorated = player.direct,
            onPreviewKeyEvent = { handleKey(it, app, actions) },
        ) {
            frameRef[0] = window
            LaunchedEffect(directFs) {
                if (!directFs && !player.direct) {
                    delay(80)
                    DarkTitleBar.apply(window)
                }
            }
            if (!player.direct) {
                // Cách vẽ native: toàn màn hình bằng chính cửa sổ này.
                LaunchedEffect(app.fullscreen) {
                    if (app.fullscreen) {
                        if (winState.placement != WindowPlacement.Fullscreen) prevPlacement[0] = winState.placement
                        winState.placement = WindowPlacement.Fullscreen
                    } else if (winState.placement == WindowPlacement.Fullscreen) {
                        winState.placement = prevPlacement[0]
                    }
                }
                if (!app.fullscreen) SwingMenu(menuList)
            }
            MaterialTheme(colors = PlayerMColors) {
                if (player.direct) {
                    Box(Modifier.fillMaxSize().background(Pal.bg).border(1.dp, Pal.line)) {
                        Column(Modifier.fillMaxSize()) {
                            CustomTitleBar(
                                title = app.current?.name ?: "PlayerM",
                                ctl = chrome,
                                menus = menuList,
                                onFullscreen = { actions.fs() },
                                onClose = { quit() },
                            )
                            MainScreen(app, player, actions)
                        }
                        ResizeEdges(chrome, enabled = !chrome.maximized)
                    }
                } else {
                    MainScreen(app, player, actions)
                }
            }
        }

        if (directFs) {
            Window(
                onCloseRequest = { app.fullscreen = false },
                title = app.current?.name ?: "PlayerM",
                undecorated = true,
                state = rememberWindowState(placement = WindowPlacement.Fullscreen),
                onPreviewKeyEvent = { handleKey(it, app, actions) },
            ) {
                MaterialTheme(colors = PlayerMColors) {
                    PlayerPane(app, player, actions, Modifier.fillMaxSize())
                }
            }
        }
        AppDialogs(app)
    }
}

@Composable
private fun MainScreen(app: AppState, player: VideoPlayer, actions: Actions) {
    Row(Modifier.fillMaxSize().background(Pal.bg)) {
        if (app.libVisible && !app.fullscreen) {
            LibraryPanel(app, actions)
            Box(Modifier.width(1.dp).fillMaxHeight().background(Pal.line))
        }
        PlayerPane(app, player, actions, Modifier.weight(1f))
    }
}

/** Danh sách menu dùng chung cho menu Compose (tối) và menu Swing (cách vẽ native). */
private fun menus(app: AppState, a: Actions, quit: () -> Unit): List<Pair<String, List<MenuEntry>>> = listOf(
    "Tệp" to listOf(
        MenuEntry("Mở video…", "Ctrl+O") { a.openFile() },
        MenuEntry("Mở thư mục…") { a.openFolder() },
        MenuEntry(sep = true),
        MenuEntry("Thoát") { quit() },
    ),
    "Sửa" to listOf(
        MenuEntry("Tài khoản PikPak…") { app.dialog = Dlg.PikPak },
        MenuEntry("NAS (SMB / WebDAV / FTP)…") { app.dialog = Dlg.NasEdit },
        MenuEntry("Thư mục trên máy…") { app.dialog = Dlg.Folders },
        MenuEntry(sep = true),
        MenuEntry("Phụ đề AI và mô hình…") { app.dialog = Dlg.Models },
        MenuEntry("Khoá Gemini…") { app.dialog = Dlg.Gemini },
        MenuEntry(sep = true),
        MenuEntry("Cài đặt…") { app.dialog = Dlg.Prefs },
    ),
    "Phát" to listOf(
        MenuEntry("Phát / Dừng", "Space") { a.toggle() },
        MenuEntry("Tua lùi 10 s", "←") { a.seek(-10_000) },
        MenuEntry("Tua tới 10 s", "→") { a.seek(10_000) },
        MenuEntry("Tăng âm lượng", "↑") { a.volume(10) },
        MenuEntry("Giảm âm lượng", "↓") { a.volume(-10) },
        MenuEntry("Đổi tốc độ") { a.nextSpeed() },
    ),
    "Phụ đề" to listOf(
        MenuEntry("Bật / tắt phụ đề thường (CC)") { a.cc() },
        MenuEntry("Nạp phụ đề từ file…") { a.subtitleFile() },
        MenuEntry(sep = true),
        MenuEntry("Phụ đề AI và mô hình…") { app.dialog = Dlg.Models },
    ),
    "Xem" to listOf(
        MenuEntry("Hiện / ẩn thư viện", "Tab") { a.lib() },
        MenuEntry("Toàn màn hình", "F") { a.fs() },
    ),
    "Trợ giúp" to listOf(
        MenuEntry("Phím tắt") { app.dialog = Dlg.Info("Phím tắt", SHORTCUTS) },
        MenuEntry("Giới thiệu PlayerM") { app.dialog = Dlg.Info("Giới thiệu PlayerM", ABOUT) },
    ),
)

/** Menu Swing của Windows (chỉ dùng ở cách vẽ native, vì menu Compose sẽ bị video che). */
@Composable
private fun FrameWindowScope.SwingMenu(list: List<Pair<String, List<MenuEntry>>>) {
    MenuBar {
        for ((title, items) in list) {
            Menu(title) {
                for (it in items) {
                    when {
                        it.sep -> Separator()
                        it.hint == "Ctrl+O" -> Item(it.text, shortcut = KeyShortcut(Key.O, ctrl = true), onClick = it.action)
                        it.hint.isNotEmpty() -> Item("${it.text}   (${it.hint})", onClick = it.action)
                        else -> Item(it.text, onClick = it.action)
                    }
                }
            }
        }
    }
}

private const val SHORTCUTS =
    "Space: phát / dừng\n" +
        "← / →: tua 10 giây\n" +
        "↑ / ↓: âm lượng\n" +
        "F: toàn màn hình (Esc để thoát)\n" +
        "A: phụ đề AI (từ đợt 2)\n" +
        "Tab: hiện / ẩn thư viện\n" +
        "Ctrl+O: mở video\n" +
        "Nhấp đúp vào video: toàn màn hình"

private const val ABOUT =
    "PlayerM: trình phát video cho Windows, tách từ readerPM.\n\n" +
        "Phát phim trên máy, trên NAS (SMB, WebDAV, FTP) và PikPak.\n" +
        "Phát bằng VLC (libVLC) qua thư viện vlcj.\n" +
        "Dữ liệu và cài đặt lưu ở %LOCALAPPDATA%\\PlayerM."

/** Phím tắt khi cửa sổ giao diện có tiêu điểm. */
private fun handleKey(ev: KeyEvent, app: AppState, a: Actions): Boolean {
    if (ev.type != KeyEventType.KeyDown) return false
    if (ev.isCtrlPressed && ev.key == Key.O) {
        a.openFile()
        return true
    }
    if (ev.isCtrlPressed || ev.isAltPressed) return false
    if (app.typing) return false
    when (ev.key) {
        Key.Spacebar -> a.toggle()
        Key.DirectionLeft -> a.seek(-10_000)
        Key.DirectionRight -> a.seek(10_000)
        Key.DirectionUp -> a.volume(10)
        Key.DirectionDown -> a.volume(-10)
        Key.F -> a.fs()
        Key.A -> a.ai()
        Key.Tab -> a.lib()
        Key.Escape -> if (app.fullscreen) a.fs() else return false
        else -> return false
    }
    return true
}

/** Nối sự kiện của VLC vào trạng thái, và phím/chuột trên khung video. */
private fun wire(app: AppState, player: VideoPlayer, a: Actions) {
    player.onTime = { if (!app.dragging) app.time = it }
    player.onLength = { app.length = it }
    player.onPlaying = { playing ->
        app.playing = playing
        if (playing) {
            player.setVolume(app.volume)
            player.setRate(app.speed)
        }
    }
    player.onFinished = { Settings.removeResume(app.current?.key) }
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
                java.awt.event.KeyEvent.VK_F -> a.fs()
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
