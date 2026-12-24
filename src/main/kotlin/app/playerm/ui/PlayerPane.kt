package app.playerm.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import app.playerm.data.Thumbs
import app.playerm.data.Entry
import app.playerm.SubStyle
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.Actions
import app.playerm.AppState
import app.playerm.Chapters
import app.playerm.data.Settings
import app.playerm.data.fmtTime
import app.playerm.player.VideoPlayer
import kotlinx.coroutines.delay

/** Con trỏ trong suốt, dùng để ẩn chuột khi xem toàn màn hình. */
private val BlankPointer: PointerIcon by lazy {
    PointerIcon(
        java.awt.Toolkit.getDefaultToolkit().createCustomCursor(
            java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB),
            java.awt.Point(0, 0),
            "blank",
        ),
    )
}

@Composable
fun PlayerPane(app: AppState, player: VideoPlayer, actions: Actions, modifier: Modifier = Modifier) {
    LaunchedEffect(app.status) {
        if (app.status.isNotEmpty()) {
            delay(5000)
            app.status = ""
        }
    }
    // Hiện điều khiển khi rê chuột; tự ẩn sau 3 giây khi đang phát (chỉ ở toàn màn hình).
    // Chuột đang ở trên thanh điều khiển hay bảng AI đang mở thì không ẩn.
    var showOverlay by remember { mutableStateOf(true) }
    val barSrc = remember { MutableInteractionSource() }
    val onBar by barSrc.collectIsHoveredAsState()
    LaunchedEffect(app.lastMove, app.playing, onBar, app.aiPanel) {
        showOverlay = true
        if (app.playing && !onBar && !app.aiPanel) {
            delay(3000)
            showOverlay = false
        }
    }
    val direct = player.direct
    val overlayControls = direct && app.fullscreen
    val focus = LocalFocusManager.current

    Column(modifier.fillMaxHeight().background(Pal.bg)) {
        if (!direct) NativeTopBar(app)

        val hideCursor = overlayControls && !showOverlay && app.playing
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
                .pointerHoverIcon(if (hideCursor) BlankPointer else PointerIcon.Default)
                .pointerInput(Unit) {
                    // Nghe mọi lần rê/nhấn chuột trước các phần tử con, để lớp phủ luôn hiện lại.
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            if (ev.type == PointerEventType.Move || ev.type == PointerEventType.Press || ev.type == PointerEventType.Scroll) {
                                app.lastMove = System.currentTimeMillis()
                            }
                            // bấm vào khung video: thôi gõ ở ô tìm / ô link để phím tắt dùng được ngay
                            if (ev.type == PointerEventType.Press && (app.typing || app.typingCue)) focus.clearFocus()
                            // cuộn chuột trên hình: lên = to hơn, xuống = nhỏ hơn (mỗi nấc 5%)
                            if (ev.type == PointerEventType.Scroll && app.current != null && !app.wheelOver) {
                                val dy = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (dy != 0f) {
                                    actions.volume(if (dy < 0) 5 else -5)
                                    ev.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                },
        ) {
            if (direct) {
                val menu = LocalMenu.current
                var videoOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                VideoCanvas(
                    player,
                    app.aspect,
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned {
                            videoOrigin = it.boundsInWindow().topLeft
                            menu?.rightClickArea = it.boundsInWindow()
                        }
                        .pointerInput(Unit) {
                            // Chuột phải lên video: mở menu kiểu PotPlayer tại con trỏ (Lucian #038).
                            awaitPointerEventScope {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    if (ev.type == PointerEventType.Press && ev.buttons.isSecondaryPressed) {
                                        val p = ev.changes.first().position + videoOrigin
                                        menu?.show(IntOffset(p.x.toInt(), p.y.toInt()))
                                        ev.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { app.lastMove = System.currentTimeMillis() },
                                onDoubleTap = { actions.fs() },
                            )
                        },
                )

                // Video chưa mở
                if (app.current == null) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("▶", color = Pal.text.copy(alpha = 0.8f), fontSize = 44.sp)
                        Text(
                            "Chọn video trong thư viện, hoặc Tệp > Mở video… (Ctrl+O)",
                            color = Pal.muted,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // Chip phụ đề AI, góc trên trái
                FadeDown(showOverlay || !app.playing, Modifier.align(Alignment.TopStart).padding(12.dp)) {
                    AiChip(app, overlay = true)
                }

                // Thông báo trên video (Lucian #459 Dynamic Island)
                IslandOverlay(app, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))

                // Phụ đề AI: gốc trên (trắng), dịch dưới (tím), hoặc theo cách hiện đã chọn
                SubtitleOverlay(app, overlayControls && showOverlay, Modifier)

                SkipButton(app, actions, showOverlay || !app.playing, overlayControls && showOverlay, Modifier.align(Alignment.BottomEnd))

                if (overlayControls) {
                    SlideUp(showOverlay || !app.playing, Modifier.align(Alignment.BottomCenter)) {
                        Box(Modifier.hoverable(barSrc)) { Controls(app, player, actions, Pal.surface.copy(alpha = 0.88f)) }
                    }
                }
            } else {
                val comp = player.component
                if (comp != null) {
                    // cách vẽ native: cuộn chuột trên hình VLC cũng đổi âm lượng
                    DisposableEffect(comp) {
                        val l = java.awt.event.MouseWheelListener { e ->
                            if (app.current != null) actions.volume(if (e.wheelRotation < 0) 5 else -5)
                        }
                        comp.videoSurfaceComponent().addMouseWheelListener(l)
                        onDispose { comp.videoSurfaceComponent().removeMouseWheelListener(l) }
                    }
                    SwingPanel(background = Color.Black, factory = { comp }, modifier = Modifier.fillMaxSize())
                }
            }
        }

        if (!overlayControls) Controls(app, player, actions, Pal.surface)
    }
}

/** Nút Bỏ qua mở đầu / kết thúc (phim có chương mang tên đó): hiện 12 giây đầu của đoạn, sau đó chỉ hiện khi rê chuột. */
@Composable
private fun SkipButton(app: AppState, actions: Actions, awake: Boolean, controlsShown: Boolean, modifier: Modifier) {
    val s = app.skip
    val last = remember { arrayOfNulls<String>(1) }
    if (s != null) last[0] = s.label
    AnimatedVisibility(
        visible = s != null && (awake || app.time - s.since < 12_000),
        modifier = modifier.padding(end = 24.dp, bottom = if (controlsShown) 116.dp else 28.dp),
        enter = fadeIn(tween(260)), exit = fadeOut(tween(240)),
    ) {
        val shape = RoundedCornerShape(8.dp)
        Text(
            (last[0] ?: "") + "  »", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(shape).background(Pal.surface.copy(alpha = 0.92f)).border(1.dp, Pal.accent2, shape)
                .clickable { actions.skipNow() }.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

/** Vẽ khung hình VLC trả về, giữ đúng tỉ lệ (viền đen hai bên nếu cần). */
@Composable
private fun VideoCanvas(player: VideoPlayer, aspect: String, modifier: Modifier) {
    val img = player.frame
    Canvas(modifier) {
        if (img == null) return@Canvas
        val iw = img.width.toFloat()
        val ih = img.height.toFloat()
        if (iw <= 0f || ih <= 0f) return@Canvas
        // Tỉ lệ hiển thị: theo video, theo lựa chọn, hoặc kéo giãn vừa khung.
        val ratio = when (aspect) {
            "16:9" -> 16f / 9f
            "4:3" -> 4f / 3f
            "21:9" -> 21f / 9f
            "fill" -> size.width / size.height
            else -> iw / ih
        }
        val dw: Int
        val dh: Int
        if (size.width / size.height > ratio) {
            dh = size.height.toInt()
            dw = (size.height * ratio).toInt()
        } else {
            dw = size.width.toInt()
            dh = (size.width / ratio).toInt()
        }
        synchronized(player.frameLock) {
            drawImage(
                img,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset(((size.width - dw) / 2).toInt(), ((size.height - dh) / 2).toInt()),
                dstSize = IntSize(dw, dh),
                filterQuality = FilterQuality.Medium,
            )
        }
    }
}

@Composable
private fun AiChip(app: AppState, overlay: Boolean) {
    val shape = RoundedCornerShape(99.dp)
    Text(
        if (app.aiOn) "Phụ đề AI · ${app.ai.chipText()}" else "Phụ đề AI · tắt",
        color = if (app.aiOn) Pal.accent else Pal.muted,
        fontSize = 12.sp,
        modifier = Modifier
            .background(if (overlay) Pal.bg.copy(alpha = 0.85f) else Pal.bg, shape)
            .border(1.dp, Pal.line, shape)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

/** Phụ đề AI vẽ đè lên hình (AiSubs điền app.subLine1/subLine2), theo kiểu chữ Sơn chọn (SubStyle). */
@Composable
private fun SubtitleOverlay(app: AppState, controlsShown: Boolean, modifier: Modifier) {
    if (!app.aiOn || (app.subLine1.isEmpty() && app.subLine2.isEmpty())) return
    BoxWithConstraints(modifier.fillMaxSize()) {
        val st = app.subStyle
        // cỡ gốc 22 / 16 cho khung cao khoảng 600 dp; khung lớn (toàn màn hình) thì chữ lớn theo
        val k = st.scale / 100f * (maxHeight.value / 600f).coerceIn(0.7f, 2.2f)
        val low = maxOf(maxHeight * (st.bottom / 100f), if (controlsShown) 110.dp else 0.dp)
        Column(
            Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = low),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { SubLines(app.subLine1, app.subLine2, st, k) }
    }
}

/** Hai dòng phụ đề theo kiểu [st], cỡ nhân [k]; dùng cho hình và cho ô xem thử trong hộp Kiểu chữ. */
@Composable
internal fun SubLines(line1: String, line2: String, st: SubStyle, k: Float) {
    val bg = Color.Black.copy(alpha = st.back / 100f)
    val edge = Shadow(Color.Black, Offset(0f, 1.5f), 5f)
    if (line1.isNotEmpty()) Text(
        line1, fontSize = (22 * k).sp, lineHeight = (28 * k).sp, textAlign = TextAlign.Center,
        style = TextStyle(color = SubStyle.color(st.color1), shadow = edge),
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 12.dp, vertical = 4.dp),
    )
    if (line2.isNotEmpty()) Text(
        line2, fontSize = (16 * k).sp, lineHeight = (21 * k).sp, textAlign = TextAlign.Center,
        style = TextStyle(color = SubStyle.color(st.color2), shadow = edge),
        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

/** Thanh trên của cách vẽ native: tên phim, chip AI, thông báo (vì không vẽ đè lên video được). */
@Composable
private fun NativeTopBar(app: AppState) {
    Row(
        Modifier.fillMaxWidth().background(Pal.surface).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cur = app.current
        Text(
            cur?.name ?: "Chọn video trong thư viện, hoặc Tệp > Mở video… (Ctrl+O)",
            color = if (cur == null) Pal.muted else Pal.text,
            fontSize = 13.sp,
            fontWeight = if (cur == null) FontWeight.Normal else FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        AiChip(app, overlay = false)
    }
    if (app.status.isNotEmpty()) {
        Text(
            app.status,
            color = Pal.text,
            fontSize = 12.sp,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth().background(Pal.surface2).padding(horizontal = 14.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun Controls(app: AppState, player: VideoPlayer, actions: Actions, bg: Color) {
    val has = app.current != null
    Column(Modifier.fillMaxWidth().background(bg).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val len = app.length
            val shown = if (app.dragging) (app.dragFrac * len).toLong() else app.time
            val peek: @Composable (Float) -> Unit = { f -> app.current?.let { SeekPreview(app, it, (f * len).toLong(), len) } }
            Text(fmtTime(shown), color = Pal.muted, fontSize = 12.sp)
            BubbleSlider(
                value = if (len > 0) (app.time.toFloat() / len).coerceIn(0f, 1f) else 0f,
                enabled = has && len > 0,
                label = { f ->
                    val at = (f * len).toLong()
                    val c = Chapters.at(app.chapters, at)
                    fmtTime(at) + if (c != null) " · " + c.name.take(40) else ""
                },
                marks = if (len > 0) app.chapters.map { it.start.toFloat() / len } else emptyList(),
                span = if (len > 0 && app.abA >= 0) (app.abA.toFloat() / len) to (if (app.abB >= 0) app.abB.toFloat() / len else -1f) else null,
                onChange = { app.dragging = true; app.dragFrac = it },
                onFinish = { f ->
                    if (len > 0) {
                        val target = (f * len).toLong()
                        app.time = target
                        player.seekTo(target)
                    }
                    app.dragging = false
                },
                // lăn chuột trên thanh tua: lên = tới 5 giây, xuống = lùi 5 giây
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp).wheel(app, { actions.seek(it * 5_000L) }),
                preview = if (player.direct && len > 0 && Thumbs.canPreview(app.current)) peek else null,
            )
            Text(fmtTime(len), color = Pal.muted, fontSize = 12.sp)
        }

        // chật (có danh sách hai bên, màn hình nhỏ) thì rút gọn nút, không để nút cuối bị cắt mất
        BoxWithConstraints {
        val tight = maxWidth < 900.dp
        val narrow = maxWidth < 960.dp // chữ "Toàn màn hình" bị cắt ở khoảng 900–960
        val tiny = maxWidth < 700.dp
        val snug = maxWidth < 520.dp
        val mini = maxWidth < 460.dp // cửa sổ nhỏ mà mở cả hai danh sách: chỉ còn các nút bấm
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (mini) 4.dp else 8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        ) {
            if (!tiny) PmButton("−10 s", { actions.seek(-10_000) }, enabled = has, modifier = Modifier.tip("Tua lùi 10 giây"))
            PmButton(if (mini) (if (app.playing) "❚❚" else "▶") else if (app.playing) "❚❚ Dừng" else "▶ Phát", { actions.toggle() }, primary = true, enabled = has, modifier = Modifier.width(if (mini) 46.dp else 96.dp).tip(if (app.playing) "Tạm dừng" else "Phát", "Space"))
            if (!tiny) PmButton("+10 s", { actions.seek(10_000) }, enabled = has, modifier = Modifier.tip("Tua tới 10 giây"))
            if (!snug) PmButton("${app.speed}x", { actions.nextSpeed() }, modifier = Modifier.tip("Đổi tốc độ · lăn chuột: nhanh / chậm · chuột phải: về 1x").wheel(app, { actions.speedStep(it) }, { actions.speedStep(0) }))
            if (!mini) Spacer(Modifier.width(4.dp))
            if (!tight) Text("Âm lượng", color = Pal.muted, fontSize = 12.sp)
            if (!mini) BubbleSlider(
                value = app.volume / 200f,
                enabled = true,
                label = { f -> "${(f * 200).toInt()}%" },
                onChange = { f -> app.volume = (f * 200).toInt(); player.setVolume(app.volume) },
                onFinish = { f -> app.volume = (f * 200).toInt(); player.setVolume(app.volume); Settings.volume = app.volume },
                modifier = Modifier.width(if (tiny) 80.dp else 120.dp)
                    .wheel(app, { actions.volume(it * 5) }, { actions.volume(100 - app.volume) }),
                color = Pal.accent2,
                hoverBubble = false,
            )
            if (!tiny) Text("${app.volume}%", color = Pal.muted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
            Spacer(Modifier.weight(1f))
            // vẽ native không đặt nút lên hình được: nút Bỏ qua nằm ở đây
            if (!player.direct) app.skip?.let { PmButton(if (tight) "Bỏ qua" else it.label, { actions.skipNow() }, on = true, modifier = Modifier.tip(it.label, "S")) }
            PmButton("CC", { actions.cc() }, on = app.ccOn, enabled = has, modifier = Modifier.tip("Bật / tắt phụ đề", "Alt+H"))
            AiButton(app, player, actions)
            PmButton("Câu", { actions.cueList() }, on = app.cueList && !app.fullscreen, enabled = has, modifier = Modifier.tip("Danh sách câu phụ đề AI", "Alt+E"))
            PmButton(if (tight) "☰" else "Thư viện", { actions.lib() }, on = app.libVisible && !app.fullscreen, modifier = Modifier.tip("Hiện / ẩn danh sách", "Tab"))
            PmButton(if (narrow) "⛶" else if (app.fullscreen) "Thoát toàn màn" else "Toàn màn hình", { actions.fs() }, modifier = Modifier.tip("Toàn màn hình", "Enter"))
        }
        }
    }
}

/** Ảnh xem trước tại [ms] khi rê / kéo trên thanh tua: chờ chuột dừng một nhịp rồi mới lấy; giữ ảnh cũ tới khi có ảnh mới. */
@Composable
private fun SeekPreview(app: AppState, e: Entry, ms: Long, len: Long) {
    val slot = Thumbs.previewSlot(ms, len)
    var img by remember(e.key) { mutableStateOf(Thumbs.previewCached(e, slot)) }
    LaunchedEffect(e.key, slot) {
        val had = Thumbs.previewCached(e, slot)
        if (had != null) { img = had; return@LaunchedEffect }
        delay(120)
        runCatching { Thumbs.preview(e, slot) { app.source(e.src).playUrl(e) } }.getOrNull()?.let { img = it }
    }
    val pic = img ?: return
    Image(
        pic, null,
        Modifier.width(192.dp).height((192f * pic.height / pic.width.coerceAtLeast(1)).coerceIn(60f, 200f).dp)
            .clip(RoundedCornerShape(8.dp)).background(Color.Black).border(1.dp, Pal.line, RoundedCornerShape(8.dp)),
        contentScale = ContentScale.Fit,
    )
}

/** Nút AI: ở cách vẽ trực tiếp mở menu nở (Lucian #475) phía trên nút; ở cách native mở hộp thoại (menu nổi sẽ bị video che). */
@Composable
private fun AiButton(app: AppState, player: VideoPlayer, actions: Actions) {
    val lift = with(LocalDensity.current) { 40.dp.roundToPx() }
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    var room by remember { mutableStateOf(620.dp) }
    val density = LocalDensity.current
    // nút biến mất (vào / ra toàn màn hình) thì bảng đóng theo, không để trạng thái "đang mở" mà không thấy gì
    DisposableEffect(Unit) { onDispose { app.aiPanel = false } }
    Box(
        Modifier.hoverable(src).onGloballyPositioned {
            // bảng nằm trên nút: cao tối đa bằng khoảng trống từ mép trên cửa sổ tới nút
            room = with(density) { it.boundsInWindow().top.toDp() - 48.dp }.coerceIn(200.dp, 620.dp)
        },
    ) {
        PmButton("AI", { if (player.direct) app.aiPanel = !app.aiPanel else app.dialog = Dlg.AiPanel }, on = app.aiOn || app.aiPanel, modifier = if (app.aiPanel) Modifier else Modifier.tip("Phụ đề AI", "Alt+I"))
        // Không giữ chuột và bàn phím của cả cửa sổ: trước đây mở bảng rồi bấm chỗ khác thì cú bấm bị nuốt (HANDOFF mục 45)
        MorphPopover(
            open = app.aiPanel,
            onDismiss = { if (!hovered) app.aiPanel = false }, // bấm chính nút AI thì để nút tự đóng
            alignment = Alignment.BottomEnd,
            offset = IntOffset(10, -lift),
            origin = TransformOrigin(1f, 1f),
            focusable = false,
        ) {
            AiPanel(app, actions, room) { app.aiPanel = false }
        }
    }
}

/** Hiện/ẩn có trượt lên từ dưới (thanh điều khiển ở toàn màn hình). */
@Composable
private fun SlideUp(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(tween(380, easing = UxEase)) { it } + fadeIn(tween(260)),
        exit = slideOutVertically(tween(320, easing = UxEase)) { it } + fadeOut(tween(240)),
    ) { content() }
}

/** Hiện/ẩn có trượt nhẹ xuống và mờ dần (chip AI). */
@Composable
private fun FadeDown(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(tween(380, easing = UxEase)) { -it / 2 } + fadeIn(tween(260)),
        exit = slideOutVertically(tween(320, easing = UxEase)) { -it / 2 } + fadeOut(tween(240)),
    ) { content() }
}

@Composable
private fun MenuText(text: String, muted: Boolean = false) {
    Text(
        text,
        color = if (muted) Pal.muted else Pal.text,
        fontSize = if (muted) 11.sp else 13.sp,
        modifier = if (muted) Modifier.padding(horizontal = 16.dp, vertical = 6.dp) else Modifier,
    )
}
