package app.playerm.player

import java.awt.GraphicsEnvironment

/** Cỡ khung hình xin VLC trả về ở cách vẽ "PlayerM vẽ hình" (HANDOFF mục 36). */
object FrameSize {
    /** Màn hình lớn nhất đang cắm (điểm ảnh thật). Không hỏi được thì coi như 1920×1080. */
    fun screen(): Pair<Int, Int> = runCatching {
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.displayMode }
            .maxBy { it.width.toLong() * it.height }.let { it.width to it.height }
    }.getOrNull()?.takeIf { it.first > 0 && it.second > 0 } ?: (1920 to 1080)

    /** Thu [w]×[h] cho vừa [screen], giữ tỉ lệ, số chẵn. Không bao giờ phóng to; hơn màn hình dưới 15% thì để nguyên. */
    fun fit(w: Int, h: Int, screen: Pair<Int, Int>): Pair<Int, Int> {
        if (w <= 0 || h <= 0) return w to h
        // màn hình dọc hay ngang đều được: phim ngang so với cạnh dài
        val sw = maxOf(screen.first, screen.second)
        val sh = minOf(screen.first, screen.second)
        val k = if (w >= h) minOf(sw.toDouble() / w, sh.toDouble() / h) else minOf(sh.toDouble() / w, sw.toDouble() / h)
        if (k >= 0.87) return w to h
        return ((w * k).toInt() / 2 * 2).coerceAtLeast(2) to ((h * k).toInt() / 2 * 2).coerceAtLeast(2)
    }
}
