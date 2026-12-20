package app.playerm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.Actions
import app.playerm.AppState
import app.playerm.TABS
import app.playerm.core.Nas
import app.playerm.data.Entry
import app.playerm.data.Services
import app.playerm.data.Settings
import app.playerm.data.fmtTime
import app.playerm.data.humanSize

@Composable
fun LibraryPanel(app: AppState, actions: Actions, modifier: Modifier = Modifier.width(300.dp)) {
    LaunchedEffect(app.stackKey(), app.reloadTick) { app.load() }

    Column(modifier.fillMaxHeight().background(Pal.surface)) {
        PillTabs(TABS, app.tab) { app.selectTab(it) }

        PmField(
            value = app.query,
            onChange = { app.query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            placeholder = "Tìm trong thư mục này…",
            onFocus = { app.typing = it },
        )

        // Đường dẫn + làm mới
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                val root = TABS.first { it.first == app.tab }.second
                Crumb(root, last = app.stack().isEmpty()) { app.goTo(0) }
                app.stack().forEachIndexed { i, e ->
                    Text(" › ", color = Pal.muted, fontSize = 12.sp)
                    Crumb(e.name, last = i == app.stack().lastIndex) { app.goTo(i + 1) }
                }
            }
            if (!app.libDetached) {
                Text(
                    "Tách",
                    color = Pal.accent2,
                    fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { actions.toggleDetach() }.padding(4.dp)
                        .tip("Tách danh sách ra cửa sổ riêng"),
                )
            }
            Text(
                "Làm mới",
                color = Pal.accent2,
                fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { app.refresh() }.padding(4.dp),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val err = app.error
            when {
                app.loading -> SkeletonRows()
                err != null && (app.tab == "nas" || (app.tab == "pk" && !err.startsWith("Chưa đăng nhập"))) ->
                    ErrorPlug(err, app.fails) { app.refresh() }
                err != null -> Column(Modifier.padding(12.dp)) {
                    Text(err, color = Pal.accent, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    if (app.tab == "pk") PmButton("Đăng nhập", { app.dialog = Dlg.PikPak }, primary = true)
                    else PmButton("Thử lại", { app.refresh() })
                }
                else -> {
                    val items = sortEntries(
                        app.listing.filter { app.query.isBlank() || it.name.contains(app.query.trim(), ignoreCase = true) },
                        app.sortKey,
                        app.sortAsc,
                    )
                    if (items.isEmpty()) Note(emptyText(app))
                    else LazyColumn(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
                        itemsIndexed(items, key = { _, it -> it.key }) { i, e ->
                            // Lucian #317: đổi cách sắp xếp thì các hàng bay về chỗ mới.
                            Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = tween(600, easing = FlyEase))) {
                                EntryRow(app, e, i) { if (e.dir) app.enter(e) else actions.play(e, items) }
                            }
                        }
                    }
                }
            }
        }

        // Tài khoản / nguồn
        @Suppress("UNUSED_VARIABLE") val tick = app.dataTick
        val pk = Services.pikpak
        val (info, btn, dlg) = when (app.tab) {
            "pk" -> if (pk.isLoggedIn) Triple("Đã đăng nhập · ${pk.username()}", "Tài khoản", Dlg.PikPak)
            else Triple("Chưa đăng nhập PikPak", "Đăng nhập", Dlg.PikPak)
            "nas" -> Triple("${Nas.all().size} NAS đã lưu", "Quản lý NAS", Dlg.NasEdit)
            "web" -> Triple("${app.web.recent().size} link gần đây · Ctrl+V để dán", "Mở link…", Dlg.OpenLink)
            else -> Triple("${Settings.folders().size} thư mục đã thêm", "Thư mục…", Dlg.Folders)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.line))
        SortBar(app, actions)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(info, color = Pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            PmButton(btn, { app.dialog = dlg })
        }
    }
}

private fun emptyText(app: AppState): String = when {
    app.query.isNotBlank() -> "Không có mục nào khớp \"${app.query.trim()}\"."
    app.stack().isNotEmpty() -> "Thư mục trống."
    app.tab == "local" -> "Chưa có thư mục phim. Bấm Thư mục… ở dưới để thêm."
    app.tab == "nas" -> "Chưa có NAS. Bấm Quản lý NAS ở dưới để thêm."
    app.tab == "web" -> "Chưa có link. Bấm Mở link… ở dưới, hoặc chép link rồi bấm Ctrl+V trong cửa sổ."
    else -> "PikPak trống."
}

@Composable
private fun Crumb(text: String, last: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (last) Pal.text else Pal.accent2,
        fontSize = 12.sp,
        maxLines = 1,
        modifier = Modifier.clickable(enabled = !last, onClick = onClick),
    )
}

@Composable
private fun Note(text: String) {
    Text(text, color = Pal.muted, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
}

@Composable
private fun EntryRow(app: AppState, e: Entry, index: Int, onClick: () -> Unit) {
    val isCur = !e.dir && app.current?.key == e.key
    val resume = if (e.dir) 0L else Settings.resume(e.key)
    // Lucian #039: các hàng trượt vào lần lượt (45 ms) từ hướng vừa di chuyển. Hàng hiện ra do cuộn thì không trượt.
    val fresh = System.currentTimeMillis() - app.listShownAt < 700 && index < 14
    val appear = remember(app.listGen) { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(app.listGen) {
        if (appear.value < 1f) {
            delay(index * 45L)
            appear.animateTo(1f, tween(550, easing = UxSpring))
        }
    }
    val dir = app.navDir
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value.coerceIn(0f, 1f)
                translationX = (1f - appear.value) * dir * 36.dp.toPx()
            }
            .clip(RoundedCornerShape(6.dp))
            .background(if (isCur) Pal.accent.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val thumbShape = RoundedCornerShape(4.dp)
        val thumb = Modifier.size(width = 52.dp, height = 32.dp).clip(thumbShape)
        Box(
            if (e.dir) thumb.background(Pal.bg)
            else thumb.background(Brush.linearGradient(listOf(Color(0xFF3B2F6E), Pal.accent.copy(alpha = 0.45f)))),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (e.dir) "▸" else "▶", color = if (e.dir) Pal.accent2 else Pal.text, fontSize = 13.sp)
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    e.name,
                    color = Pal.text,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isCur) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "đang xem",
                        color = Pal.text,
                        fontSize = 10.sp,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Pal.accent).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            val meta = buildList {
                if (e.dir) { if (e.note.isNotEmpty()) add(e.note) }
                else {
                    if (e.durationSec > 0) add(fmtTime(e.durationSec * 1000))
                    humanSize(e.size).takeIf { it.isNotEmpty() }?.let { add(it) }
                    if (resume > 0 && !isCur) add("xem dở ${fmtTime(resume)}")
                }
            }.joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, color = Pal.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// Lucian UX/UI Prompt #317 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#317
// Sort list with flying rows: đổi khoá sắp xếp (bấm lại để đảo chiều), các hàng trượt về chỗ mới (.6 s).
private val FlyEase = androidx.compose.animation.core.CubicBezierEasing(0.3f, 1.1f, 0.4f, 1f)

/** Thư mục luôn đứng trước, rồi xếp theo tên / ngày / dung lượng. */
private fun sortEntries(list: List<Entry>, key: String, asc: Boolean): List<Entry> {
    val byKey: Comparator<Entry> = when (key) {
        "date" -> compareBy { it.mtime }
        "size" -> compareBy { it.size }
        else -> Comparator { a, b -> app.playerm.data.NaturalOrder.compare(a.name, b.name) }
    }
    val dirOrder = compareBy<Entry> { !it.dir }
    return list.sortedWith(dirOrder.then(if (asc) byKey else byKey.reversed()))
}

@Composable
private fun SortBar(app: AppState, actions: Actions) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Sắp xếp", color = Pal.muted, fontSize = 11.sp, modifier = Modifier.padding(end = 4.dp))
        for ((k, label) in listOf("name" to "Tên", "date" to "Ngày", "size" to "Dung lượng")) {
            val on = app.sortKey == k
            val shape = RoundedCornerShape(99.dp)
            Text(
                label + if (on) (if (app.sortAsc) " ↑" else " ↓") else "",
                color = if (on) Pal.text else Pal.muted,
                fontSize = 11.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                    .clip(shape)
                    .background(if (on) Pal.surface2 else Color.Transparent)
                    .clickable { actions.sortBy(k) }
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
    }
}
