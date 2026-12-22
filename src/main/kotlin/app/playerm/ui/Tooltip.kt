// Lucian UX/UI Prompt #076 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#076
// Gliding tooltip: rê lên nút thì chú thích hiện sau một chút (450 ms); chuyển sang nút bên cạnh thì
// trượt theo ngay (.32 s lò xo), không chờ. Mở xuống từ thanh trên, mở lên từ thanh dưới; ở mép thì
// chỉ khung dịch vào trong, mũi nhọn vẫn chỉ đúng nút. Chuyển sang Compose cho nút của PlayerM.
package app.playerm.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class TipHost(private val scope: CoroutineScope) {
    var text by mutableStateOf("")
        private set
    var hint by mutableStateOf("")
        private set
    var rect by mutableStateOf(Rect.Zero)
        private set
    var below by mutableStateOf(false)
        private set
    var shown by mutableStateOf(false)
        private set
    private var warm = false
    private var job: Job? = null
    private var owner: Any? = null

    fun enter(o: Any, t: String, h: String, r: Rect, b: Boolean) {
        job?.cancel()
        owner = o
        val show = {
            text = t
            hint = h
            rect = r
            below = b
            shown = true
            warm = true
        }
        if (shown || warm) show() else job = scope.launch { delay(450); show() }
    }

    fun leave(o: Any) {
        if (owner != o) return
        job?.cancel()
        job = scope.launch {
            delay(80)
            shown = false
            owner = null
            delay(300)
            warm = false
        }
    }
}

val LocalTips = staticCompositionLocalOf<TipHost?> { null }

/** Gắn chú thích cho một nút. [below] = mở xuống (nút ở thanh trên). */
fun Modifier.tip(text: String, hint: String = "", below: Boolean = false): Modifier = composed {
    val host = LocalTips.current
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    var rect by remember { mutableStateOf(Rect.Zero) }
    val me = remember { Any() }
    LaunchedEffect(hovered, text, hint) {
        if (host == null) return@LaunchedEffect
        if (hovered) host.enter(me, text, hint, rect, below) else host.leave(me)
    }
    // nút biến mất lúc chuột còn ở trên (vào toàn màn hình, mở bảng): chú thích ẩn theo, không thì đứng mãi trên màn hình
    DisposableEffect(host) { onDispose { host?.leave(me) } }
    onGloballyPositioned { rect = it.boundsInRoot() }.hoverable(src)
}

/** Lớp vẽ chú thích, đặt trên cùng của cửa sổ (không chặn chuột). */
@Composable
fun TooltipLayer(host: TipHost) {
    val alpha by animateFloatAsState(if (host.shown) 1f else 0f, tween(160))
    if (alpha <= 0.01f && !host.shown) return
    val cx by animateFloatAsState(host.rect.center.x, tween(320, easing = UxSpring))
    var size by remember { mutableStateOf(IntSize.Zero) }
    val gap = with(LocalDensity.current) { 7.dp.toPx() }
    val arrowHalf = with(LocalDensity.current) { 4.5.dp.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth.toFloat()
        val x = (cx - size.width / 2f).coerceIn(4f, (maxW - size.width - 4f).coerceAtLeast(4f))
        val y = if (host.below) host.rect.bottom + gap else host.rect.top - size.height - gap
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .onSizeChanged { size = it }
                .graphicsLayer {
                    this.alpha = alpha
                    translationY = (1f - alpha) * (if (host.below) -4f else 4f) * density
                },
        ) {
            // Mũi nhọn chỉ đúng tâm nút, dù khung bị dịch vào trong ở mép.
            Box(
                Modifier
                    .offset { IntOffset((cx - x - arrowHalf).roundToInt(), if (host.below) (-arrowHalf).roundToInt() else (size.height - arrowHalf * 1.2f).roundToInt()) }
                    .size(9.dp)
                    .graphicsLayer { rotationZ = 45f }
                    .background(Pal.text, RoundedCornerShape(2.dp)),
            )
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).background(Pal.text).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(host.text, color = Pal.bg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (host.hint.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        host.hint,
                        color = Pal.bg.copy(alpha = 0.75f),
                        fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Pal.bg.copy(alpha = 0.12f)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}
