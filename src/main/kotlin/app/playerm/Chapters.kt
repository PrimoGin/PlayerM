package app.playerm

/** Một chương của phim (ms). */
data class Chapter(val start: Long, val end: Long, val name: String)

/** Đoạn mở đầu / kết thúc đang chiếu. [to] = nhảy tới đâu; null = hết phim, sang tập kế. [since] = lúc đoạn bắt đầu. */
data class Skip(val label: String, val to: Long?, val since: Long)

object Chapters {
    // tên chương người ta hay đặt trong .mkv và YouTube: "Opening", "OP", "Intro", "Ending", "ED", "Credits"…
    private val OPEN = Regex("(?i)^\\W*(op|nc-?op|opening|intro|introduction|main title|title sequence|recap|mở đầu|nhạc mở đầu|giới thiệu|片头|オープニング|오프닝)\\b.{0,24}$")
    private val CLOSE = Regex("(?i)^\\W*(ed|nc-?ed|ending|outro|(end|closing) (credits?|titles?)|credits?|preview|next episode|kết thúc|nhạc kết|片尾|エンディング|엔딩)\\b.{0,24}$")
    private val CJK_OPEN = listOf("片头", "オープニング", "오프닝")
    private val CJK_CLOSE = listOf("片尾", "エンディング", "엔딩", "予告")

    fun opening(n: String) = OPEN.matches(n.trim()) || CJK_OPEN.any { n.contains(it) }
    fun closing(n: String) = CLOSE.matches(n.trim()) || CJK_CLOSE.any { n.contains(it) }

    /** [raw]: (bắt đầu, dài hoặc 0, tên) theo thứ tự; giờ kết thúc = đầu chương sau, chương cuối = hết phim. */
    fun of(raw: List<Triple<Long, Long, String>>, length: Long): List<Chapter> {
        val l = raw.filter { it.first >= 0 && (length <= 0 || it.first < length) }.sortedBy { it.first }
        if (l.size < 2) return emptyList()
        return l.mapIndexed { i, (s, d, n) ->
            val end = l.getOrNull(i + 1)?.first ?: if (length > s) length else s + d
            val num = Regex("^(?i)chapter\\s*(\\d+)$").find(n.trim())?.groupValues?.get(1)?.toIntOrNull()
            Chapter(s, end, if (n.isBlank()) "Chương ${i + 1}" else if (num != null) "Chương $num" else n.trim())
        }
    }

    fun at(list: List<Chapter>, t: Long): Chapter? = list.lastOrNull { it.start <= t }

    /** Đoạn bỏ qua được tại [t]; chương dài quá (mở đầu 4 phút, kết thúc 12 phút) thì coi là nội dung, không mời bỏ. */
    fun skip(list: List<Chapter>, t: Long, length: Long, hasNext: Boolean): Skip? {
        val c = at(list, t) ?: return null
        val open = opening(c.name) && c.end - c.start <= 4 * 60_000
        val close = !open && closing(c.name) && c.end - c.start <= 12 * 60_000
        if ((!open && !close) || c.end - t < 1500) return null
        if (length > 0 && c.end >= length - 3000) return if (hasNext) Skip("Tập kế tiếp", null, c.start) else null
        return Skip(if (open) "Bỏ qua mở đầu" else "Bỏ qua kết thúc", c.end, c.start)
    }
}
