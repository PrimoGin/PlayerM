package app.playerm

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.playerm.data.Entry
import app.playerm.data.LocalSource
import app.playerm.data.MediaSource
import app.playerm.data.NasSource
import app.playerm.data.PikPakSource
import app.playerm.data.Services
import app.playerm.data.Settings
import app.playerm.ui.Dlg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

val TABS = listOf("local" to "Trên máy", "pk" to "PikPak", "nas" to "NAS")

/** Toàn bộ trạng thái giao diện. Chỉ đọc/ghi trên luồng giao diện. */
class AppState {
    val local = LocalSource()
    val nas = NasSource()
    val pikpak = PikPakSource(Services.pikpak)

    fun source(id: String): MediaSource = when (id) {
        "pk" -> pikpak
        "nas" -> nas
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
    var speedIdx by mutableStateOf(2)
    var ccOn by mutableStateOf(true)
    var aiOn by mutableStateOf(false)
    var asrModel by mutableStateOf(Settings.string("asrModel").ifEmpty { "Parakeet Ultra" })

    // ---- khung
    var libVisible by mutableStateOf(true)
    var fullscreen by mutableStateOf(false)
    var typing by mutableStateOf(false)
    var dialog by mutableStateOf<Dlg?>(null)
    var status by mutableStateOf("")
    /** Lần cuối rê chuột trên video (để hiện lại lớp điều khiển). */
    var lastMove by mutableStateOf(0L)

    // ---- phụ đề AI (đợt 2 sẽ điền)
    var subLine1 by mutableStateOf("")
    var subLine2 by mutableStateOf("")

    val speed: Float get() = SPEEDS[speedIdx]

    fun stack(t: String = tab): List<Entry> = stacks[t] ?: emptyList()

    fun stackKey(t: String = tab): String = t + "|" + stack(t).joinToString("/") { it.nasId + ":" + it.loc }

    fun enter(e: Entry) {
        stacks[tab] = stack() + e
        query = ""
    }

    fun goTo(depth: Int) {
        stacks[tab] = stack().take(depth)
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
            listing = it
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
            if (stackKey() == key) listing = r
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (stackKey() == key) error = e.message ?: e.toString()
        } finally {
            if (stackKey() == key) loading = false
        }
    }
}
