package app.playerm.player

import java.io.File

/**
 * Nếu VLC được đóng gói sẵn trong bộ cài (thư mục resources/vlc có libvlc.dll) thì trỏ JNA tới đó.
 * Nếu không, vlcj tự tìm VLC đã cài trên máy.
 */
object VlcSetup {
    fun configure() {
        val res = System.getProperty("compose.application.resources.dir") ?: return
        val dir = File(res, "vlc")
        if (File(dir, "libvlc.dll").exists()) {
            System.setProperty("jna.library.path", dir.absolutePath)
        }
    }
}
