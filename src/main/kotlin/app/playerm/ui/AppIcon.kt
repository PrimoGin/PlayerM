package app.playerm.ui

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource

/** Biểu tượng PlayerM (cuộn phim, Sơn chọn 21/12/2026): cửa sổ, thanh tác vụ, góc menu PlayerM. */
object AppIcon {
    val painter: BitmapPainter by lazy { BitmapPainter(useResource("icon.png", ::loadImageBitmap)) }
}
