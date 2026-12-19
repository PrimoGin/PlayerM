package app.playerm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.darkColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Item
import androidx.compose.ui.window.Menu
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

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

fun main() = application {
    Window(
        onCloseRequest = { exitApplication() },
        title = "PlayerM",
        state = rememberWindowState(size = DpSize(1280.dp, 800.dp)),
    ) {
        MenuBar {
            Menu("Tệp") {
                Item("Mở file…", onClick = {})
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
        PlayerMRoot()
    }
}

@Composable
private fun PlayerMRoot() {
    MaterialTheme(colors = PlayerMColors) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colors.background),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "PlayerM — khung ứng dụng (giai đoạn 1, chưa có trình phát)",
                color = MaterialTheme.colors.onBackground,
                fontSize = 20.sp,
            )
        }
    }
}
