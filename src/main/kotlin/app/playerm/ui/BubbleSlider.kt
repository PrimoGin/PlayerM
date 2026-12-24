// Lucian UX/UI Prompt #017 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#017
// Tilting value bubble slider: bong bóng giá trị nghiêng ngược hướng kéo theo tốc độ (tối đa 22°),
// thôi kéo 90 ms thì bật thẳng lại bằng lò xo .55 s. Chuyển sang Compose cho thanh tua và âm lượng.
package app.playerm.ui

import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Thanh trượt có bong bóng. [value] 0..1. Khi kéo gọi [onChange], thả gọi [onFinish].
 * [hoverBubble]: hiện bong bóng cả khi chỉ rê chuột (dùng cho thanh tua: xem trước thời điểm).
 */
@Composable
fun BubbleSlider(
    value: Float,
    enabled: Boolean,
    label: (Float) -> String,
    onChange: (Float) -> Unit,
    onFinish: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Pal.accent,
    hoverBubble: Boolean = true,
    /** Vạch chia trên thanh (đầu các chương), 0..1. */
    marks: List<Float> = emptyList(),
    /** Đoạn tô khác màu (lặp A–B), 0..1; cuối < 0 = mới đặt điểm đầu. */
    span: Pair<Float, Float>? = null,
    /** Vẽ thêm phía trên bong bóng khi rê / kéo (ảnh xem trước của thanh tua), nhận vị trí 0..1. */
    preview: (@Composable (Float) -> Unit)? = null,
) {
    var widthPx by remember { mutableStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableStateOf(0f) }
    var hoverX by remember { mutableStateOf<Float?>(null) }
    var bubbleW by remember { mutableStateOf(0) }
    var bubbleH by remember { mutableStateOf(0) }
    var previewW by remember { mutableStateOf(0) }
    var previewH by remember { mutableStateOf(0) }
    // vòng nghe chuột sống lâu hơn một lần vẽ: luôn gọi bản mới nhất (độ dài phim, kiểu chữ… có thể đã đổi)
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    val tilt = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val settle = remember { arrayOfNulls<Job>(1) }

    val frac = (if (dragging) dragFrac else value).coerceIn(0f, 1f)
    val thumbScale by animateFloatAsState(if (dragging) 1.15f else 1f, tween(250, easing = UxSpring))
    val bubbleScale by animateFloatAsState(if (dragging) 1.1f else 1f, tween(250, easing = UxSpring))

    Box(
        modifier
            .height(26.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    var lastX = 0f
                    var lastT = 0L
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.first()
                        val x = ch.position.x
                        when (ev.type) {
                            PointerEventType.Press -> if (!ch.isConsumed && !ev.buttons.isSecondaryPressed) {
                                dragging = true
                                dragFrac = (x / widthPx).coerceIn(0f, 1f)
                                change(dragFrac)
                                lastX = x
                                lastT = ch.uptimeMillis
                                ch.consume()
                            }
                            PointerEventType.Move -> {
                                hoverX = x
                                // nhả chuột lúc đang ở cửa sổ khác thì không có báo nhả: kết thúc kéo ở đây, không thì
                                // thanh tua dính theo chuột và giờ phim đứng yên
                                if (dragging && !ch.pressed) {
                                    dragging = false
                                    finish(dragFrac)
                                }
                                if (dragging) {
                                    dragFrac = (x / widthPx).coerceIn(0f, 1f)
                                    change(dragFrac)
                                    val dt = maxOf(8L, ch.uptimeMillis - lastT)
                                    val vel = ((x - lastX) / density) / dt
                                    val target = (-vel * 14f).coerceIn(-22f, 22f)
                                    lastX = x
                                    lastT = ch.uptimeMillis
                                    settle[0]?.cancel()
                                    settle[0] = scope.launch {
                                        tilt.animateTo(target, tween(120, easing = LinearEasing))
                                        delay(90)
                                        tilt.animateTo(0f, tween(550, easing = UxSpring))
                                    }
                                    ch.consume()
                                }
                            }
                            PointerEventType.Release -> {
                                if (dragging) {
                                    dragging = false
                                    finish(dragFrac)
                                    settle[0]?.cancel()
                                    settle[0] = scope.launch { tilt.animateTo(0f, tween(550, easing = UxSpring)) }
                                }
                            }
                            PointerEventType.Exit -> hoverX = null
                            else -> {}
                        }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackH = 4.dp.toPx()
            val cy = size.height / 2
            val r = CornerRadius(trackH / 2)
            drawRoundRect(Color(0x33FFF4FA), Offset(0f, cy - trackH / 2), Size(size.width, trackH), r)
            drawRoundRect(color, Offset(0f, cy - trackH / 2), Size(size.width * frac, trackH), r)
            for (m in marks) if (m > 0.001f && m < 0.999f)
                drawRect(Pal.bg, Offset(size.width * m - 1.dp.toPx(), cy - trackH), Size(2.dp.toPx(), trackH * 2))
            if (span != null) {
                val a = size.width * span.first
                val h = 7.dp.toPx()
                if (span.second >= 0) drawRect(Pal.accent2.copy(alpha = 0.55f), Offset(a, cy - trackH / 2), Size(size.width * span.second - a, trackH))
                for (x in listOf(span.first, span.second)) if (x >= 0)
                    drawRect(Pal.accent2, Offset(size.width * x - 1.dp.toPx(), cy - h), Size(2.dp.toPx(), h * 2))
            }
            val tx = size.width * frac
            val rad = 7.dp.toPx() * thumbScale
            if (dragging) drawCircle(color.copy(alpha = 0.25f), rad + 5.dp.toPx(), Offset(tx, cy))
            drawCircle(if (enabled) Color.White else Color(0x66FFFFFF), rad, Offset(tx, cy))
        }

        val hx = hoverX
        val showBubble = enabled && (dragging || (hoverBubble && hx != null))
        if (showBubble) {
            val bx = if (dragging) widthPx * frac else (hx ?: 0f).coerceIn(0f, widthPx)
            val bFrac = if (dragging) frac else (bx / widthPx).coerceIn(0f, 1f)
            // ảnh xem trước: nằm trên bong bóng, sát mép thì dừng lại ở mép chứ không ra ngoài cửa sổ
            if (preview != null) Box(
                Modifier
                    .offset {
                        val side = 40.dp.roundToPx()
                        val lo = -side
                        val hi = (widthPx.toInt() + side - previewW).coerceAtLeast(lo)
                        IntOffset((bx - previewW / 2f).roundToInt().coerceIn(lo, hi), -bubbleH - previewH - 10.dp.roundToPx())
                    }
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .onSizeChanged { previewW = it.width; previewH = it.height },
            ) { preview(bFrac) }
            Box(
                Modifier
                    .offset { IntOffset((bx - bubbleW / 2f).roundToInt(), -bubbleH - 4.dp.roundToPx()) }
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .onSizeChanged { bubbleW = it.width; bubbleH = it.height }
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        rotationZ = tilt.value
                        scaleX = bubbleScale
                        scaleY = bubbleScale
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                // Mũi nhọn nhỏ dưới bong bóng
                Box(
                    Modifier
                        .offset(y = 4.dp)
                        .size(9.dp)
                        .graphicsLayer { rotationZ = 45f }
                        .background(Pal.text, RoundedCornerShape(2.dp)),
                )
                Text(
                    label(bFrac),
                    color = Pal.bg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Pal.text)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}
