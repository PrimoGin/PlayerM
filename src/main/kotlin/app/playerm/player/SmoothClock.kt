package app.playerm.player

/**
 * Đồng hồ phát mịn (HANDOFF mục 34). VLC 3 báo giờ theo nhịp khoảng 250 ms; giữa hai nhịp thì cộng thêm thời gian đã
 * trôi × tốc độ phát. Quá 1 giây không có nhịp mới (đang chờ mạng) thì thôi cộng. Nhịp mới chậm hơn số đã báo một chút
 * thì đứng yên chờ, không lùi, để phụ đề không chớp; lùi nhiều là vừa tua.
 */
class SmoothClock(private val nano: () -> Long = System::nanoTime) {
    private var tickMs = -1L
    private var tickAt = 0L
    private var running = false
    private var stalled = false
    private var last = -1L
    private var rate = 1f

    @Synchronized fun tick(ms: Long) { tickMs = ms; tickAt = nano() }

    @Synchronized fun run(on: Boolean) {
        // chạy tiếp sau khi dừng: tính lại từ lúc này, không cộng khoảng đã dừng
        if (on && !running) tickAt = nano()
        running = on
    }

    /** Đổi tốc độ phát: chốt giờ tới lúc này theo tốc độ cũ rồi mới tính theo tốc độ mới. */
    @Synchronized fun speed(r: Float) {
        if (tickMs >= 0 && r != rate) { tickMs = now(tickMs); tickAt = nano() }
        rate = r
    }

    @Synchronized fun stall(on: Boolean) {
        if (!on && stalled) tickAt = nano()
        stalled = on
    }

    @Synchronized fun reset() { tickMs = -1; last = -1; running = false; stalled = false }

    /** [raw] = giờ VLC đang báo (dùng khi chưa có nhịp nào). */
    @Synchronized fun now(raw: Long): Long {
        if (tickMs < 0) return raw
        // vừa tua mà nhịp mới chưa tới: tin số VLC
        val base = if (kotlin.math.abs(raw - tickMs) > 1500) raw.also { tickMs = raw; tickAt = nano() } else tickMs
        val gone = if (running && !stalled) ((nano() - tickAt) / 1_000_000).coerceIn(0, 1000) else 0L
        val t = base + (gone * rate).toLong()
        if (last >= 0 && t < last && last - t < 400) return last
        last = t
        return t
    }
}
