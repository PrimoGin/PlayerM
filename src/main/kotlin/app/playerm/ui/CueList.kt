package app.playerm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.Actions
import app.playerm.AiCue
import app.playerm.AppState
import app.playerm.data.fmtTime
import kotlinx.coroutines.delay

/**
 * Danh sách câu phụ đề AI bên phải hình (HANDOFF mục 36; ý học từ LLPlayer, phím Alt+E như PotPlayer). Câu đang nói
 * được tô và danh sách tự chạy theo; Sơn cuộn thì thôi chạy theo 6 giây. Bấm một câu là tua tới câu đó.
 */
@Composable
fun CueList(app: AppState, actions: Actions, width: androidx.compose.ui.unit.Dp = 320.dp) {
    val ai = app.ai
    var query by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    LaunchedEffect(app.aiOn, app.current?.key) { while (true) { ai.loadAll(); delay(1500) } }

    val all = ai.allCues
    val shown = remember(all, query) {
        val q = query.trim()
        if (q.isEmpty()) all else all.filter { it.text.contains(q, ignoreCase = true) || it.tr?.contains(q, ignoreCase = true) == true }
    }
    // câu đang nói (hoặc câu vừa nói xong khi đang im lặng)
    val now by remember(shown) { derivedStateOf { lastStarted(shown, app.time - app.subDelayMs) } }
    val list = rememberLazyListState()
    var touchedAt by remember { mutableStateOf(0L) }
    LaunchedEffect(now, shown.size) {
        if (now < 0 || query.isNotBlank() || System.currentTimeMillis() - touchedAt < 6000) return@LaunchedEffect
        // để câu đang nói ở khoảng một phần ba trên của cột
        list.animateScrollToItem(now, -list.layoutInfo.viewportSize.height / 3)
    }

    Column(Modifier.width(width).fillMaxHeight().background(Pal.surface)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Danh sách câu", color = Pal.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(
                if (query.isBlank()) "${all.size} câu" else "${shown.size} / ${all.size}",
                color = Pal.muted, fontSize = 11.sp, modifier = Modifier.weight(1f),
            )
            Text("✕", color = Pal.muted, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { actions.cueList() }.padding(horizontal = 8.dp, vertical = 4.dp))
        }
        PmField(
            query, { query = it },
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown && (it.key == Key.Escape || it.key == Key.Enter)) { focus.clearFocus(); true } else false
            },
            placeholder = "Tìm trong phụ đề…",
            onFocus = { app.typingCue = it },
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.type == PointerEventType.Scroll) touchedAt = System.currentTimeMillis()
                    }
                }
            },
        ) {
            if (shown.isEmpty()) Text(
                when {
                    app.current == null -> "Mở một phim trước."
                    !app.aiOn -> "Bật phụ đề AI (Alt+I) để có danh sách câu."
                    query.isNotBlank() -> "Không có câu nào khớp."
                    else -> "Đang nghe phim…"
                },
                color = Pal.muted, fontSize = 12.sp, modifier = Modifier.padding(14.dp),
            )
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 6.dp), state = list) {
                itemsIndexed(shown, key = { i, c -> "${c.start}:$i" }) { i, c ->
                    CueRow(c, i == now && query.isBlank()) {
                        touchedAt = 0
                        actions.seekTo(c.start)
                    }
                }
            }
        }
    }
}

/** Câu cuối cùng đã bắt đầu tại [ms] (tìm nhị phân); -1 nếu chưa tới câu đầu. */
internal fun lastStarted(cues: List<AiCue>, ms: Long): Int {
    var lo = 0
    var hi = cues.size - 1
    var at = -1
    while (lo <= hi) {
        val mid = (lo + hi) / 2
        if (cues[mid].start <= ms + 80) { at = mid; lo = mid + 1 } else hi = mid - 1
    }
    return at
}

@Composable
private fun CueRow(c: AiCue, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (on) Pal.accent.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
        Text(fmtTime(c.start), color = if (on) Pal.accent else Pal.muted, fontSize = 11.sp, modifier = Modifier.width(50.dp).padding(top = 1.dp))
        Column(Modifier.weight(1f)) {
            Text(c.text, color = Pal.text, fontSize = 13.sp, lineHeight = 17.sp)
            val tr = c.tr
            if (!tr.isNullOrBlank()) Text(tr, color = Pal.accent2, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}
