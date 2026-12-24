// Lucian UX/UI Prompt #046 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#046
// Command palette: bảng mở xuống (.6 s), gõ để lọc, chữ khớp được tô; thanh chọn trượt theo phím ↑↓
// (.4 s lò xo), Enter chạy, Esc đóng. Chuyển sang Compose làm ô tìm nhanh Ctrl+K của PlayerM
// (tìm lệnh trong menu và phim trong thư mục đang mở; gõ không dấu vẫn tìm được).
package app.playerm.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.delay
import java.text.Normalizer
import kotlin.math.roundToInt

/** Một kết quả trong ô tìm nhanh. */
class PaletteItem(val title: String, val path: String, val hint: String = "", val run: () -> Unit)

/** Bỏ dấu tiếng Việt và viết thường, để gõ "tua lui" vẫn khớp "Tua lùi". Giữ nguyên độ dài chuỗi. */
fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFC).map { c ->
        if (c == 'đ' || c == 'Đ') 'd'
        else Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first().lowercaseChar()
    }.joinToString("")

private object FullWindowP : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

private val ROW_H = 48.dp
private const val MAX_ROWS = 10

@Composable
fun PaletteLayer(open: Boolean, onClose: () -> Unit, items: () -> List<PaletteItem>) {
    if (!open) return
    val all = remember { items() }
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(0) }
    var panel by remember { mutableStateOf(Rect.Zero) }
    val focus = remember { FocusRequester() }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(16)
        reveal.animateTo(1f, tween(600, easing = UxEase))
    }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { grabFocus(focus, 16) { focused } }
    val fq = fold(q.trim())
    // cửa sổ thấp thì ít dòng hơn, không để dòng cuối nằm khuất dưới mép
    var maxRows by remember { mutableStateOf(MAX_ROWS) }
    val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { ROW_H.toPx() }
    val results = (if (fq.isEmpty()) all else all.filter { fold(it.title).contains(fq) || fold(it.path).contains(fq) }).take(maxRows)
    if (sel >= results.size) sel = (results.size - 1).coerceAtLeast(0)
    val selY by animateFloatAsState(sel.toFloat(), tween(400, easing = UxSpring))

    fun runAt(i: Int) {
        val r = results.getOrNull(i) ?: return
        onClose()
        r.run()
    }

    Popup(popupPositionProvider = FullWindowP, onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { maxRows = ((it.height - rowPx * 3.2f) / rowPx).toInt().coerceIn(2, MAX_ROWS) }
                .background(Color.Black.copy(alpha = 0.35f * reveal.value.coerceIn(0f, 1f)))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val d = awaitFirstDown(requireUnconsumed = false)
                        if (!panel.contains(d.position)) onClose()
                    }
                },
        ) {
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 70.dp)
                    .width(560.dp)
                    .onGloballyPositioned { panel = it.boundsInRoot() }
                    .shadow(24.dp, shape)
                    .clip(shape)
                    .background(Pal.surface)
                    .border(1.dp, Pal.line, shape)
                    // Mở xuống: chỉ hiện phần trên theo tiến độ.
                    .clipToBounds()
                    .layout { m, c ->
                        val p = m.measure(c)
                        val minH = 52.dp.roundToPx()
                        val h = (minH + (p.height - minH) * reveal.value.coerceIn(0f, 1f)).roundToInt()
                        layout(p.width, h) { p.place(0, 0) }
                    },
            ) {
                Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⌕", color = Pal.muted, fontSize = 18.sp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (q.isEmpty()) Text("Gõ tên lệnh hoặc tên phim…", color = Pal.muted, fontSize = 14.sp)
                        BasicTextField(
                            value = q,
                            onValueChange = { q = it; sel = 0 },
                            singleLine = true,
                            textStyle = TextStyle(color = Pal.text, fontSize = 14.sp),
                            cursorBrush = SolidColor(Pal.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focus)
                                .onFocusChanged { focused = it.hasFocus }
                                .onPreviewKeyEvent { e ->
                                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (e.key) {
                                        Key.DirectionDown -> { if (results.isNotEmpty()) sel = (sel + 1) % results.size; true }
                                        Key.DirectionUp -> { if (results.isNotEmpty()) sel = (sel - 1 + results.size) % results.size; true }
                                        Key.Enter, Key.NumPadEnter -> { runAt(sel); true }
                                        Key.Escape -> { onClose(); true }
                                        else -> false
                                    }
                                },
                        )
                    }
                    Text(
                        "Esc",
                        color = Pal.muted,
                        fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Pal.bg).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.line))
                if (results.isEmpty()) {
                    Text("Không có kết quả cho \"${q.trim()}\".", color = Pal.muted, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                } else {
                    Box(Modifier.fillMaxWidth().padding(6.dp)) {
                        // Thanh chọn trượt theo ↑↓
                        Box(
                            Modifier
                                .offset { IntOffset(0, (selY * ROW_H.toPx()).roundToInt()) }
                                .fillMaxWidth()
                                .height(ROW_H)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Pal.surface2),
                        )
                        Column {
                            results.forEachIndexed { i, r ->
                                PaletteRow(i, r, fq) { runAt(i) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaletteRow(index: Int, r: PaletteItem, fq: String, onClick: () -> Unit) {
    val a = remember(r) { Animatable(0f) }
    LaunchedEffect(r) {
        delay(index * 20L)
        a.animateTo(1f, tween(450, easing = UxSpring))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(ROW_H)
            .graphicsLayer {
                alpha = a.value.coerceIn(0f, 1f)
                translationY = (1f - a.value) * 6.dp.toPx()
            }
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(highlight(r.title, fq), color = Pal.text, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (r.path.isNotEmpty()) Text(r.path, color = Pal.muted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (r.hint.isNotEmpty()) Text(r.hint, color = Pal.muted, fontSize = 11.sp)
    }
}

/** Tô phần chữ khớp với chuỗi tìm (so sánh không dấu). */
private fun highlight(text: String, fq: String): AnnotatedString = buildAnnotatedString {
    append(text)
    if (fq.isEmpty()) return@buildAnnotatedString
    val i = fold(text).indexOf(fq)
    if (i >= 0 && i + fq.length <= text.length) {
        addStyle(SpanStyle(color = Pal.accent, fontWeight = FontWeight.Bold), i, i + fq.length)
    }
}
