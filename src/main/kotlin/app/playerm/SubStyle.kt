package app.playerm

import androidx.compose.ui.graphics.Color
import app.playerm.data.Settings

/**
 * Kiểu chữ phụ đề AI (HANDOFF mục 36). [scale]: cỡ chữ 50–250%; [bottom]: cách đáy hình 0–80% chiều cao; [color1],
 * [color2]: màu dòng trên / dưới (RRGGBB); [back]: độ đậm nền đen 0–100%. Phụ đề có sẵn trong phim do VLC vẽ, không theo kiểu này.
 */
data class SubStyle(
    val scale: Int = 100,
    val bottom: Int = 5,
    val color1: String = "FFF4FA",
    val color2: String = "B98AE0",
    val back: Int = 60,
) {
    fun save() {
        Settings.putString("subStyle", listOf(scale, bottom, color1, color2, back).joinToString(","))
    }

    companion object {
        /** Màu chọn nhanh: trắng, vàng, xanh lá, xanh dương nhạt, tím, hồng, cam. */
        val COLORS = listOf("FFF4FA", "FFE14D", "8CF07A", "8FD3FF", "B98AE0", "FF9AC8", "FFB46B")

        fun load(): SubStyle {
            val p = Settings.string("subStyle").split(",")
            val d = SubStyle()
            if (p.size != 5) return d
            fun hex(s: String, or: String) = if (s.matches(Regex("[0-9A-Fa-f]{6}"))) s.uppercase() else or
            return SubStyle(
                (p[0].toIntOrNull() ?: d.scale).coerceIn(50, 250), (p[1].toIntOrNull() ?: d.bottom).coerceIn(0, 80),
                hex(p[2], d.color1), hex(p[3], d.color2), (p[4].toIntOrNull() ?: d.back).coerceIn(0, 100),
            )
        }

        fun color(hex: String): Color = Color(0xFF000000 or (hex.toLongOrNull(16) ?: 0xFFFFFF))
    }
}
