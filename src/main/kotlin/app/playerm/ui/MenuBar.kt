// Lucian UX/UI Prompt #475 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#475
// Morphing popover: bảng menu nở ra từ nút với độ vọt nhẹ, các mục nổi lên lần lượt (45 ms mỗi mục).
// Chuyển sang Compose cho PlayerM: menu "PlayerM ▾" hai tầng và menu AI.
package app.playerm.ui

import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

/**
 * Một mục menu. [sep] = đường kẻ ngăn; [children] = menu con (có dấu ›);
 * [checked] khác null = mục có dấu chọn; [enabled] = false thì mờ, không bấm được.
 */
class MenuEntry(
    val text: String = "",
    val hint: String = "",
    val sep: Boolean = false,
    val children: List<MenuEntry>? = null,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val action: () -> Unit = {},
)

/** Bảng nổi nở ra từ [origin] (góc của nút), co lại khi đóng. */
@Composable
fun MorphPopover(
    open: Boolean,
    onDismiss: () -> Unit,
    alignment: Alignment,
    offset: IntOffset,
    origin: TransformOrigin,
    /** false: không giữ bàn phím và không nuốt chuột; bấm ra ngoài thì bảng đóng và cú bấm vẫn tới đúng chỗ. */
    focusable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = open
    if (!state.currentState && !state.targetState) return
    Popup(
        alignment = alignment,
        offset = offset,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = focusable, dismissOnClickOutside = true),
    ) {
        AnimatedVisibility(
            visibleState = state,
            enter = scaleIn(tween(500, easing = PanelSpring), initialScale = 0.35f, transformOrigin = origin) + fadeIn(tween(300, easing = UxEase)),
            exit = scaleOut(tween(220, easing = UxEase), targetScale = 0.5f, transformOrigin = origin) + fadeOut(tween(180)),
        ) {
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .padding(10.dp)
                    .shadow(18.dp, shape)
                    .clip(shape)
                    .background(Pal.surface)
                    .border(1.dp, Pal.line, shape)
                    .padding(6.dp)
                    .widthIn(min = 200.dp),
                content = content,
            )
        }
    }
}

/** Một mục trong bảng nổi: nổi lên theo thứ tự [index], sáng nền khi rê chuột. */
@Composable
fun MorphItem(
    index: Int,
    text: String,
    hint: String = "",
    highlighted: Boolean = false,
    onHover: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(110L + index * 45L)
        a.animateTo(1f, tween(420, easing = PanelSpring))
    }
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    LaunchedEffect(hovered) { if (hovered) onHover?.invoke() }
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = a.value.coerceIn(0f, 1f)
                translationY = (1f - a.value) * 10.dp.toPx()
            }
            .clip(RoundedCornerShape(10.dp))
            .background(if (hovered || highlighted) Pal.surface2 else Color.Transparent)
            .hoverable(src)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Pal.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (hint.isNotEmpty()) {
            Spacer(Modifier.width(20.dp))
            Text(hint, color = Pal.muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun MorphSeparator() {
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 8.dp).height(1.dp).background(Pal.line))
}

@Composable
fun MorphLabel(text: String) {
    Text(text, color = Pal.muted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
}

/** Nút "PlayerM ▾" ở góc trái thanh tiêu đề: mở menu kiểu PotPlayer (một cột, menu con) ngay dưới nút. */
@Composable
fun PlayerMMenuButton() {
    val host = LocalMenu.current
    var anchor by remember { mutableStateOf(IntOffset.Zero) }
    Row(
        Modifier
            .fillMaxHeight()
            .onGloballyPositioned { val b = it.boundsInWindow(); anchor = IntOffset(b.left.toInt(), b.bottom.toInt()) }
            .background(if (host?.open == true && host.fromButton) Pal.surface2 else Color.Transparent)
            .clickable { host?.show(anchor, fromButton = true) }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(AppIcon.painter, null, Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("PlayerM", color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text("  ▾", color = Pal.muted, fontSize = 11.sp)
    }
}
