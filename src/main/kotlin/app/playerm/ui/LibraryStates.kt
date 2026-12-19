// Lucian UX/UI Prompt #439 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#439
// Skeleton card: khung xương đúng chỗ nội dung, một vệt sáng quét qua (1.25 s ease-in-out, lặp lại).
// Lucian UX/UI Prompt #090 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#090
// Error widget that plugs back in: phích cắm rút ra, vòng quanh nút đếm ngược đến lần tự thử lại;
// thử lại thì phích cắm vào và lắc, hỏng thì bật ra kèm tia lửa. Chuyển sang Compose cho lỗi NAS / PikPak.
package app.playerm.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ #439 khung xương

@Composable
fun SkeletonRows(count: Int = 7) {
    val t = rememberInfiniteTransition()
    val p by t.animateFloat(-0.6f, 1.6f, infiniteRepeatable(tween(1250, easing = FastOutSlowInEasing), RepeatMode.Restart))
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(count) { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bone(p, Modifier.size(width = 52.dp, height = 32.dp), 4.dp)
                Spacer(Modifier.width(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Bone(p, Modifier.fillMaxWidth(if (i % 2 == 0) 0.78f else 0.62f).height(11.dp), 5.dp)
                    Bone(p, Modifier.fillMaxWidth(0.4f).height(9.dp), 5.dp)
                }
            }
        }
    }
}

@Composable
private fun Bone(phase: Float, modifier: Modifier, radius: Dp) {
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(Pal.surface2)
            .drawWithContent {
                drawContent()
                val w = size.width
                val cx = w * phase
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.07f), Color.Transparent),
                        start = Offset(cx - w * 0.4f, 0f),
                        end = Offset(cx + w * 0.4f, size.height),
                    ),
                )
            },
    )
}

// ------------------------------------------------------------------ #090 phích cắm khi mất kết nối

/** Giây chờ trước lần tự thử lại thứ [fails]: 5, 10, 20, 40, 60 giây. */
private fun backoff(fails: Int): Int = minOf(60, 5 shl (fails - 1).coerceIn(0, 4))

@Composable
fun ErrorPlug(message: String, fails: Int, onRetry: () -> Unit) {
    val scope = rememberCoroutineScope()
    val wait = backoff(fails)
    val plug = remember { Animatable(0f) }    // 0 = rút ra, 1 = cắm vào
    val spark = remember { Animatable(0f) }
    val ring = remember(fails) { Animatable(1f) }
    var left by remember(fails) { mutableStateOf(wait) }
    var busy by remember(fails) { mutableStateOf(false) }

    suspend fun plugInAndRetry() {
        if (busy) return
        busy = true
        plug.animateTo(1f, tween(380, easing = UxEase))
        plug.animateTo(1.08f, tween(70))
        plug.animateTo(0.97f, tween(70))
        plug.animateTo(1f, tween(70))
        onRetry()
    }

    LaunchedEffect(fails) {
        if (fails > 1) {
            // Vừa thử lại mà hỏng: bật ra kèm tia lửa.
            plug.snapTo(0.9f)
            launch {
                spark.snapTo(1f)
                spark.animateTo(0f, tween(520))
            }
            plug.animateTo(0f, tween(700, easing = UxSpring))
        }
        launch { ring.animateTo(0f, tween(wait * 1000, easing = LinearEasing)) }
        for (s in wait downTo 1) {
            left = s
            delay(1000)
        }
        left = 0
        plugInAndRetry()
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlugArt(plug.value, spark.value, Modifier.size(width = 180.dp, height = 70.dp))
        Spacer(Modifier.height(12.dp))
        Text("Mất kết nối", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(message, color = Pal.muted, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center, maxLines = 4)
        Spacer(Modifier.height(14.dp))
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(width = 150.dp, height = 40.dp)) {
                val sw = 2.dp.toPx()
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Pal.line, style = Stroke(sw), cornerRadius = r)
                // Vòng đếm ngược: phần còn lại của viền
                drawRoundRect(
                    Pal.accent2,
                    size = Size(size.width * ring.value, size.height),
                    style = Stroke(sw, cap = StrokeCap.Round),
                    cornerRadius = r,
                )
            }
            Text(
                if (busy) "Đang thử…" else "Thử lại ngay",
                color = Pal.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .clickable(enabled = !busy) { scope.launch { plugInAndRetry() } }
                    .padding(horizontal = 22.dp, vertical = 9.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (busy) "" else "Tự thử lại sau ${left}s",
            color = Pal.muted,
            fontSize = 11.sp,
        )
    }
}

/** Ổ cắm bên phải (đèn đỏ), dây và phích cắm bên trái trượt vào theo [plug]. */
@Composable
private fun PlugArt(plug: Float, spark: Float, modifier: Modifier) {
    Canvas(modifier) {
        val h = size.height
        val cy = h / 2
        val socketW = 46.dp.toPx()
        val socketX = size.width - socketW
        // Ổ cắm
        drawRoundRect(Pal.surface2, Offset(socketX, cy - 24.dp.toPx()), Size(socketW, 48.dp.toPx()), CornerRadius(10.dp.toPx()))
        drawCircle(Pal.bg, 3.dp.toPx(), Offset(socketX + 9.dp.toPx(), cy - 6.dp.toPx()))
        drawCircle(Pal.bg, 3.dp.toPx(), Offset(socketX + 9.dp.toPx(), cy + 6.dp.toPx()))
        val lit = plug >= 0.99f
        drawCircle(if (lit) Pal.ok else Pal.accent, 3.5.dp.toPx(), Offset(socketX + socketW - 11.dp.toPx(), cy - 14.dp.toPx()))
        // Phích cắm: đi từ xa (cách ổ 42dp) tới sát ổ
        val headW = 30.dp.toPx()
        val gap = 42.dp.toPx() * (1f - plug.coerceIn(0f, 1.1f))
        val headX = socketX - headW - gap + (plug - 1f).coerceAtLeast(0f) * 20.dp.toPx()
        drawLine(Pal.muted, Offset(0f, cy), Offset(headX, cy), 4.dp.toPx(), StrokeCap.Round)
        drawRoundRect(Pal.accent2, Offset(headX, cy - 14.dp.toPx()), Size(headW, 28.dp.toPx()), CornerRadius(7.dp.toPx()))
        val pinX = headX + headW
        drawLine(Pal.text, Offset(pinX, cy - 6.dp.toPx()), Offset(pinX + 9.dp.toPx(), cy - 6.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        drawLine(Pal.text, Offset(pinX, cy + 6.dp.toPx()), Offset(pinX + 9.dp.toPx(), cy + 6.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        // Tia lửa khi bật ra
        if (spark > 0f) {
            val c = Offset(socketX - 6.dp.toPx(), cy)
            val len = 14.dp.toPx() * (1.25f - spark * 0.85f)
            for (k in 0 until 6) {
                val a = Math.toRadians(-75.0 + k * 30.0)
                val dir = Offset(-kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                drawLine(
                    Color(0xFFFFD166).copy(alpha = spark),
                    c + dir * (len * 0.4f),
                    c + dir * len,
                    2.dp.toPx(),
                    StrokeCap.Round,
                )
            }
        }
    }
}
