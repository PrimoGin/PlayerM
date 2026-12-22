// Lucian UX/UI Prompt #038 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#038
// Right-click context menu: menu nở ra từ con trỏ (.45 s lò xo), gần mép thì mở ngược chiều,
// menu con trượt ra từ bên cạnh (.35 s lò xo). Chuyển sang Compose làm menu kiểu PotPlayer của PlayerM
// (nút "PlayerM ▾" và chuột phải lên video).
package app.playerm.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** Trạng thái menu của một cửa sổ: mở ở đâu, mở từ nút hay chuột phải. */
class MenuHost {
    var open by mutableStateOf(false)
        private set
    var anchor by mutableStateOf(IntOffset.Zero)
        private set
    var fromButton by mutableStateOf(false)
        private set
    var openedAt by mutableStateOf(0L)
        private set

    fun show(at: IntOffset, fromButton: Boolean = false) {
        anchor = at
        this.fromButton = fromButton
        openedAt = System.nanoTime()
        open = true
    }

    fun close() { open = false }

    /** Vùng (toạ độ cửa sổ) mà chuột phải lúc menu đang mở thì mở lại menu tại chỗ mới, như PotPlayer (khung video). */
    var rightClickArea: Rect? = null
}

val LocalMenu = staticCompositionLocalOf<MenuHost?> { null }

/** Popup phủ cả cửa sổ: menu vẽ ở vị trí tuyệt đối, bấm ra ngoài là đóng. */
private object FullWindow : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

@Composable
fun ContextMenuLayer(host: MenuHost, entries: () -> List<MenuEntry>) {
    if (!host.open) return
    val items = entries()
    val rects = remember(host.openedAt) { mutableStateMapOf<Int, Rect>() }
    // menu con nhiều tầng: open[k] = hàng đang mở ở tầng k, tops[k] = toạ độ hàng đó
    val open = remember(host.openedAt) { mutableStateListOf<Int>() }
    val tops = remember(host.openedAt) { mutableStateListOf<Float>() }
    // các tầng đang hiện: tầng 0 = menu chính, tầng k = menu con của hàng open[k-1]
    val levels = ArrayList<List<MenuEntry>>()
    levels += items
    for (k in open.indices) {
        val kids = levels.getOrNull(k)?.getOrNull(open[k])?.children ?: break
        levels += kids
    }

    Popup(
        popupPositionProvider = FullWindow,
        onDismissRequest = { host.close() },
        properties = PopupProperties(focusable = true),
        onKeyEvent = {
            if (it.type == KeyEventType.KeyDown && it.key == Key.Escape) {
                host.close()
                true
            } else false
        },
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .pointerInput(host.openedAt) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.type != PointerEventType.Press) continue
                            val pos = ev.changes.firstOrNull()?.position ?: continue
                            if (rects.values.any { it.contains(pos) }) continue
                            // chuột phải ra ngoài menu nhưng vẫn trên khung video: mở lại menu tại chỗ đó
                            val area = host.rightClickArea
                            if (ev.buttons.isSecondaryPressed && area != null && area.contains(pos)) {
                                ev.changes.forEach { it.consume() }
                                host.show(IntOffset(pos.x.toInt(), pos.y.toInt()))
                            } else {
                                host.close()
                            }
                        }
                    }
                },
        ) {
            val winW = constraints.maxWidth
            // Gần mép phải thì menu mở sang trái: đổi gốc phóng to cho đúng.
            val flipX = host.anchor.x > winW * 0.7f
            val px6 = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.roundToPx() }
            val shown = levels.size
            SideEffect { rects.keys.filter { it >= shown }.forEach { rects.remove(it) } }
            Layout(
                content = {
                    levels.forEachIndexed { level, list ->
                        key(host.openedAt, level, if (level == 0) -1 else open.getOrNull(level - 1)) {
                            MenuPanel(
                                entries = list,
                                appear = level == 0,
                                origin = TransformOrigin(if (flipX) 1f else 0f, 0f),
                                slideFrom = if (level == 0) 0f else if (flipX) 8f else -8f,
                                openIdx = open.getOrNull(level),
                                onRowHover = { i, top ->
                                    // bỏ các tầng sâu hơn tầng này
                                    while (open.size > level) { open.removeAt(open.size - 1); tops.removeAt(tops.size - 1) }
                                    if (list[i].children != null) {
                                        open.add(i)
                                        tops.add(top)
                                    }
                                },
                                onPick = { host.close(); it.action() },
                                onRect = { rects[level] = it },
                            )
                        }
                    }
                },
            ) { measurables, c ->
                val loose = c.copy(minWidth = 0, minHeight = 0)
                val ps = measurables.map { it.measure(loose) }
                layout(c.maxWidth, c.maxHeight) {
                    if (ps.isEmpty()) return@layout
                    val main = ps[0]
                    var mx = host.anchor.x
                    var my = host.anchor.y
                    if (mx + main.width > c.maxWidth) mx = (host.anchor.x - main.width).coerceAtLeast(0)
                    if (my + main.height > c.maxHeight) my = (c.maxHeight - main.height).coerceAtLeast(0)
                    main.place(mx, my)
                    var px = mx
                    var pw = main.width
                    for (k in 1 until ps.size) {
                        val sub = ps[k]
                        var sx = px + pw - px6
                        if (sx + sub.width > c.maxWidth) sx = (px - sub.width + px6).coerceAtLeast(0)
                        var sy = (tops.getOrNull(k - 1) ?: 0f).toInt() - px6
                        if (sy + sub.height > c.maxHeight) sy = (c.maxHeight - sub.height).coerceAtLeast(0)
                        sub.place(sx, sy)
                        px = sx
                        pw = sub.width
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuPanel(
    entries: List<MenuEntry>,
    appear: Boolean,
    origin: TransformOrigin,
    slideFrom: Float,
    openIdx: Int?,
    onRowHover: (Int, Float) -> Unit,
    onPick: (MenuEntry) -> Unit,
    onRect: (Rect) -> Unit,
) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(if (appear) 450 else 350, easing = UxSpring)) }
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier
            .onGloballyPositioned { onRect(it.boundsInRoot()) }
            .graphicsLayer {
                transformOrigin = origin
                val v = a.value
                alpha = (v * 2.2f).coerceIn(0f, 1f)
                if (appear) {
                    val s = 0.86f + 0.14f * v
                    scaleX = s
                    scaleY = s
                } else {
                    translationX = (1f - v) * slideFrom.dp.toPx()
                }
            }
            .shadow(16.dp, shape)
            .clip(shape)
            .background(Pal.surface)
            .border(1.dp, Pal.line, shape)
            .verticalScroll(rememberScrollState()) // cửa sổ thấp hơn menu: cuộn, không để mất các mục cuối
            .padding(vertical = 5.dp)
            .width(IntrinsicSize.Max)
            .widthIn(min = 230.dp),
    ) {
        entries.forEachIndexed { i, e ->
            if (e.sep) {
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 8.dp).height(1.dp).background(Pal.line))
            } else {
                MenuRow(e, highlighted = openIdx == i, onHover = { top -> onRowHover(i, top) }, onPick = onPick)
            }
        }
    }
}

@Composable
private fun MenuRow(e: MenuEntry, highlighted: Boolean, onHover: (Float) -> Unit, onPick: (MenuEntry) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    var top by remember { mutableStateOf(0f) }
    LaunchedEffect(hovered) { if (hovered) onHover(top) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .onGloballyPositioned { top = it.boundsInRoot().top }
            .padding(horizontal = 5.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if ((hovered || highlighted) && e.enabled) Pal.surface2 else Color.Transparent)
            .hoverable(src)
            .clickable(enabled = e.enabled) { if (e.children == null) onPick(e) else onHover(top) }
            .alpha(if (e.enabled) 1f else 0.4f)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (e.checked == true) "✓" else "", color = Pal.accent2, fontSize = 12.sp, modifier = Modifier.width(18.dp))
        Text(e.text, color = Pal.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(24.dp))
        when {
            e.children != null -> Text("›", color = Pal.muted, fontSize = 14.sp)
            e.hint.isNotEmpty() -> Text(e.hint, color = Pal.muted, fontSize = 11.sp)
        }
    }
}
