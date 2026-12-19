package app.playerm.player

import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent
import javax.swing.SwingUtilities

/** Bọc vlcj: khung phát video nhúng, báo thời gian và trạng thái qua sự kiện (không cần vòng lặp hỏi). */
class VideoPlayer {

    val component = EmbeddedMediaPlayerComponent()

    private val mp get() = component.mediaPlayer()
    private var lastSpu = -1

    var onTime: (Long) -> Unit = {}
    var onLength: (Long) -> Unit = {}
    var onPlaying: (Boolean) -> Unit = {}
    var onFinished: () -> Unit = {}
    var onError: () -> Unit = {}

    init {
        mp.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) { ui { onTime(newTime) } }
            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) { ui { onLength(newLength) } }
            override fun playing(mediaPlayer: MediaPlayer) { ui { onPlaying(true) } }
            override fun paused(mediaPlayer: MediaPlayer) { ui { onPlaying(false) } }
            override fun stopped(mediaPlayer: MediaPlayer) { ui { onPlaying(false) } }
            override fun finished(mediaPlayer: MediaPlayer) { ui { onPlaying(false); onFinished() } }
            override fun error(mediaPlayer: MediaPlayer) { ui { onPlaying(false); onError() } }
        })
    }

    private fun ui(f: () -> Unit) = SwingUtilities.invokeLater { f() }

    /** Khung video (để gắn phím và chuột). */
    val surface: java.awt.Component get() = component.videoSurfaceComponent()

    fun open(mrl: String, options: List<String>) {
        lastSpu = -1
        mp.media().play(mrl, *options.toTypedArray())
    }

    fun togglePlay() {
        if (mp.status().isPlaying) mp.controls().pause() else mp.controls().play()
    }

    fun time(): Long = mp.status().time().coerceAtLeast(0L)

    fun length(): Long = mp.status().length().coerceAtLeast(0L)

    fun seekBy(ms: Long) = mp.controls().skipTime(ms)

    fun seekTo(ms: Long) = mp.controls().setTime(ms)

    /** 0–200, 100 là bình thường. */
    fun setVolume(v: Int) { mp.audio().setVolume(v) }

    fun setRate(r: Float) { mp.controls().setRate(r) }

    /** Bật/tắt phụ đề thường (phụ đề có trong file hoặc file .srt đã nạp). */
    fun setSubtitlesOn(on: Boolean) {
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

    fun addSubtitleFile(path: String) {
        mp.subpictures().setSubTitleFile(path)
    }

    fun release() {
        component.release()
    }
}
