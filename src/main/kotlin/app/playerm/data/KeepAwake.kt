package app.playerm.data

import com.sun.jna.Library
import com.sun.jna.Native
import java.util.concurrent.Executors

/**
 * Giữ màn hình sáng khi đang phát (HANDOFF mục 40). VLC chỉ tự làm việc này trong cửa sổ video riêng của nó; cách vẽ
 * mặc định của PlayerM tự nhận khung hình nên phải tự báo cho Windows. Windows nhớ yêu cầu theo từng luồng: gọi hết
 * trên một luồng sống suốt đời app, và PlayerM thoát kiểu gì thì yêu cầu cũng tự hết.
 */
object KeepAwake {
    @Suppress("FunctionName")
    private interface K32 : Library {
        fun SetThreadExecutionState(flags: Int): Int
    }

    private const val CONTINUOUS = 1 shl 31
    private const val SYSTEM = 1
    private const val DISPLAY = 2

    private val k32: K32? by lazy {
        if (!System.getProperty("os.name").lowercase().contains("win")) null
        else runCatching { Native.load("kernel32", K32::class.java) }.getOrNull()
    }

    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "giu-man-hinh").apply { isDaemon = true } }

    /** [playing]: máy không tự ngủ. [visible]: thêm màn hình không tự tắt (cửa sổ thu nhỏ thì khỏi). */
    fun set(playing: Boolean, visible: Boolean = true) {
        val flags = CONTINUOUS or (if (playing) SYSTEM else 0) or (if (playing && visible) DISPLAY else 0)
        thread.execute { runCatching { k32?.SetThreadExecutionState(flags) } }
    }
}
