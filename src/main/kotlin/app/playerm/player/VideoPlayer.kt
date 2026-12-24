package app.playerm.player

import app.playerm.data.Settings
import app.playerm.SubStyle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Bọc vlcj. Hai cách vẽ hình:
 * - direct = true (mặc định): VLC giải mã, trả từng khung hình; PlayerM vẽ trong Compose nên vẽ đè giao diện lên được.
 * - direct = false: VLC vẽ thẳng vào khung native (nhẹ hơn cho phim 4K, nhưng không vẽ đè được).
 */
class VideoPlayer(val direct: Boolean) {

    private val factory: MediaPlayerFactory? = if (direct) MediaPlayerFactory("--no-video-title-show") else null

    /** Chỉ có ở cách vẽ native. */
    val component: EmbeddedMediaPlayerComponent? = if (direct) null else EmbeddedMediaPlayerComponent()

    private val mp: EmbeddedMediaPlayer = component?.mediaPlayer() ?: factory!!.mediaPlayers().newEmbeddedMediaPlayer()

    // khai báo trước init: sự kiện VLC gắn trong init dùng tới nó
    private val clock = SmoothClock()

    private var lastSpu = -1

    var onTime: (Long) -> Unit = {}
    var onLength: (Long) -> Unit = {}
    var onPlaying: (Boolean) -> Unit = {}
    var onFinished: () -> Unit = {}
    var onError: () -> Unit = {}

    // ---- vẽ trực tiếp
    /** Khoá chung giữa luồng VLC (chép khung hình) và luồng giao diện (vẽ). */
    val frameLock = Any()

    /** Khung hình mới nhất; đổi mỗi khi VLC trả khung mới. */
    var frame by mutableStateOf<ImageBitmap?>(null)
        private set

    private var bitmap: Bitmap? = null
    private var bytes = ByteArray(0)

    /** Phim này có ép giải mã bằng card không, và VLC đã hỏi cỡ khung mấy lần kể từ lúc mở phim. */
    @Volatile private var hw = false
    @Volatile private var asks = 0
    private val pending = AtomicBoolean(false)

    init {
        if (direct) {
            val format = object : BufferFormatCallback {
                override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
                    // phim lớn hơn màn hình (4K trên màn hình 2K…): nhờ VLC thu nhỏ trước, khỏi chép 33 MB mỗi khung
                    // Giải mã bằng card thì phải xin đúng cỡ gốc: VLC 3 không vừa lấy hình từ card vừa thu nhỏ được. VLC hỏi
                    // lại lần nữa nghĩa là card không nhận phim này, đã quay về CPU: thu nhỏ như cũ (HANDOFF mục 43)
                    val (w, h) = if (hw && asks++ == 0) sourceWidth to sourceHeight
                    else FrameSize.fit(sourceWidth, sourceHeight, FrameSize.screen())
                    synchronized(frameLock) {
                        bytes = ByteArray(w * h * 4)
                        bitmap = Bitmap().also {
                            it.allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE))
                        }
                    }
                    return RV32BufferFormat(w, h)
                }

                override fun allocatedBuffers(buffers: Array<ByteBuffer>) {}
            }
            val render = object : RenderCallback {
                override fun display(mediaPlayer: MediaPlayer, nativeBuffers: Array<ByteBuffer>, bufferFormat: BufferFormat) {
                    val bmp = synchronized(frameLock) {
                        val b = bitmap ?: return
                        val src = nativeBuffers[0].duplicate()
                        src.rewind()
                        // chép thẳng vào bộ nhớ của Skia, bớt một lần chép (4K là 33 MB mỗi khung)
                        val to = b.peekPixels()
                        if (to != null && to.rowBytes == bufferFormat.width * 4) {
                            val n = minOf(bytes.size, src.remaining())
                            src.limit(src.position() + n)
                            com.sun.jna.Pointer(to.addr).getByteBuffer(0, n.toLong()).put(src)
                            b.notifyPixelsChanged()
                        } else {
                            src.get(bytes, 0, minOf(bytes.size, src.remaining()))
                            b.installPixels(bytes)
                        }
                        b
                    }
                    if (!pending.getAndSet(true)) {
                        SwingUtilities.invokeLater {
                            pending.set(false)
                            frame = bmp.asComposeImageBitmap()
                        }
                    }
                }
            }
            mp.videoSurface().set(factory!!.videoSurfaces().newVideoSurface(format, render, true))
        }

        mp.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) { clock.tick(newTime); ui { onTime(newTime) } }
            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) { ui { onLength(newLength) } }
            override fun playing(mediaPlayer: MediaPlayer) { clock.run(true); ui { onPlaying(true) } }
            override fun paused(mediaPlayer: MediaPlayer) { clock.run(false); ui { onPlaying(false) } }
            override fun stopped(mediaPlayer: MediaPlayer) { clock.run(false); ui { onPlaying(false) } }
            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) { clock.stall(newCache < 100f) }
            override fun finished(mediaPlayer: MediaPlayer) { ui { onPlaying(false); onFinished() } }
            override fun error(mediaPlayer: MediaPlayer) { ui { onPlaying(false); onError() } }
        })
    }

    private fun ui(f: () -> Unit) = SwingUtilities.invokeLater { f() }

    /** Khung video native (chỉ ở cách vẽ native), để gắn phím và chuột. */
    val surface: java.awt.Component? get() = component?.videoSurfaceComponent()

    /**
     * Đã giải phóng VLC (lúc thoát). Hỏi VLC sau đó là đụng vùng nhớ đã trả: app không sập mà cả máy ảo Java đứng, cửa sổ và
     * tiến trình còn nguyên (HANDOFF mục 48f). Vòng lặp A–B, lặp câu, phụ đề AI hỏi giờ vài chục lần một giây nên hay gặp.
     */
    @Volatile private var dead = false
    private val gate = Any()

    private inline fun <T> vlc(none: T, f: () -> T): T = if (dead) none else f()

    fun open(mrl: String, options: List<String>) {
        if (dead) return
        clock.reset()
        lastSpu = -1
        asks = 0
        hw = direct && Settings.string("hwDecode") != "0"
        // libvlc_video_set_callbacks tự đặt avcodec-hw=none cho trình phát, nên trước đây cách vẽ này luôn giải mã bằng CPU.
        // Đặt theo từng phim thì thắng. Chỉ d3d11va: dxva2 đứng hình với phim 10-bit trên máy Sơn (HANDOFF mục 43)
        val opts = if (hw) options + ":avcodec-hw=d3d11va" else options
        mp.media().play(mrl, *opts.toTypedArray())
    }

    fun togglePlay() {
        if (dead) return
        if (mp.status().isPlaying) mp.controls().pause() else mp.controls().play()
    }

    fun time(): Long = vlc(0L) { mp.status().time().coerceAtLeast(0L) }

    /** Vị trí phát mịn (ms) cho phụ đề: VLC 3 chỉ báo giờ khoảng 250 ms một lần, ở giữa thì tự tính theo tốc độ phát. */
    fun smoothTime(): Long = clock.now(time())

    fun length(): Long = vlc(0L) { mp.status().length().coerceAtLeast(0L) }

    fun seekBy(ms: Long) { vlc(Unit) { mp.controls().skipTime(ms) } }

    fun seekTo(ms: Long) { vlc(Unit) { mp.controls().setTime(ms) } }

    /** 0–200, 100 là bình thường. */
    fun setVolume(v: Int) { vlc(Unit) { mp.audio().setVolume(v) } }

    fun setRate(r: Float) { vlc(Unit) { clock.speed(r); mp.controls().setRate(r) } }

    /** Bật/tắt phụ đề thường (phụ đề có trong file hoặc file .srt đã nạp). */
    fun setSubtitlesOn(on: Boolean) {
        if (dead) return
        val sp = mp.subpictures()
        if (!on) {
            val cur = sp.track()
            if (cur != -1) lastSpu = cur
            sp.setTrack(-1)
        } else {
            val target = if (lastSpu != -1) lastSpu
            else sp.trackDescriptions().map { it.id() }.firstOrNull { it != -1 } ?: return
            sp.setTrack(target)
        }
    }

    /** Các track phụ đề: (id, tên). id -1 là "Tắt". */
    fun spuTracks(): List<Pair<Int, String>> =
        vlc(emptyList()) { mp.subpictures().trackDescriptions().map { it.id() to (it.description() ?: "Track ${it.id()}") } }

    fun spuTrack(): Int = vlc(-1) { mp.subpictures().track() }

    fun setSpuTrack(id: Int) { vlc(Unit) { mp.subpictures().setTrack(id) } }

    fun audioTracks(): List<Pair<Int, String>> =
        vlc(emptyList()) { mp.audio().trackDescriptions().map { it.id() to (it.description() ?: "Track ${it.id()}") } }

    fun audioTrack(): Int = vlc(-1) { mp.audio().track() }

    fun setAudioTrack(id: Int) { vlc(Unit) { mp.audio().setTrack(id) } }

    fun setMute(m: Boolean) { vlc(Unit) { mp.audio().setMute(m) } }

    /** Tới khung hình kế (VLC tự tạm dừng). */
    fun nextFrame() { vlc(Unit) { mp.controls().nextFrame() } }

    fun setPosition(f: Float) { vlc(Unit) { mp.controls().setPosition(f.coerceIn(0f, 1f)) } }

    /** Lệch phụ đề / tiếng (ms). VLC tính bằng micro giây. */
    fun setSpuDelay(ms: Long) { vlc(Unit) { mp.subpictures().setDelay(ms * 1000) } }

    fun setAudioDelay(ms: Long) { vlc(Unit) { mp.audio().setDelay(ms * 1000) } }

    /** Chụp khung hình gốc ra file .png. */
    fun snapshot(file: java.io.File): Boolean =
        synchronized(gate) { vlc(false) { runCatching { mp.snapshots().save(file) }.getOrDefault(false) } }

    fun chapterPrev() { vlc(Unit) { runCatching { mp.chapters().previous() } } }

    fun chapterNext() { vlc(Unit) { runCatching { mp.chapters().next() } } }

    /** Các chương: (bắt đầu, dài, tên). Hỏi được khi phim đã mở. */
    fun chapterList(): List<Triple<Long, Long, String>> =
        synchronized(gate) {
            vlc(emptyList()) { runCatching { mp.chapters().descriptions()?.map { Triple(it.offset(), it.duration(), it.name() ?: "") } }.getOrNull() ?: emptyList() }
        }

    fun chapterCount(): Int = vlc(0) { runCatching { mp.chapters().count() }.getOrDefault(0) }

    private var overlayShown = ""
    private var overlayStyle = SubStyle.load()

    /** Đổi cỡ, chỗ, màu phụ đề AI ở cách vẽ native: câu đang hiện đổi theo ngay. */
    fun overlayStyle(s: SubStyle) {
        overlayStyle = s
        val now = overlayShown
        overlayShown = ""
        if (now.isNotEmpty()) setOverlayText(now)
    }

    /**
     * Cách vẽ native: phụ đề AI hiện bằng marquee của VLC, vì không vẽ đè lên video được. Cỡ và chỗ của marquee tính bằng
     * điểm ảnh của phim, nên phải theo chiều cao phim: trước đặt cứng 26, trên phim 4K chỉ bằng 1% chiều cao, nằm sát đáy,
     * Sơn không thấy chữ (HANDOFF mục 42). VLC tự xuống dòng câu dài.
     */
    fun setOverlayText(text: String) {
        if (dead || text == overlayShown) return
        overlayShown = text
        runCatching {
            val m = mp.marquee()
            if (text.isEmpty()) { m.enable(false); return }
            val h = (mp.video().videoDimension()?.height ?: 0).let { if (it > 0) it else 1080 }
            m.setText(text.replace("%", "%%")) // marquee đọc % như mẫu ngày giờ
            m.setPosition(uk.co.caprica.vlcj.player.base.MarqueePosition.BOTTOM)
            m.setLocation(0, h * overlayStyle.bottom / 100)
            m.setSize((h * 0.048 * overlayStyle.scale / 100).toInt().coerceAtLeast(10))
            m.setColour(overlayStyle.color1.toIntOrNull(16) ?: 0xFFFFFF)
            m.setOpacity(255)
            m.setTimeout(0)
            m.enable(true)
        }
    }

    /** Tỉ lệ khung hình cho cách vẽ native (cách vẽ trực tiếp tự xử lý khi vẽ). null = tự động. */
    fun setAspect(a: String?) { vlc(Unit) { mp.video().setAspectRatio(a) } }

    /** Dừng hẳn và xoá khung hình đang hiện. */
    fun stop() {
        if (dead) return
        mp.controls().stop()
        frame = null
    }

    fun addSubtitleFile(path: String) {
        if (dead) return
        mp.subpictures().setSubTitleFile(path)
    }

    fun release() {
        synchronized(gate) {
            if (dead) return
            dead = true
        }
        if (component != null) {
            component.release()
        } else {
            mp.controls().stop()
            mp.release()
            factory?.release()
        }
    }
}
