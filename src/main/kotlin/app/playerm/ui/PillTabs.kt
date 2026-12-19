// Lucian UX/UI Prompt #039 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#039
// Sliding pill tabs: viên màu kéo giãn và trượt sang tab được chọn (.5 s lò xo).
// Danh sách bên dưới trượt vào theo hướng di chuyển (xem EntryRow trong LibraryPanel).
package app.playerm.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun PillTabs(tabs: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val pos = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    val target = pos[selected]
    val x by animateFloatAsState(target?.first ?: 0f, tween(500, easing = UxSpring))
    val w by animateFloatAsState(target?.second ?: 0f, tween(500, easing = UxSpring))
    val density = LocalDensity.current
    val pill = RoundedCornerShape(999.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(8.dp)
            .clip(pill)
            .background(Pal.bg)
            .padding(4.dp),
    ) {
        if (target != null) {
            Box(
                Modifier
                    .offset { IntOffset(x.roundToInt(), 0) }
                    .width(with(density) { w.toDp() })
                    .height(30.dp)
                    .shadow(6.dp, pill)
                    .clip(pill)
                    .background(Pal.accent),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            for ((id, label) in tabs) {
                val on = id == selected
                Box(
                    Modifier
                        .weight(1f)
                        .height(30.dp)
                        .onGloballyPositioned { c -> pos[id] = c.positionInParent().x to c.size.width.toFloat() }
                        .clip(pill)
                        .clickable { onSelect(id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (on) Pal.text else Pal.muted,
                        fontSize = 12.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
