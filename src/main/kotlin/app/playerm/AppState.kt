package app.playerm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.playerm.ui.PickReq
import app.playerm.data.Entry
import app.playerm.data.LocalSource
import app.playerm.data.MediaSource
import app.playerm.data.NasSource
import app.playerm.data.PikPakSource
import app.playerm.data.Services
import app.playerm.data.WebSource
import app.playerm.data.Settings
import app.playerm.ui.Dlg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 3f, 4f)

/** Một thông báo trên video; [volume] khác null thì hiện vạch âm lượng. */
data class IslandMsg(val id: Long, val text: String, val error: Boolean, val volume: Int? = null)

val TABS = listOf("local" to "Trên máy", "pk" to "PikPak", "nas" to "NAS", "web" to "Link")

/** Toàn bộ trạng thái giao diện. Chỉ đọc/ghi trên luồng giao diện. */
class AppState {
    val local = LocalSource()
    val nas = NasSource()
    val pikpak = PikPakSource(Services.pikpak)
    val web = WebSource()

    fun source(id: String): MediaSource = when (id) {
        "pk" -> pikpak
        "nas" -> nas
        "web" -> web
        else -> local
    }

    // ---- thư viện
    var tab by mutableStateOf("local")
    val stacks = mutableStateMapOf<String, List<Entry>>()
    var listing by mutableStateOf<List<Entry>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    var reloadTick by mutableStateOf(0)
    /** Tăng mỗi khi danh sách mới hiện ra, để các hàng trượt vào. */
    var listGen by mutableStateOf(0)
    var listShownAt = 0L
    /** Hướng trượt của danh sách: 1 = sang phải / vào sâu, -1 = sang trái / lùi ra. */
    var navDir by mutableStateOf(1)
    /** Số lần tải hỏng liên tiếp ở thư mục hiện tại (để giãn thời gian tự thử lại). */
    var fails by mutableStateOf(0)
    private var failKey = ""
    var dataTick by mutableStateOf(0)
    private val cache = HashMap<String, List<Entry>>()

    // ---- trình phát
    var current by mutableStateOf<Entry?>(null)
    var time by mutableStateOf(0L)
    var length by mutableStateOf(0L)
    var playing by mutableStateOf(false)
    var dragging by mutableStateOf(false)
    var dragFrac by mutableStateOf(0f)
    var volume by mutableStateOf(Settings.volume)
    var speedIdx by mutableStateOf(SPEEDS.indexOf(1f))
    /** Lệch phụ đề (ms, + = phụ đề muộn hơn) và lệch tiếng, theo phím , . / như PotPlayer; áp cả phụ đề AI. */
    var subDelayMs by mutableStateOf(0L)
    var audioDelayMs by mutableStateOf(0L)
    /** Cửa sổ luôn nằm trên (Ctrl+T). */
    var onTop by mutableStateOf(false)
    var ccOn by mutableStateOf(true)
    var aiOn by mutableStateOf(false)
    /** Phụ đề AI (Actions tạo và gán). */
    lateinit var ai: AiSubs
    /** Các thao tác (Actions tự gán), để hộp thoại gọi được. */
    lateinit var actions: Actions
    var muted by mutableStateOf(false)
    /** Tỉ lệ khung hình: auto, 16:9, 4:3, 21:9, fill (kéo giãn). */
    var aspect by mutableStateOf("auto")
    /** Danh sách đang phát (để chuyển tập trước/sau). */
    var queue: List<Entry> = emptyList()
    /** Lặp lại: off, one (một video), all (cả danh sách). */
    var repeat by mutableStateOf(Settings.string("repeat").ifEmpty { "off" })
    var autoNext by mutableStateOf(Settings.string("autoNext") != "0")

    // ---- sắp xếp thư viện (Lucian #317): name, date, size
    var sortKey by mutableStateOf(Settings.string("sortKey").ifEmpty { "name" })
    var sortAsc by mutableStateOf(Settings.string("sortAsc") != "0")

    // ---- danh sách tách ra cửa sổ riêng
    var libDetached by mutableStateOf(Settings.string("libDetached") == "1")

    /** Bảng phụ đề AI phía trên nút AI đang mở (cách vẽ "PlayerM vẽ hình"). */
    var aiPanel by mutableStateOf(false)

    /** Ô tìm nhanh Ctrl+K (Lucian #046). */
    var paletteOpen by mutableStateOf(false)

    // ---- khung
    var libVisible by mutableStateOf(true)
    var fullscreen by mutableStateOf(false)
    var typing by mutableStateOf(false)
    var dialog by mutableStateOf<Dlg?>(null)
    /** Hộp chọn file/thư mục kiểu PlayerM đang mở (thay hộp của Windows/Swing); null = không. */
    var pick by mutableStateOf<PickReq?>(null)
    var statusText by mutableStateOf("")
    /** Thông báo đang hiện trên video (Dynamic Island); null = ẩn. */
    var island by mutableStateOf<IslandMsg?>(null)
    /** Thông báo cuối, để viên thuốc còn chữ trong lúc mờ đi. */
    var lastIsland: IslandMsg? = null
    private var islandSeq = 0L

    /** Gán chữ vào đây để hiện thông báo (trên video, hoặc thanh trên ở cách vẽ native). */
    var status: String
        get() = statusText
        set(v) {
            statusText = v
            if (v.isNotEmpty()) notify(v)
        }

    fun notify(text: String, error: Boolean = looksLikeError(text)) {
        val cur = island
        val vol = if (text.startsWith("Âm lượng")) volume else null
        // Âm lượng đổi liên tục: giữ nguyên thông báo, chỉ cho vạch chạy theo.
        val m = if (vol != null && cur?.volume != null) cur.copy(text = text, volume = vol)
        else IslandMsg(++islandSeq, text, error, vol)
        island = m
        lastIsland = m
    }

    private fun looksLikeError(t: String) =
        t.startsWith("Không") || t.contains("lỗi", ignoreCase = true) || t.startsWith("VLC không")
    /** Lần cuối rê chuột trên video (để hiện lại lớp điều khiển). */
    var lastMove by mutableStateOf(0L)

    // ---- phụ đề AI: dòng trên (lớn, trắng) và dòng dưới (nhỏ, tím)
    var subLine1 by mutableStateOf("")
    var subLine2 by mutableStateOf("")

    /** Kiểu chữ phụ đề AI (hộp Kiểu chữ, Alt+PgUp / PgDn, Alt+↑ / ↓). */
    var subStyle by mutableStateOf(SubStyle.load())

    /** Danh sách câu phụ đề AI bên phải hình (Alt+E); [typingCue] = đang gõ ở ô tìm của nó. */
    var cueList by mutableStateOf(Settings.string("cueList") == "1")
    var typingCue by mutableStateOf(false)
    /** Câu phụ đề đang lặp lại (phím R); null = không lặp. */
    var loopCue by mutableStateOf<AiCue?>(null)
    /** Lặp đoạn A–B (phím [ và ]), ms; -1 = chưa đặt. */
    var abA by mutableStateOf(-1L)
    var abB by mutableStateOf(-1L)
    /** Hẹn giờ tắt: lúc tắt (ms, 0 = không hẹn), hoặc hết phim đang xem. */
    var sleepAt by mutableStateOf(0L)
    var sleepAtEnd by mutableStateOf(false)
    /** Đến giờ thì đóng luôn PlayerM (không thì chỉ dừng phim). */
    var sleepQuit by mutableStateOf(Settings.string("sleepQuit") == "1")
    /** Nhờ Main đóng app như bấm nút ✕. */
    var quitAsked by mutableStateOf(false)
    /** Các chương của phim đang phát (rỗng = phim không chia chương). */
    var chapters by mutableStateOf<List<Chapter>>(emptyList())
    /** Đoạn mở đầu / kết thúc đang chiếu, để mời bỏ qua. */
    val skip: Skip? get() {
        if (chapters.isEmpty() || current == null) return null
        val i = queue.indexOfFirst { it.key == current?.key }
        return Chapters.skip(chapters, time, length, i >= 0 && i + 1 < queue.size)
    }
    /** Chuột đang ở thanh tua / âm lượng / tốc độ: lăn chuột ở đó không đổi âm lượng của khung video. */
    var wheelOver = false
    /** Thư mục PikPak của danh sách đang phát (PikPak không cho biết thư mục của một file), để tìm bảng tên riêng. */
    var pkFolder: Entry? = null

    val speed: Float get() = SPEEDS[speedIdx]

    fun stack(t: String = tab): List<Entry> = stacks[t] ?: emptyList()

    fun stackKey(t: String = tab): String = t + "|" + stack(t).joinToString("/") { it.nasId + ":" + it.loc }

    fun enter(e: Entry) {
        navDir = 1
        stacks[tab] = stack() + e
        query = ""
    }

    fun goTo(depth: Int) {
        navDir = -1
        stacks[tab] = stack().take(depth)
    }

    /** Lùi một cấp thư mục (nút ←, Alt+←, nút Back của chuột). false = đang ở gốc. */
    fun goBack(): Boolean {
        val s = stack()
        if (s.isEmpty()) return false
        goTo(s.size - 1)
        query = ""
        return true
    }

    /** Tăng lên để ô tìm trong thư viện (hay ô dán link ở tab Link) nhận con trỏ (Ctrl+F). */
    var focusSearch by mutableStateOf(0)

    fun selectTab(id: String) {
        if (id == tab) return
        val from = TABS.indexOfFirst { it.first == tab }
        val to = TABS.indexOfFirst { it.first == id }
        navDir = if (to >= from) 1 else -1
        tab = id
        query = ""
    }

    private fun show(list: List<Entry>) {
        listing = list
        listShownAt = System.currentTimeMillis()
        listGen++
    }

    fun refresh() {
        cache.remove(stackKey())
        reloadTick++
    }

    /** Bỏ bộ nhớ đệm của một nguồn (sau khi đổi tài khoản, NAS, thư mục). */
    fun invalidate(tabId: String) {
        cache.keys.removeAll { it.startsWith("$tabId|") }
        dataTick++
        if (tab == tabId) reloadTick++
    }

    suspend fun load() {
        val t = tab
        val key = stackKey(t)
        cache[key]?.let {
            show(it)
            error = null
            loading = false
            return
        }
        loading = true
        error = null
        listing = emptyList()
        try {
            val folder = stack(t).lastOrNull()
            val r = withContext(Dispatchers.IO) { source(t).list(folder) }
            cache[key] = r
            fails = 0
            if (stackKey() == key) show(r)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (failKey == key) fails++ else { failKey = key; fails = 1 }
            if (stackKey() == key) error = e.message ?: e.toString()
        } finally {
            if (stackKey() == key) loading = false
        }
    }
}
