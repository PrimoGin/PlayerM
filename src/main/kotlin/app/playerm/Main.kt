package app.playerm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import app.playerm.ui.Dlg
import app.playerm.ui.LibraryPanel
import app.playerm.ui.Pal
import app.playerm.ui.PlayerMColors
import app.playerm.ui.PlayerPane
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

        Window(
            onCloseRequest = { quit() },
            title = app.current?.let { "PlayerM — ${it.name}" } ?: "PlayerM",
            state = winState,
            onPreviewKeyEvent = { handleKey(it, app, actions) },
        ) {
            frameRef[0] = window
            LaunchedEffect(app.fullscreen) {
                if (app.fullscreen) {
                    if (winState.placement != WindowPlacement.Fullscreen) prevPlacement[0] = winState.placement
                    winState.placement = WindowPlacement.Fullscreen
                } else if (winState.placement == WindowPlacement.Fullscreen) {
                    winState.placement = prevPlacement[0]
                }
            }
            if (!app.fullscreen) AppMenu(app, actions) { quit() }
            MaterialTheme(colors = PlayerMColors) {
                MainScreen(app, player, actions)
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

@Composable
private fun FrameWindowScope.AppMenu(app: AppState, a: Actions, quit: () -> Unit) {
    MenuBar {
        Menu("Tệp") {
            Item("Mở video…", shortcut = KeyShortcut(Key.O, ctrl = true), onClick = { a.openFile() })
            Item("Mở thư mục…", onClick = { a.openFolder() })
            Separator()
            Item("Thoát", onClick = quit)
        }
        Menu("Sửa") {
            Item("Tài khoản PikPak…", onClick = { app.dialog = Dlg.PikPak })
            Item("NAS (SMB / WebDAV / FTP)…", onClick = { app.dialog = Dlg.NasEdit })
            Item("Thư mục trên máy…", onClick = { app.dialog = Dlg.Folders })
            Separator()
            Item("Phụ đề AI và mô hình…", onClick = { app.dialog = Dlg.Models })
            Item("Khoá Gemini…", onClick = { app.dialog = Dlg.Gemini })
            Separator()
            Item("Cài đặt…", onClick = { app.dialog = Dlg.Prefs })
        }
        Menu("Phát") {
            Item("Phát / Dừng   (Space)", onClick = { a.toggle() })
            Item("Tua lùi 10 s   (←)", onClick = { a.seek(-10_000) })
            Item("Tua tới 10 s   (→)", onClick = { a.seek(10_000) })
            Item("Tăng âm lượng   (↑)", onClick = { a.volume(10) })
            Item("Giảm âm lượng   (↓)", onClick = { a.volume(-10) })
            Item("Đổi tốc độ", onClick = { a.nextSpeed() })
        }
        Menu("Phụ đề") {
            Item("Bật / tắt phụ đề thường (CC)", onClick = { a.cc() })
            Item("Nạp phụ đề từ file…", onClick = { a.subtitleFile() })
            Separator()
            Item("Phụ đề AI và mô hình…", onClick = { app.dialog = Dlg.Models })
        }
        Menu("Xem") {
            Item("Hiện / ẩn thư viện   (Tab)", onClick = { a.lib() })
            Item("Toàn màn hình   (F)", onClick = { a.fs() })
        }
        Menu("Trợ giúp") {
            Item("Phím tắt", onClick = { app.dialog = Dlg.Info("Phím tắt", SHORTCUTS) })
            Item("Giới thiệu PlayerM", onClick = { app.dialog = Dlg.Info("Giới thiệu PlayerM", ABOUT) })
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
