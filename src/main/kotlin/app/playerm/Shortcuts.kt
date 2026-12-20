package app.playerm

import app.playerm.ui.Dlg
import java.awt.event.KeyEvent as AwtKey

/**
 * Bảng phím tắt dùng chung: cửa sổ giao diện (Compose), ô video khi vẽ native (AWT) và trang "Phím tắt" đều đọc từ
 * đây, nên đổi phím (vd. theo PotPlayer) chỉ sửa một chỗ. Mã phím là mã AWT (KeyEvent.VK_*).
 */
object Shortcuts {
    data class Combo(val vk: Int, val ctrl: Boolean = false, val shift: Boolean = false, val alt: Boolean = false) {
        val text: String
            get() = buildString {
                if (ctrl) append("Ctrl+")
                if (alt) append("Alt+")
                if (shift) append("Shift+")
                append(keyName(vk))
            }
    }

    class Bind(
        val group: String,
        val label: String,
        val keys: List<Combo>,
        /** Chạy được khi đang gõ chữ trong ô nhập không (chỉ các phím có Ctrl). */
        val whileTyping: Boolean = false,
        /** Trả false = không dùng phím này lúc này (để phím đi tiếp, vd. Esc khi không toàn màn hình). */
        val run: (AppState, Actions) -> Boolean,
    )

    private fun k(vk: Int, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false) = Combo(vk, ctrl, shift, alt)

    val all: List<Bind> = listOf(
        Bind("Phát", "Phát / tạm dừng", listOf(k(AwtKey.VK_SPACE))) { _, a -> a.toggle(); true },
        Bind("Phát", "Tua lùi 10 giây", listOf(k(AwtKey.VK_LEFT))) { _, a -> a.seek(-10_000); true },
        Bind("Phát", "Tua tới 10 giây", listOf(k(AwtKey.VK_RIGHT))) { _, a -> a.seek(10_000); true },
        Bind("Phát", "Tập trước", listOf(k(AwtKey.VK_PAGE_UP))) { _, a -> a.prev(); true },
        Bind("Phát", "Tập kế tiếp", listOf(k(AwtKey.VK_PAGE_DOWN))) { _, a -> a.next(); true },
        Bind("Âm thanh", "Tăng âm lượng 5%", listOf(k(AwtKey.VK_UP))) { _, a -> a.volume(5); true },
        Bind("Âm thanh", "Giảm âm lượng 5%", listOf(k(AwtKey.VK_DOWN))) { _, a -> a.volume(-5); true },
        Bind("Âm thanh", "Tắt / bật tiếng", listOf(k(AwtKey.VK_M))) { _, a -> a.mute(); true },
        Bind("Xem", "Toàn màn hình", listOf(k(AwtKey.VK_F), k(AwtKey.VK_ENTER))) { _, a -> a.fs(); true },
        Bind("Xem", "Thoát toàn màn hình", listOf(k(AwtKey.VK_ESCAPE))) { app, a -> if (app.fullscreen) { a.fs(); true } else false },
        Bind("Xem", "Hiện / ẩn danh sách", listOf(k(AwtKey.VK_TAB))) { _, a -> a.lib(); true },
        Bind("Phụ đề", "Bật / tắt phụ đề AI", listOf(k(AwtKey.VK_A))) { _, a -> a.ai(); true },
        Bind("Tệp", "Mở video", listOf(k(AwtKey.VK_O, ctrl = true)), whileTyping = true) { _, a -> a.openFile(); true },
        Bind("Tệp", "Mở link", listOf(k(AwtKey.VK_L, ctrl = true)), whileTyping = true) { app, _ -> app.dialog = Dlg.OpenLink; true },
        // Ctrl+V khi không gõ chữ: dán link để phát (ô nhập vẫn dán bình thường)
        Bind("Tệp", "Dán link để phát", listOf(k(AwtKey.VK_V, ctrl = true))) { app, a ->
            app.dialog == null && !app.paletteOpen && a.pasteLink()
        },
        Bind("Khác", "Tìm nhanh lệnh và phim", listOf(k(AwtKey.VK_K, ctrl = true)), whileTyping = true) { _, a -> a.palette(); true },
        Bind("Khác", "Cài đặt", listOf(k(AwtKey.VK_COMMA, ctrl = true)), whileTyping = true) { app, _ -> app.dialog = Dlg.Prefs; true },
    )

    /** Chạy phím [vk] (mã AWT) với các phím bổ trợ; true nếu đã dùng. */
    fun handle(vk: Int, ctrl: Boolean, shift: Boolean, alt: Boolean, app: AppState, a: Actions): Boolean {
        for (b in all) {
            if (b.keys.none { it.vk == vk && it.ctrl == ctrl && it.shift == shift && it.alt == alt }) continue
            if (app.typing && !b.whileTyping) return false
            return b.run(app, a)
        }
        return false
    }

    /** Chữ cho trang "Phím tắt", theo nhóm. */
    fun helpText(): String = buildString {
        for ((g, list) in all.groupBy { it.group }) {
            if (isNotEmpty()) append('\n')
            append(g.uppercase()).append('\n')
            for (b in list) append(b.keys.joinToString(" / ") { it.text }).append(": ").append(b.label).append('\n')
        }
        append("\nCHUỘT\n")
        append("Cuộn trên hình: âm lượng\nNhấp đúp vào hình: toàn màn hình\nChuột phải lên hình: menu")
    }

    /** Chữ phím đầu tiên của lệnh [label] (để menu ghi bên phải). */
    fun hint(label: String): String = all.firstOrNull { it.label == label }?.keys?.firstOrNull()?.text ?: ""

    fun keyName(vk: Int): String = when (vk) {
        AwtKey.VK_SPACE -> "Space"
        AwtKey.VK_LEFT -> "←"
        AwtKey.VK_RIGHT -> "→"
        AwtKey.VK_UP -> "↑"
        AwtKey.VK_DOWN -> "↓"
        AwtKey.VK_PAGE_UP -> "PgUp"
        AwtKey.VK_PAGE_DOWN -> "PgDn"
        AwtKey.VK_ENTER -> "Enter"
        AwtKey.VK_ESCAPE -> "Esc"
        AwtKey.VK_TAB -> "Tab"
        AwtKey.VK_COMMA -> ","
        AwtKey.VK_PERIOD -> "."
        AwtKey.VK_BACK_SPACE -> "Backspace"
        AwtKey.VK_DELETE -> "Delete"
        AwtKey.VK_HOME -> "Home"
        AwtKey.VK_END -> "End"
        else -> AwtKey.getKeyText(vk)
    }
}
