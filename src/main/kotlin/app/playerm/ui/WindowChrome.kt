package app.playerm.ui

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference

/** Thanh tiêu đề Windows tối, cùng màu với giao diện (Windows 11; Windows 10 chỉ có chế độ tối). */
object DarkTitleBar {
    private interface Dwm : Library {
        fun DwmSetWindowAttribute(hwnd: Pointer, attr: Int, value: IntByReference, size: Int): Int
    }

    private val dwm: Dwm? by lazy {
        try {
            if (System.getProperty("os.name").lowercase().contains("win")) Native.load("dwmapi", Dwm::class.java) else null
        } catch (_: Throwable) {
            null
        }
    }

    fun apply(w: java.awt.Window) {
        val d = dwm ?: return
        try {
            val hwnd = Native.getWindowPointer(w) ?: return
            d.DwmSetWindowAttribute(hwnd, 20, IntByReference(1), 4)            // chế độ tối
            d.DwmSetWindowAttribute(hwnd, 35, IntByReference(0x00401D21), 4)   // màu thanh tiêu đề = Pal.surface (BGR)
            d.DwmSetWindowAttribute(hwnd, 36, IntByReference(0x00FAF4FF), 4)   // màu chữ = Pal.text (BGR)
        } catch (_: Throwable) {
        }
    }
}
