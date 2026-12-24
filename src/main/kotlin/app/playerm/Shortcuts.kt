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

    // Theo PotPlayer (Sơn chốt 21/12/2026): A = bản tiếng, Alt+I = phụ đề AI; F = khung hình kế (toàn màn hình là
    // Enter / Alt+Enter / nhấp đúp); Ctrl+K giữ Tìm nhanh; Ctrl+, theo PotPlayer (lùi phụ đề 5 s), Cài đặt sang F5;
    // PgUp/PgDn giữ tập trước / kế tiếp (PotPlayer dùng cho kênh TV, PlayerM không có TV).
    val all: List<Bind> = listOf(
        // ---- phát
        Bind("Phát", "Phát / tạm dừng", listOf(k(AwtKey.VK_SPACE))) { _, a -> a.toggle(); true },
        Bind("Phát", "Khung hình kế", listOf(k(AwtKey.VK_F))) { _, a -> a.frameStep(); true },
        Bind("Phát", "Tua lùi 5 giây", listOf(k(AwtKey.VK_LEFT))) { _, a -> a.seek(-5_000); true },
        Bind("Phát", "Tua tới 5 giây", listOf(k(AwtKey.VK_RIGHT))) { _, a -> a.seek(5_000); true },
        Bind("Phát", "Tua lùi 30 giây", listOf(k(AwtKey.VK_LEFT, ctrl = true))) { _, a -> a.seek(-30_000); true },
        Bind("Phát", "Tua tới 30 giây", listOf(k(AwtKey.VK_RIGHT, ctrl = true))) { _, a -> a.seek(30_000); true },
        Bind("Phát", "Tua lùi 1 phút", listOf(k(AwtKey.VK_LEFT, shift = true))) { _, a -> a.seek(-60_000); true },
        Bind("Phát", "Tua tới 1 phút", listOf(k(AwtKey.VK_RIGHT, shift = true))) { _, a -> a.seek(60_000); true },
        Bind("Phát", "Tua lùi 5 phút", listOf(k(AwtKey.VK_LEFT, ctrl = true, alt = true))) { _, a -> a.seek(-300_000); true },
        Bind("Phát", "Tua tới 5 phút", listOf(k(AwtKey.VK_RIGHT, ctrl = true, alt = true))) { _, a -> a.seek(300_000); true },
        Bind("Phát", "Về đầu phim", listOf(k(AwtKey.VK_BACK_SPACE))) { _, a -> a.jumpTo("start"); true },
        Bind("Phát", "Tới giữa phim", listOf(k(AwtKey.VK_BACK_SPACE, ctrl = true))) { _, a -> a.jumpTo("middle"); true },
        Bind("Phát", "Tới 30 giây trước khi hết", listOf(k(AwtKey.VK_BACK_SPACE, shift = true))) { _, a -> a.jumpTo("end30"); true },
        Bind("Phát", "Tới thời điểm…", listOf(k(AwtKey.VK_G))) { app, _ -> if (app.current != null) app.dialog = Dlg.JumpTime; true },
        Bind("Phát", "Nhanh hơn", listOf(k(AwtKey.VK_C))) { _, a -> a.speedStep(1); true },
        Bind("Phát", "Chậm hơn", listOf(k(AwtKey.VK_X))) { _, a -> a.speedStep(-1); true },
        Bind("Phát", "Tốc độ thường (1x)", listOf(k(AwtKey.VK_Z))) { _, a -> a.speedStep(0); true },
        Bind("Phát", "Tập trước", listOf(k(AwtKey.VK_PAGE_UP))) { _, a -> a.prev(); true },
        Bind("Phát", "Tập kế tiếp", listOf(k(AwtKey.VK_PAGE_DOWN))) { _, a -> a.next(); true },
        Bind("Phát", "Chương trước", listOf(k(AwtKey.VK_PAGE_UP, shift = true))) { _, a -> a.chapter(false); true },
        Bind("Phát", "Chương sau", listOf(k(AwtKey.VK_PAGE_DOWN, shift = true))) { _, a -> a.chapter(true); true },
        Bind("Phát", "Bỏ qua mở đầu / kết thúc", listOf(k(AwtKey.VK_S))) { _, a -> a.skipNow(); true },
        // đúng phím PotPlayer
        Bind("Phát", "Lặp đoạn: đặt điểm đầu (A)", listOf(k(AwtKey.VK_OPEN_BRACKET))) { _, a -> a.abSet(false); true },
        Bind("Phát", "Lặp đoạn: đặt điểm cuối (B)", listOf(k(AwtKey.VK_CLOSE_BRACKET))) { _, a -> a.abSet(true); true },
        Bind("Phát", "Thôi lặp đoạn", listOf(k(AwtKey.VK_BACK_SLASH))) { _, a -> a.abOff(); true },
        // ---- âm thanh
        Bind("Âm thanh", "Tăng âm lượng 5%", listOf(k(AwtKey.VK_UP))) { _, a -> a.volume(5); true },
        Bind("Âm thanh", "Giảm âm lượng 5%", listOf(k(AwtKey.VK_DOWN))) { _, a -> a.volume(-5); true },
        Bind("Âm thanh", "Tắt / bật tiếng", listOf(k(AwtKey.VK_M))) { _, a -> a.mute(); true },
        Bind("Âm thanh", "Bản tiếng kế", listOf(k(AwtKey.VK_A), k(AwtKey.VK_A, alt = true))) { _, a -> a.cycleAudio(); true },
        Bind("Âm thanh", "Tiếng sớm hơn 0,1 giây", listOf(k(AwtKey.VK_COMMA, shift = true))) { _, a -> a.audioDelay(-100); true },
        Bind("Âm thanh", "Tiếng muộn hơn 0,1 giây", listOf(k(AwtKey.VK_PERIOD, shift = true))) { _, a -> a.audioDelay(100); true },
        Bind("Âm thanh", "Đặt lại lệch tiếng", listOf(k(AwtKey.VK_SLASH, shift = true))) { _, a -> a.audioDelay(null); true },
        // ---- phụ đề
        Bind("Phụ đề", "Bật / tắt phụ đề AI", listOf(k(AwtKey.VK_I, alt = true))) { _, a -> a.ai(); true },
        Bind("Phụ đề", "Hiện / ẩn phụ đề", listOf(k(AwtKey.VK_H, alt = true))) { _, a -> a.cc(); true },
        Bind("Phụ đề", "Phụ đề kế", listOf(k(AwtKey.VK_L, alt = true))) { _, a -> a.cycleSub(); true },
        Bind("Phụ đề", "Nạp phụ đề từ file", listOf(k(AwtKey.VK_O, alt = true), k(AwtKey.VK_L))) { _, a -> a.subtitleFile(); true },
        Bind("Phụ đề", "Phụ đề sớm hơn 0,5 giây", listOf(k(AwtKey.VK_COMMA))) { _, a -> a.subDelay(-500); true },
        Bind("Phụ đề", "Phụ đề muộn hơn 0,5 giây", listOf(k(AwtKey.VK_PERIOD))) { _, a -> a.subDelay(500); true },
        Bind("Phụ đề", "Phụ đề sớm hơn 5 giây", listOf(k(AwtKey.VK_COMMA, ctrl = true))) { _, a -> a.subDelay(-5_000); true },
        Bind("Phụ đề", "Phụ đề muộn hơn 5 giây", listOf(k(AwtKey.VK_PERIOD, ctrl = true))) { _, a -> a.subDelay(5_000); true },
        Bind("Phụ đề", "Phụ đề sớm hơn 50 giây", listOf(k(AwtKey.VK_COMMA, alt = true))) { _, a -> a.subDelay(-50_000); true },
        Bind("Phụ đề", "Phụ đề muộn hơn 50 giây", listOf(k(AwtKey.VK_PERIOD, alt = true))) { _, a -> a.subDelay(50_000); true },
        Bind("Phụ đề", "Đặt lại lệch phụ đề", listOf(k(AwtKey.VK_SLASH))) { _, a -> a.subDelay(null); true },
        // cỡ và vị trí chữ, danh sách câu: đúng phím PotPlayer
        Bind("Phụ đề", "Chữ phụ đề AI to hơn", listOf(k(AwtKey.VK_PAGE_UP, alt = true))) { _, a -> a.subSize(10); true },
        Bind("Phụ đề", "Chữ phụ đề AI nhỏ hơn", listOf(k(AwtKey.VK_PAGE_DOWN, alt = true))) { _, a -> a.subSize(-10); true },
        Bind("Phụ đề", "Phụ đề AI lên cao", listOf(k(AwtKey.VK_UP, alt = true))) { _, a -> a.subMove(2); true },
        Bind("Phụ đề", "Phụ đề AI xuống thấp", listOf(k(AwtKey.VK_DOWN, alt = true))) { _, a -> a.subMove(-2); true },
        Bind("Phụ đề", "Phụ đề AI về chỗ cũ", listOf(k(AwtKey.VK_HOME, alt = true))) { app, a ->
            a.style(app.subStyle.copy(bottom = SubStyle().bottom, scale = 100), "Phụ đề AI về cỡ và chỗ mặc định"); true
        },
        Bind("Phụ đề", "Danh sách câu phụ đề AI", listOf(k(AwtKey.VK_E, alt = true))) { _, a -> a.cueList(); true },
        // Sơn duyệt 22/12 16:39: Home / End còn trống, R = lặp lại
        Bind("Phụ đề", "Về đầu câu / câu trước", listOf(k(AwtKey.VK_HOME))) { _, a -> a.cueJump(false); true },
        Bind("Phụ đề", "Tới câu kế", listOf(k(AwtKey.VK_END))) { _, a -> a.cueJump(true); true },
        Bind("Phụ đề", "Lặp lại câu đang nói", listOf(k(AwtKey.VK_R))) { _, a -> a.cueRepeat(); true },
        // ---- xem
        Bind("Xem", "Toàn màn hình", listOf(k(AwtKey.VK_ENTER), k(AwtKey.VK_ENTER, alt = true))) { _, a -> a.fs(); true },
        Bind("Xem", "Thoát toàn màn hình", listOf(k(AwtKey.VK_ESCAPE))) { app, a -> if (app.fullscreen) { a.fs(); true } else false },
        Bind("Xem", "Hiện / ẩn danh sách", listOf(k(AwtKey.VK_TAB), k(AwtKey.VK_F6))) { _, a -> a.lib(); true },
        Bind("Xem", "Luôn nằm trên", listOf(k(AwtKey.VK_T, ctrl = true)), whileTyping = true) { _, a -> a.toggleOnTop(); true },
        Bind("Xem", "Đổi tỉ lệ khung hình", listOf(k(AwtKey.VK_F5, ctrl = true))) { _, a -> a.cycleAspect(); true },
        // Sơn 22/12: phím riêng cho tách danh sách (trước Ctrl+F6 cũng là đổi tỉ lệ)
        Bind("Xem", "Tách / gắn lại danh sách", listOf(k(AwtKey.VK_F6, ctrl = true))) { _, a -> a.toggleDetach(); true },
        Bind("Xem", "Lưu ảnh khung hình", listOf(k(AwtKey.VK_E, ctrl = true))) { _, a -> a.screenshot(copy = false); true },
        Bind("Xem", "Chép khung hình", listOf(k(AwtKey.VK_C, ctrl = true))) { app, a -> if (app.current != null) { a.screenshot(copy = true); true } else false },
        // ---- tệp
        Bind("Tệp", "Mở video", listOf(k(AwtKey.VK_O, ctrl = true), k(AwtKey.VK_F3)), whileTyping = true) { _, a -> a.openFile(); true },
        Bind("Tệp", "Mở thư mục", listOf(k(AwtKey.VK_F2))) { _, a -> a.openFolder(); true },
        Bind("Tệp", "Mở link", listOf(k(AwtKey.VK_U, ctrl = true), k(AwtKey.VK_L, ctrl = true)), whileTyping = true) { app, _ -> app.dialog = Dlg.OpenLink; true },
        // Ctrl+V khi không gõ chữ: dán link để phát (ô nhập vẫn dán bình thường)
        Bind("Tệp", "Dán link để phát", listOf(k(AwtKey.VK_V, ctrl = true))) { app, a ->
            app.dialog == null && !app.paletteOpen && a.pasteLink()
        },
        Bind("Tệp", "Mở lại phim vừa xem", listOf(k(AwtKey.VK_Y, ctrl = true))) { _, a -> a.reopenLast(); true },
        Bind("Tệp", "Đóng video", listOf(k(AwtKey.VK_F4))) { _, a -> a.closeVideo(); true },
        // ---- thư viện (Sơn 22/12)
        Bind("Thư viện", "Lùi về thư mục trước", listOf(k(AwtKey.VK_LEFT, alt = true))) { app, _ -> app.goBack() },
        Bind("Thư viện", "Làm mới danh sách", listOf(k(AwtKey.VK_R, ctrl = true)), whileTyping = true) { app, _ -> app.refresh(); true },
        Bind("Thư viện", "Tìm trong thư mục", listOf(k(AwtKey.VK_F, ctrl = true)), whileTyping = true) { app, _ ->
            app.fullscreen = false
            app.libVisible = true
            app.focusSearch++
            true
        },
        // ---- khác
        Bind("Khác", "Tìm nhanh lệnh và phim", listOf(k(AwtKey.VK_K, ctrl = true)), whileTyping = true) { _, a -> a.palette(); true },
        Bind("Khác", "Cài đặt", listOf(k(AwtKey.VK_F5))) { app, _ -> app.dialog = Dlg.Prefs; true },
    )

    /** Chạy phím [vk] (mã AWT) với các phím bổ trợ; true nếu đã dùng. [typing] = đang gõ chữ trong chính cửa sổ này. */
    fun handle(vk: Int, ctrl: Boolean, shift: Boolean, alt: Boolean, app: AppState, a: Actions, typing: Boolean): Boolean {
        for (b in all) {
            if (b.keys.none { it.vk == vk && it.ctrl == ctrl && it.shift == shift && it.alt == alt }) continue
            // ô Tìm nhanh nằm trong cửa sổ chính, cửa sổ nhận phím trước nó: coi như đang gõ chữ (HANDOFF mục 37)
            if ((typing || app.paletteOpen) && !b.whileTyping) return false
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
        append("Cuộn trên hình: âm lượng\nCuộn trên thanh tua: tới / lùi 5 giây\nCuộn trên nút tốc độ, chuột phải: về 1x (âm lượng: về 100%)\nNhấp đúp vào hình: toàn màn hình\nChuột phải lên hình: menu (chuột phải chỗ khác trên hình: mở lại menu ở đó)\n")
        append("Nút Back bên hông chuột (trên danh sách): lùi thư mục\nKéo thả video, thư mục hoặc phụ đề vào cửa sổ: phát / mở / nạp phụ đề")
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
        AwtKey.VK_SLASH -> "/"
        AwtKey.VK_OPEN_BRACKET -> "["
        AwtKey.VK_CLOSE_BRACKET -> "]"
        AwtKey.VK_BACK_SLASH -> "\\"
        AwtKey.VK_BACK_SPACE -> "Backspace"
        AwtKey.VK_DELETE -> "Delete"
        AwtKey.VK_HOME -> "Home"
        AwtKey.VK_END -> "End"
        else -> AwtKey.getKeyText(vk)
    }
}
