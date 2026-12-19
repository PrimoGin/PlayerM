package app.playerm

import androidx.compose.material.MaterialTheme
import androidx.compose.material.darkColors
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.playerm.player.PlayerScreen
import app.playerm.player.VideoPlayer
import app.playerm.player.VlcSetup
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

// Bảng màu bộ Kỳ lân lấy từ readerPM (HANDOFF mục 3).
private val PlayerMColors = darkColors(
    background = Color(0xFF15122B),
    surface = Color(0xFF211D40),
    primary = Color(0xFFE6468E),
    secondary = Color(0xFFB98AE0),
    onBackground = Color(0xFFFFF4FA),
    onSurface = Color(0xFFFFF4FA),
    onPrimary = Color(0xFFFFF4FA),
)

fun main() {
    VlcSetup.configure()
    application {
        var current by remember { mutableStateOf<String?>(null) }
        val player = remember { VideoPlayer() }
        DisposableEffect(Unit) { onDispose { player.release() } }

        Window(
            onCloseRequest = { exitApplication() },
            title = "PlayerM",
            state = rememberWindowState(size = DpSize(1280.dp, 800.dp)),
        ) {
            MenuBar {
                Menu("Tệp") {
                    Item("Mở video…", onClick = {
                        chooseVideo(window)?.let { path ->
                            current = path
                            player.open(path)
                        }
                    })
                    Item("Thoát", onClick = { exitApplication() })
                }
                Menu("Sửa") {
                    Item("Tài khoản PikPak…", onClick = {})
                    Item("Thêm NAS (SMB)…", onClick = {})
                    Item("Thư mục trên máy…", onClick = {})
                    Item("Phụ đề AI và mô hình…", onClick = {})
                    Item("Khoá Gemini…", onClick = {})
                    Item("Cài đặt", onClick = {})
                }
                Menu("Phát") {}
                Menu("Phụ đề") {}
                Menu("Xem") {}
                Menu("Trợ giúp") {}
            }
            MaterialTheme(colors = PlayerMColors) {
                PlayerScreen(player, current)
            }
        }
    }
}

/** Hộp chọn file video của hệ điều hành; trả về đường dẫn hoặc null nếu huỷ. */
private fun chooseVideo(owner: Frame): String? {
    val dialog = FileDialog(owner, "Mở video", FileDialog.LOAD)
    dialog.isVisible = true
    val name = dialog.file ?: return null
    return File(dialog.directory, name).absolutePath
}
