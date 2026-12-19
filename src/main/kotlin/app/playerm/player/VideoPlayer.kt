package app.playerm.player

import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent

/** Bọc vlcj: một khung phát video nhúng trong cửa sổ. */
class VideoPlayer {

    val component = EmbeddedMediaPlayerComponent()

    private val mp get() = component.mediaPlayer()

    fun open(path: String) {
        mp.media().play(path)
    }

    fun togglePlay() {
        if (mp.status().isPlaying) mp.controls().pause() else mp.controls().play()
    }

    fun isPlaying(): Boolean = mp.status().isPlaying

    /** Mili-giây; 0 nếu chưa có gì. */
    fun time(): Long = mp.status().time().coerceAtLeast(0L)

    fun length(): Long = mp.status().length().coerceAtLeast(0L)

    fun seekBy(ms: Long) {
        mp.controls().skipTime(ms)
    }

    fun seekTo(ms: Long) {
        mp.controls().setTime(ms)
    }

    /** 0–200, 100 là bình thường. */
    fun setVolume(v: Int) {
        mp.audio().setVolume(v)
    }

    fun setRate(r: Float) {
        mp.controls().setRate(r)
    }

    fun release() {
        component.release()
    }
}
