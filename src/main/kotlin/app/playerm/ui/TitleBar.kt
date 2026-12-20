package app.playerm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.Cursor
import java.awt.Frame
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window

/** Điều khiển cửa sổ không viền: phóng to vừa vùng làm việc (không che thanh tác vụ), thu nhỏ, ghim. */
class WindowCtl(private val win: () -> Window?) {
    var maximized by mutableStateOf(false)
        private set
    var pinned by mutableStateOf(false)
        private set
    private var restore: Rectangle? = null

    fun toggleMax() {
        val w = win() ?: return
        if (maximized) {
            restore?.let { w.bounds = it }
            maximized = false
        } else {
            restore = w.bounds
            val gc = w.graphicsConfiguration
            val b = gc.bounds
            val ins = Toolkit.getDefaultToolkit().getScreenInsets(gc)
            w.setBounds(b.x + ins.left, b.y + ins.top, b.width - ins.left - ins.right, b.height - ins.top - ins.bottom)
            maximized = true
        }
    }

    /** Kéo thanh tiêu đề khi đang phóng to: trả về kích thước cũ, đặt cửa sổ dưới con trỏ. */
    fun restoreUnder(mouseX: Int, mouseY: Int) {
        val w = win() ?: return
        val r = restore ?: return
        maximized = false
        w.setBounds(mouseX - r.width / 2, mouseY - 16, r.width, r.height)
    }

    fun minimize() {
        (win() as? Frame)?.extendedState = Frame.ICONIFIED
    }

    fun togglePin() {
        val w = win() ?: return
        pinned = !pinned
        w.isAlwaysOnTop = pinned
    }

    fun window(): Window? = win()
}

/** Thanh tiêu đề kiểu PotPlayer: nút PlayerM ▾ (menu), tên phim ở giữa, ghim / thu nhỏ / phóng to / toàn màn / đóng. */
@Composable
fun CustomTitleBar(
    title: String,
    ctl: WindowCtl,
    menus: List<Pair<String, List<MenuEntry>>>,
    onFullscreen: () -> Unit,
    onClose: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(34.dp).background(Pal.surface), verticalAlignment = Alignment.CenterVertically) {
        PlayerMMenuButton()
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    var lastDown = 0L
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        // Nhấp đúp: hai lần bấm cách nhau dưới 400 ms.
                        if (down.uptimeMillis - lastDown < 400) {
                            lastDown = 0L
                            ctl.toggleMax()
                            return@awaitEachGesture
                        }
                        lastDown = down.uptimeMillis
                        val w = ctl.window() ?: return@awaitEachGesture
                        var startMouse = MouseInfo.getPointerInfo().location
                        var startWin = w.location
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.first()
                            if (!ch.pressed) break
                            val m = MouseInfo.getPointerInfo().location
                            if (ctl.maximized && (kotlin.math.abs(m.x - startMouse.x) > 6 || kotlin.math.abs(m.y - startMouse.y) > 6)) {
                                ctl.restoreUnder(m.x, m.y)
                                startMouse = m
                                startWin = w.location
                            }
                            if (!ctl.maximized) w.setLocation(startWin.x + m.x - startMouse.x, startWin.y + m.y - startMouse.y)
                            ch.consume()
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(title, color = Pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp))
        }
        ChromeButton(Glyph.Min, tip = "Thu nhỏ") { ctl.minimize() }
        ChromeButton(if (ctl.maximized) Glyph.Restore else Glyph.Max, tip = if (ctl.maximized) "Thu về" else "Phóng to") { ctl.toggleMax() }
        ChromeButton(Glyph.Full, tip = "Toàn màn hình", hint = "Enter") { onFullscreen() }
        ChromeButton(Glyph.Close, danger = true, tip = "Đóng") { onClose() }
    }
}

enum class Glyph { Pin, Min, Max, Restore, Full, Close, Dock }

@Composable
fun ChromeButton(glyph: Glyph, danger: Boolean = false, on: Boolean = false, tip: String = "", hint: String = "", onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val bg = when {
        hovered && danger -> Color(0xFFE81123)
        hovered -> Pal.surface2
        else -> Color.Transparent
    }
    Box(
        Modifier.width(42.dp).fillMaxHeight().tip(tip, hint, below = true).background(bg).hoverable(src).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (on) Pal.accent else Pal.text
        Canvas(Modifier.size(11.dp)) {
            val s = size.width
            val sw = 1.2.dp.toPx()
            val st = Stroke(sw)
            when (glyph) {
                Glyph.Min -> drawLine(color, Offset(0f, s / 2), Offset(s, s / 2), sw)
                Glyph.Max -> drawRect(color, style = st)
                Glyph.Restore -> {
                    drawRect(color, topLeft = Offset(0f, s * 0.25f), size = Size(s * 0.75f, s * 0.75f), style = st)
                    drawLine(color, Offset(s * 0.25f, s * 0.25f), Offset(s * 0.25f, 0f), sw)
                    drawLine(color, Offset(s * 0.25f, 0f), Offset(s, 0f), sw)
                    drawLine(color, Offset(s, 0f), Offset(s, s * 0.75f), sw)
                    drawLine(color, Offset(s, s * 0.75f), Offset(s * 0.75f, s * 0.75f), sw)
                }
                Glyph.Full -> {
                    val k = s * 0.35f
                    drawLine(color, Offset(0f, 0f), Offset(k, 0f), sw); drawLine(color, Offset(0f, 0f), Offset(0f, k), sw)
                    drawLine(color, Offset(s, 0f), Offset(s - k, 0f), sw); drawLine(color, Offset(s, 0f), Offset(s, k), sw)
                    drawLine(color, Offset(0f, s), Offset(k, s), sw); drawLine(color, Offset(0f, s), Offset(0f, s - k), sw)
                    drawLine(color, Offset(s, s), Offset(s - k, s), sw); drawLine(color, Offset(s, s), Offset(s, s - k), sw)
                }
                Glyph.Close -> {
                    drawLine(color, Offset(0f, 0f), Offset(s, s), sw)
                    drawLine(color, Offset(s, 0f), Offset(0f, s), sw)
                }
                Glyph.Dock -> {
                    drawRect(color, style = st)
                    drawLine(color, Offset(s * 0.62f, 0f), Offset(s * 0.62f, s), sw)
                }
                Glyph.Pin -> {
                    drawRect(color, topLeft = Offset(s * 0.3f, 0f), size = Size(s * 0.4f, s * 0.45f), style = st)
                    drawLine(color, Offset(s * 0.1f, s * 0.45f), Offset(s * 0.9f, s * 0.45f), sw)
                    drawLine(color, Offset(s / 2, s * 0.45f), Offset(s / 2, s), sw)
                }
            }
        }
    }
}

private const val MIN_W = 820
private const val MIN_H = 520

/** Mép kéo để đổi kích thước cửa sổ không viền (5 dp mỗi cạnh, 12 dp ở góc). */
@Composable
fun BoxScope.ResizeEdges(ctl: WindowCtl, enabled: Boolean, minW: Int = MIN_W, minH: Int = MIN_H) {
    if (!enabled) return
    val t = 5.dp
    val c = 12.dp
    Edge(ctl, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(t), Cursor.N_RESIZE_CURSOR, minW, minH, top = true)
    Edge(ctl, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(t), Cursor.S_RESIZE_CURSOR, minW, minH, bottom = true)
    Edge(ctl, Modifier.align(Alignment.CenterStart).fillMaxHeight().width(t), Cursor.W_RESIZE_CURSOR, minW, minH, left = true)
    Edge(ctl, Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(t), Cursor.E_RESIZE_CURSOR, minW, minH, right = true)
    Edge(ctl, Modifier.align(Alignment.TopStart).size(c), Cursor.NW_RESIZE_CURSOR, minW, minH, top = true, left = true)
    Edge(ctl, Modifier.align(Alignment.TopEnd).size(c), Cursor.NE_RESIZE_CURSOR, minW, minH, top = true, right = true)
    Edge(ctl, Modifier.align(Alignment.BottomStart).size(c), Cursor.SW_RESIZE_CURSOR, minW, minH, bottom = true, left = true)
    Edge(ctl, Modifier.align(Alignment.BottomEnd).size(c), Cursor.SE_RESIZE_CURSOR, minW, minH, bottom = true, right = true)
}

@Composable
private fun Edge(
    ctl: WindowCtl,
    modifier: Modifier,
    cursor: Int,
    minW: Int,
    minH: Int,
    top: Boolean = false,
    bottom: Boolean = false,
    left: Boolean = false,
    right: Boolean = false,
) {
    Box(
        modifier
            .pointerHoverIcon(PointerIcon(Cursor(cursor)))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val w = ctl.window() ?: return@awaitEachGesture
                    val sm = MouseInfo.getPointerInfo().location
                    val sb = w.bounds
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.first()
                        if (!ch.pressed) break
                        val m = MouseInfo.getPointerInfo().location
                        val dx = m.x - sm.x
                        val dy = m.y - sm.y
                        var x = sb.x
                        var y = sb.y
                        var width = sb.width
                        var height = sb.height
                        if (right) width = maxOf(minW, sb.width + dx)
                        if (bottom) height = maxOf(minH, sb.height + dy)
                        if (left) { width = maxOf(minW, sb.width - dx); x = sb.x + sb.width - width }
                        if (top) { height = maxOf(minH, sb.height - dy); y = sb.y + sb.height - height }
                        w.setBounds(x, y, width, height)
                        ch.consume()
                    }
                }
            },
    )
}

/** Kéo một cửa sổ không viền bằng vùng này. [onStart]/[onEnd] gọi khi bắt đầu / thả chuột. */
fun Modifier.dragWindow(win: () -> Window?, onStart: () -> Unit = {}, onEnd: () -> Unit = {}): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown()
            val w = win() ?: return@awaitEachGesture
            val sm = MouseInfo.getPointerInfo().location
            val sw = w.location
            var moved = false
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.first()
                if (!ch.pressed) break
                val m = MouseInfo.getPointerInfo().location
                if (!moved && (kotlin.math.abs(m.x - sm.x) > 3 || kotlin.math.abs(m.y - sm.y) > 3)) {
                    moved = true
                    onStart()
                }
                if (moved) w.setLocation(sw.x + m.x - sm.x, sw.y + m.y - sm.y)
                ch.consume()
            }
            if (moved) onEnd()
        }
    }
