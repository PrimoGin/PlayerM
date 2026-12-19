package app.playerm.ui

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
import androidx.compose.foundation.gestures.detectTapGestures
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
    var showOverlay by remember { mutableStateOf(true) }
    LaunchedEffect(app.lastMove, app.playing) {
        showOverlay = true
        if (app.playing) {
            delay(3000)
            showOverlay = false
        }
    }
    val direct = player.direct
    val overlayControls = direct && app.fullscreen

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
                        .onGloballyPositioned { videoOrigin = it.boundsInWindow().topLeft }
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
                SubtitleOverlay(app, Modifier.align(Alignment.BottomCenter).padding(bottom = if (overlayControls && showOverlay) 110.dp else 28.dp))

                if (overlayControls) {
                    SlideUp(showOverlay || !app.playing, Modifier.align(Alignment.BottomCenter)) {
                        Controls(app, player, actions, Pal.surface.copy(alpha = 0.88f))
                    }
                }
            } else {
                val comp = player.component
                if (comp != null) SwingPanel(background = Color.Black, factory = { comp }, modifier = Modifier.fillMaxSize())
            }
        }

        if (!overlayControls) Controls(app, player, actions, Pal.surface)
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

/** Phụ đề AI vẽ đè lên hình (AiSubs điền app.subLine1/subLine2). */
@Composable
private fun SubtitleOverlay(app: AppState, modifier: Modifier) {
    if (!app.aiOn || (app.subLine1.isEmpty() && app.subLine2.isEmpty())) return
    Column(modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (app.subLine1.isNotEmpty()) Text(
            app.subLine1,
            color = Pal.text,
            fontSize = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 4.dp),
        )
        if (app.subLine2.isNotEmpty()) Text(
            app.subLine2,
            color = Pal.accent2,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 2.dp),
        )
    }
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
            Text(fmtTime(shown), color = Pal.muted, fontSize = 12.sp)
            BubbleSlider(
                value = if (len > 0) (app.time.toFloat() / len).coerceIn(0f, 1f) else 0f,
                enabled = has && len > 0,
                label = { f -> fmtTime((f * len).toLong()) },
                onChange = { app.dragging = true; app.dragFrac = it },
                onFinish = { f ->
                    if (len > 0) {
                        val target = (f * len).toLong()
                        app.time = target
                        player.seekTo(target)
                    }
                    app.dragging = false
                },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            Text(fmtTime(len), color = Pal.muted, fontSize = 12.sp)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        ) {
            PmButton("−10 s", { actions.seek(-10_000) }, enabled = has, modifier = Modifier.tip("Tua lùi 10 giây", "←"))
            PmButton(if (app.playing) "❚❚ Dừng" else "▶ Phát", { actions.toggle() }, primary = true, enabled = has, modifier = Modifier.width(96.dp).tip(if (app.playing) "Tạm dừng" else "Phát", "Space"))
            PmButton("+10 s", { actions.seek(10_000) }, enabled = has, modifier = Modifier.tip("Tua tới 10 giây", "→"))
            PmButton("${app.speed}x", { actions.nextSpeed() }, modifier = Modifier.tip("Đổi tốc độ phát"))
            Spacer(Modifier.width(4.dp))
            Text("Âm lượng", color = Pal.muted, fontSize = 12.sp)
            BubbleSlider(
                value = app.volume / 200f,
                enabled = true,
                label = { f -> "${(f * 200).toInt()}%" },
                onChange = { f -> app.volume = (f * 200).toInt(); player.setVolume(app.volume) },
                onFinish = { f -> app.volume = (f * 200).toInt(); player.setVolume(app.volume); Settings.volume = app.volume },
                modifier = Modifier.width(120.dp),
                color = Pal.accent2,
                hoverBubble = false,
            )
            Text("${app.volume}%", color = Pal.muted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
            Spacer(Modifier.weight(1f))
            PmButton("CC", { actions.cc() }, on = app.ccOn, enabled = has, modifier = Modifier.tip("Bật / tắt phụ đề"))
            AiButton(app, player, actions)
            PmButton("Thư viện", { actions.lib() }, on = app.libVisible && !app.fullscreen, modifier = Modifier.tip("Hiện / ẩn danh sách", "Tab"))
            PmButton(if (app.fullscreen) "Thoát toàn màn" else "Toàn màn hình", { actions.fs() }, modifier = Modifier.tip("Toàn màn hình", "F"))
        }
    }
}

/** Nút AI: ở cách vẽ trực tiếp mở menu nở (Lucian #475) phía trên nút; ở cách native mở hộp thoại (menu nổi sẽ bị video che). */
@Composable
private fun AiButton(app: AppState, player: VideoPlayer, actions: Actions) {
    var open by remember { mutableStateOf(false) }
    val lift = with(LocalDensity.current) { 40.dp.roundToPx() }
    Box {
        PmButton("AI", { if (player.direct) open = !open else app.dialog = Dlg.Models }, on = app.aiOn || open, modifier = Modifier.tip("Phụ đề AI", "A"))
        MorphPopover(
            open = open,
            onDismiss = { open = false },
            alignment = Alignment.BottomEnd,
            offset = IntOffset(10, -lift),
            origin = TransformOrigin(1f, 1f),
        ) {
            val ai = app.ai
            MorphLabel("Phụ đề AI")
            MorphItem(0, if (app.aiOn) "Tắt phụ đề AI" else "Bật phụ đề AI", "A") { open = false; actions.ai() }
            MorphItem(1, "Nghe tiếng phim", if (ai.mode == "hear") "●" else "") {
                open = false; ai.mode = "hear"; ai.changed(); if (!app.aiOn) ai.on()
            }
            MorphItem(2, "Dịch phụ đề có sẵn…", if (ai.mode == "subs") "●" else "") { open = false; app.dialog = Dlg.AiSubPick }
            if (app.current?.src == "pk") MorphItem(3, "Phụ đề AI của PikPak", if (ai.mode == "pikpak") "●" else "") {
                open = false; ai.mode = "pikpak"; ai.changed(); if (!app.aiOn) ai.on()
            }
            MorphItem(4, "Dịch sang", when (ai.target) { "vi" -> "Tiếng Việt"; "en" -> "Tiếng Anh"; else -> "Không dịch" }) {
                ai.target = when (ai.target) { "vi" -> "en"; "en" -> ""; else -> "vi" }
                ai.changed()
            }
            MorphItem(5, "Cách hiện", ai.showLabel()) {
                ai.show = when (ai.show) { "both" -> "trTop"; "trTop" -> "tr"; "tr" -> "orig"; else -> "both" }
                ai.changed(restart = false)
            }
            MorphItem(6, "Dừng chờ phụ đề khi tua", if (ai.waitOnSeek) "Bật" else "Tắt") {
                ai.waitOnSeek = !ai.waitOnSeek
                ai.changed(restart = false)
            }
            MorphItem(7, "Mô hình và máy chủ AI…") { open = false; app.dialog = Dlg.Models }
            MorphItem(8, "Khoá Gemini…") { open = false; app.dialog = Dlg.Gemini }
            MorphSeparator()
            MorphLabel("Phụ đề thường")
            MorphItem(9, if (app.ccOn) "Tắt phụ đề (CC)" else "Bật phụ đề (CC)") { open = false; actions.cc() }
            MorphItem(10, "Nạp phụ đề từ file…") { open = false; actions.subtitleFile() }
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
