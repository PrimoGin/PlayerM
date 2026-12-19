// Lucian UX/UI Prompt #435 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#435
// Toast notifications: bật lên từ dưới, biểu tượng nảy vào, thanh thời gian chạy ngược; xếp chồng tối đa 3,
// rê chuột thì xoè ra và dừng đếm giờ. Chuyển sang Compose cho thông báo của PlayerM.
package app.playerm.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.AppState
import app.playerm.Toast
import kotlinx.coroutines.delay

private val CARD_H = 52.dp
private val FAN_STEP = 58.dp

@Composable
fun ToastStack(app: AppState, modifier: Modifier = Modifier) {
    val shown = app.toasts.takeLast(3)
    if (shown.isEmpty()) return
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val h by animateDpAsState(if (hovered) CARD_H + FAN_STEP * (shown.size - 1) else CARD_H, tween(620, easing = ToastSpring))
    Box(modifier.width(440.dp).height(h).hoverable(src), contentAlignment = Alignment.BottomCenter) {
        shown.forEachIndexed { idx, t ->
            key(t.id) { ToastCard(app, t, depth = shown.size - 1 - idx, fanned = hovered) }
        }
    }
}

@Composable
private fun ToastCard(app: AppState, t: Toast, depth: Int, fanned: Boolean) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(620, easing = ToastSpring)) }
    val d by animateFloatAsState(depth.toFloat(), tween(620, easing = ToastSpring))
    val fan by animateFloatAsState(if (fanned) 1f else 0f, tween(620, easing = ToastSpring))
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(80)
        pop.animateTo(1f, tween(500, easing = PopSpring))
    }
    // Thanh thời gian: chạy ngược, dừng khi rê chuột vào chồng thông báo.
    val bar = remember(t.text) { Animatable(1f) }
    LaunchedEffect(fanned, t.text) {
        if (!fanned) {
            bar.animateTo(0f, tween((bar.value * t.ms).toInt().coerceAtLeast(1), easing = LinearEasing))
            app.toasts.removeAll { it.id == t.id }
        }
    }
    val tint = if (t.error) Pal.accent else Pal.ok
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(CARD_H)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 1f)
                val e = enter.value
                val stackY = d * (10.dp.toPx() * (1 - fan) + FAN_STEP.toPx() * fan)
                translationY = (1f - e) * 64.dp.toPx() - stackY
                val s = 1f - d * 0.06f * (1 - fan)
                scaleX = s
                scaleY = s
                alpha = e.coerceIn(0f, 1f) * (1f - d * 0.22f * (1 - fan))
            }
            .shadow(14.dp, shape)
            .clip(shape)
            .background(Pal.surface2)
            .border(1.dp, Pal.line, shape),
    ) {
        Row(
            Modifier.fillMaxWidth().fillMaxHeight().padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .graphicsLayer { val p = pop.value; scaleX = p; scaleY = p }
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (t.error) "!" else "✓", color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(11.dp))
            Text(
                t.text,
                color = Pal.text,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "×",
                color = Pal.muted,
                fontSize = 18.sp,
                modifier = Modifier.clip(CircleShape).clickable { app.toasts.removeAll { it.id == t.id } }.padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 14.dp, vertical = 5.dp)
                .fillMaxWidth(bar.value)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tint.copy(alpha = 0.75f)),
        )
    }
}
