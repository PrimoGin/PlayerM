// Lucian UX/UI Prompt #459 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#459
// Dynamic Island: một viên thuốc đen duy nhất, co giãn theo nội dung (.58 s lò xo), nội dung mới hiện ra
// với độ trễ nhỏ và phóng từ .9. Chuyển sang Compose làm thông báo trên video của PlayerM:
// mỗi lúc chỉ một thông báo, không thanh thời gian; âm lượng có vạch nhỏ chạy theo.
package app.playerm.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.AppState
import app.playerm.IslandMsg
import kotlinx.coroutines.delay

private val ResizeEase = CubicBezierEasing(0.3f, 1.32f, 0.5f, 1f)
private val ContentEase = CubicBezierEasing(0.3f, 1.4f, 0.5f, 1f)
private val ShowEase = CubicBezierEasing(0.34f, 1.6f, 0.5f, 1f)

@Composable
fun IslandOverlay(app: AppState, modifier: Modifier = Modifier) {
    val msg = app.island
    // Tự ẩn: 2,5 s (lỗi 5 s), đếm lại mỗi khi nội dung đổi.
    LaunchedEffect(msg?.id, msg?.text) {
        val m = msg ?: return@LaunchedEffect
        delay(if (m.error) 5000 else 2500)
        if (app.island?.id == m.id) app.island = null
    }
    AnimatedVisibility(
        visible = msg != null,
        modifier = modifier,
        enter = scaleIn(tween(450, easing = ShowEase), initialScale = 0.6f, transformOrigin = TransformOrigin(0.5f, 0f)) + fadeIn(tween(200)),
        exit = scaleOut(tween(260), targetScale = 0.7f, transformOrigin = TransformOrigin(0.5f, 0f)) + fadeOut(tween(220)),
    ) {
        val last = msg ?: app.lastIsland
        val shape = RoundedCornerShape(18.dp)
        if (last != null) Box(
            Modifier
                .shadow(14.dp, shape)
                .clip(shape)
                .background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.13f), shape)
                .animateContentSize(tween(580, easing = ResizeEase))
                .height(36.dp)
                .widthIn(min = 120.dp, max = 560.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = last,
                contentKey = { if (it.volume != null) "volume" else it.id },
                transitionSpec = {
                    (fadeIn(tween(300, delayMillis = 130)) + scaleIn(tween(500, delayMillis = 100, easing = ContentEase), initialScale = 0.9f))
                        .togetherWith(fadeOut(tween(160)))
                },
            ) { m -> IslandContent(m) }
        }
    }
}

@Composable
private fun IslandContent(m: IslandMsg) {
    Row(Modifier.fillMaxHeight().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        val vol = m.volume
        if (vol != null) {
            Text("Âm lượng", color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.width(10.dp))
            val f by animateFloatAsState(vol / 200f, tween(250, easing = UxEase))
            Box(Modifier.width(90.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Pal.accent2))
            }
            Spacer(Modifier.width(10.dp))
            Text("$vol%", color = Color.White, fontSize = 12.sp, modifier = Modifier.width(38.dp))
        } else {
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (m.error) Pal.accent else Pal.ok))
            Spacer(Modifier.width(9.dp))
            Text(m.text, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
