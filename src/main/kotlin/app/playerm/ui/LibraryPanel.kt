package app.playerm.ui

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import app.playerm.data.Thumbs
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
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

    val searchFocus = remember { FocusRequester() }
    var searchOn by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(app.focusSearch) {
        if (app.focusSearch > 0) {
            grabFocus(searchFocus, 60) { searchOn } // cửa sổ danh sách tách riêng cần lên trước đã
            app.focusSearch = 0 // về 0, không thì lần sau danh sách hiện lại sẽ giành con trỏ
        }
    }
    Column(
        modifier.fillMaxHeight().background(Pal.surface)
            // nút Back bên hông chuột (nút 4): lùi một cấp thư mục
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.type == PointerEventType.Press && ev.buttons.isBackPressed) {
                            app.goBack()
                            ev.changes.forEach { it.consume() }
                        }
                    }
                }
            },
    ) {
        PillTabs(TABS, app.tab) { app.selectTab(it) }

        if (app.tab == "web") {
            // tab Link: ô dán link ngay đầu (Sơn 22/12), Enter hoặc ▶ để phát; Referer ở hộp Mở link… (Ctrl+U)
            var url by remember { mutableStateOf("") }
            fun go() {
                val u = url.trim()
                if (u.isNotEmpty()) { actions.openLink(u); url = ""; focus.clearFocus() }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                PmField(
                    value = url,
                    onChange = { url = it },
                    modifier = Modifier.weight(1f).focusRequester(searchFocus).onFocusChanged { searchOn = it.hasFocus }.onPreviewKeyEvent {
                        when {
                            it.type != KeyEventType.KeyDown -> false
                            it.key == Key.Enter -> { go(); true }
                            it.key == Key.Escape -> { focus.clearFocus(); true }
                            else -> false
                        }
                    },
                    placeholder = "Dán link video (Ctrl+V) rồi Enter…",
                    onFocus = { app.typing = it },
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)).background(if (url.isBlank()) Pal.surface2 else Pal.accent)
                        .clickable(enabled = url.isNotBlank()) { go() }.tip("Phát link này"),
                    contentAlignment = Alignment.Center,
                ) { Text("▶", color = Pal.text, fontSize = 13.sp) }
            }
        } else {
            PmField(
                value = app.query,
                onChange = { app.query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).focusRequester(searchFocus).onFocusChanged { searchOn = it.hasFocus }.onPreviewKeyEvent {
                    // Esc / Enter: thôi gõ, trả bàn phím cho phím tắt (chữ tìm vẫn giữ)
                    if (it.type == KeyEventType.KeyDown && (it.key == Key.Escape || it.key == Key.Enter)) { focus.clearFocus(); true } else false
                },
                placeholder = "Tìm trong thư mục này… (Ctrl+F)",
                onFocus = { app.typing = it },
            )
        }

        // Đường dẫn + làm mới
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // nút lùi một cấp (mờ khi đang ở gốc); Alt+← và nút Back của chuột cũng lùi
            val canBack = app.stack().isNotEmpty()
            Box(
                Modifier.size(24.dp).clip(RoundedCornerShape(4.dp)).clickable(enabled = canBack) { app.goBack() }
                    .tip("Thư mục trước", "Alt+←"),
                contentAlignment = Alignment.Center,
            ) {
                Text("←", color = if (canBack) Pal.text else Pal.muted.copy(alpha = 0.35f), fontSize = 15.sp)
            }
            Spacer(Modifier.width(4.dp))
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
                        .tip("Tách danh sách ra cửa sổ riêng", "Ctrl+F6"),
                )
            }
            Text(
                "Làm mới",
                color = Pal.accent2,
                fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { app.refresh() }.padding(4.dp).tip("Làm mới danh sách", "Ctrl+R"),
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
            "web" -> Triple("${app.web.recent().size} link gần đây", "Mở link…", Dlg.OpenLink)
            else -> Triple("${Settings.folders().size} thư mục đã thêm", "Thư mục…", Dlg.Folders)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.line))
        SortBar(app, actions)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (app.tab == "pk" && actions.sharedNow) "Link chia sẻ, chưa lưu" else info, color = Pal.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            if (app.tab == "pk" && actions.sharedNow) PmButton("Lưu và xem tiếp", { actions.saveShared() }, primary = true,
                modifier = Modifier.tip("Lưu phim chia sẻ đang xem vào PikPak của mình rồi phát tiếp"))
            else PmButton(btn, { app.dialog = dlg })
        }
    }
}

private fun emptyText(app: AppState): String = when {
    app.query.isNotBlank() -> "Không có mục nào khớp \"${app.query.trim()}\"."
    app.stack().isNotEmpty() -> "Thư mục trống."
    app.tab == "local" -> "Chưa có thư mục phim. Bấm Thư mục… ở dưới để thêm."
    app.tab == "nas" -> "Chưa có NAS. Bấm Quản lý NAS ở dưới để thêm."
    app.tab == "web" -> "Chưa có link. Dán link vào ô trên rồi Enter, hoặc chép link rồi bấm Ctrl+V ở bất cứ đâu trong cửa sổ."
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
        // ảnh nhỏ 16:9: thư mục = hình thư mục; phim = khung hình (ffmpeg / PikPak), thời lượng góc phải, vạch xem dở
        val thumbShape = RoundedCornerShape(5.dp)
        var info by remember(e.key) { mutableStateOf(Thumbs.cached(e)) }
        if (!e.dir && info == null && Thumbs.wants(e)) LaunchedEffect(e.key) {
            info = runCatching { Thumbs.load(e) { app.source(e.src).playUrl(e) } }.getOrNull()
        }
        val dur = if (e.durationSec > 0) e.durationSec else info?.durationSec ?: 0L
        Box(
            Modifier.size(width = 72.dp, height = 40.dp).clip(thumbShape)
                .background(
                    if (e.dir) Brush.linearGradient(listOf(Pal.surface2, Pal.bg))
                    else Brush.linearGradient(listOf(Color(0xFF3B2F6E), Pal.accent.copy(alpha = 0.45f))),
                ),
            contentAlignment = Alignment.Center,
        ) {
            val img = info?.image
            when {
                e.dir -> FolderGlyph(Modifier.size(width = 30.dp, height = 24.dp))
                img != null -> Image(img, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                else -> Text("▶", color = Pal.text.copy(alpha = 0.8f), fontSize = 13.sp)
            }
            if (!e.dir && dur > 0) Text(
                fmtTime(dur * 1000), color = Color.White, fontSize = 9.sp, lineHeight = 11.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp).clip(RoundedCornerShape(3.dp))
                    .background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 3.dp),
            )
            if (!e.dir && resume > 0 && dur > 0) Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth((resume / 1000f / dur).coerceIn(0.03f, 1f)).height(2.dp).background(Pal.accent),
            )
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
                if (e.dir) add(e.note.ifEmpty { "Thư mục" })
                else {
                    if (dur > 0) add(fmtTime(dur * 1000))
                    humanSize(e.size).takeIf { it.isNotEmpty() }?.let { add(it) }
                    if (resume > 0 && !isCur) add("xem dở ${fmtTime(resume)}")
                }
            }.joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, color = Pal.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Hình thư mục vẽ tay: tai trên, thân bo góc, màu nhấn phụ (tím) — rõ hơn dấu ▸ cũ. */
@Composable
internal fun FolderGlyph(modifier: Modifier) {
    val back = Pal.accent2.copy(alpha = 0.75f)
    val front = Pal.accent2
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val r = androidx.compose.ui.geometry.CornerRadius(h * 0.12f)
        // tai thư mục
        drawRoundRect(back, topLeft = androidx.compose.ui.geometry.Offset(0f, 0f),
            size = androidx.compose.ui.geometry.Size(w * 0.45f, h * 0.3f), cornerRadius = r)
        // thân sau
        drawRoundRect(back, topLeft = androidx.compose.ui.geometry.Offset(0f, h * 0.14f),
            size = androidx.compose.ui.geometry.Size(w, h * 0.86f), cornerRadius = r)
        // thân trước
        drawRoundRect(front, topLeft = androidx.compose.ui.geometry.Offset(0f, h * 0.3f),
            size = androidx.compose.ui.geometry.Size(w, h * 0.7f), cornerRadius = r)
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
                maxLines = 1, softWrap = false,
                modifier = Modifier
                    .clip(shape)
                    .background(if (on) Pal.surface2 else Color.Transparent)
                    .clickable { actions.sortBy(k) }
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
    }
}
