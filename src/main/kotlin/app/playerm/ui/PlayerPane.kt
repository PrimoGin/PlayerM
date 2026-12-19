package app.playerm.ui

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
                VideoCanvas(
                    player,
                    Modifier
                        .fillMaxSize()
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
                if (showOverlay || !app.playing) {
                    Box(Modifier.align(Alignment.TopStart).padding(12.dp)) { AiChip(app, overlay = true) }
                }

                // Thông báo nổi
                if (app.status.isNotEmpty()) {
                    Text(
                        app.status,
                        color = Pal.text,
                        fontSize = 13.sp,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                            .widthIn(max = 560.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Pal.surface2.copy(alpha = 0.92f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }

                // Chỗ dành cho phụ đề AI (đợt 2)
                SubtitleOverlay(app, Modifier.align(Alignment.BottomCenter).padding(bottom = if (overlayControls && showOverlay) 110.dp else 28.dp))

                if (overlayControls) {
                    if (showOverlay || !app.playing) {
                        Box(Modifier.align(Alignment.BottomCenter)) { Controls(app, player, actions, Pal.surface.copy(alpha = 0.88f)) }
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
private fun VideoCanvas(player: VideoPlayer, modifier: Modifier) {
    val img = player.frame
    Canvas(modifier) {
        if (img == null) return@Canvas
        val iw = img.width.toFloat()
        val ih = img.height.toFloat()
        if (iw <= 0f || ih <= 0f) return@Canvas
        val scale = minOf(size.width / iw, size.height / ih)
        val dw = (iw * scale).toInt()
        val dh = (ih * scale).toInt()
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
        if (app.aiOn) "Phụ đề AI · ${app.asrModel}" else "Phụ đề AI · tắt",
        color = if (app.aiOn) Pal.accent else Pal.muted,
        fontSize = 12.sp,
        modifier = Modifier
            .background(if (overlay) Pal.bg.copy(alpha = 0.85f) else Pal.bg, shape)
            .border(1.dp, Pal.line, shape)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

/** Phụ đề AI vẽ đè lên hình. Đợt 2 sẽ điền app.subLine1/subLine2. */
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
            Slider(
                value = if (app.dragging) app.dragFrac else if (len > 0) (app.time.toFloat() / len).coerceIn(0f, 1f) else 0f,
                onValueChange = { app.dragging = true; app.dragFrac = it },
                onValueChangeFinished = {
                    if (len > 0) {
                        val target = (app.dragFrac * len).toLong()
                        app.time = target
                        player.seekTo(target)
                    }
                    app.dragging = false
                },
                enabled = has && len > 0,
                colors = SliderDefaults.colors(
                    thumbColor = Pal.accent,
                    activeTrackColor = Pal.accent,
                    inactiveTrackColor = Pal.text.copy(alpha = 0.2f),
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            Text(fmtTime(len), color = Pal.muted, fontSize = 12.sp)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        ) {
            PmButton("−10 s", { actions.seek(-10_000) }, enabled = has)
            PmButton(if (app.playing) "❚❚ Dừng" else "▶ Phát", { actions.toggle() }, primary = true, enabled = has, modifier = Modifier.width(96.dp))
            PmButton("+10 s", { actions.seek(10_000) }, enabled = has)
            PmButton("${app.speed}x", { actions.nextSpeed() })
            Spacer(Modifier.width(4.dp))
            Text("Âm lượng", color = Pal.muted, fontSize = 12.sp)
            Slider(
                value = app.volume.toFloat(),
                onValueChange = { app.volume = it.toInt(); player.setVolume(app.volume) },
                onValueChangeFinished = { Settings.volume = app.volume },
                valueRange = 0f..200f,
                colors = SliderDefaults.colors(
                    thumbColor = Pal.accent2,
                    activeTrackColor = Pal.accent2,
                    inactiveTrackColor = Pal.text.copy(alpha = 0.2f),
                ),
                modifier = Modifier.width(120.dp),
            )
            Text("${app.volume}%", color = Pal.muted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
            Spacer(Modifier.weight(1f))
            PmButton("CC", { actions.cc() }, on = app.ccOn, enabled = has)
            AiButton(app, player, actions)
            PmButton("Thư viện", { actions.lib() }, on = app.libVisible && !app.fullscreen)
            PmButton(if (app.fullscreen) "Thoát toàn màn" else "Toàn màn hình", { actions.fs() })
        }
    }
}

/** Nút AI: ở cách vẽ trực tiếp mở menu nổi trên video; ở cách native mở hộp thoại (menu nổi sẽ bị video che). */
@Composable
private fun AiButton(app: AppState, player: VideoPlayer, actions: Actions) {
    var open by remember { mutableStateOf(false) }
    Box {
        PmButton("AI", { if (player.direct) open = true else app.dialog = Dlg.Models }, on = app.aiOn)
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(Pal.surface),
        ) {
            MenuText("Phụ đề AI (từ đợt 2)", muted = true)
            DropdownMenuItem(onClick = { open = false; actions.ai() }) { MenuText(if (app.aiOn) "Tắt phụ đề AI" else "Bật phụ đề AI") }
            DropdownMenuItem(onClick = { open = false; app.dialog = Dlg.Models }) { MenuText("Mô hình nhận giọng… (${app.asrModel})") }
            DropdownMenuItem(onClick = { open = false; app.dialog = Dlg.Gemini }) { MenuText("Khoá Gemini…") }
            MenuText("Phụ đề thường", muted = true)
            DropdownMenuItem(onClick = { open = false; actions.cc() }) { MenuText(if (app.ccOn) "Tắt phụ đề (CC)" else "Bật phụ đề (CC)") }
            DropdownMenuItem(onClick = { open = false; actions.subtitleFile() }) { MenuText("Nạp phụ đề từ file…") }
        }
    }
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
