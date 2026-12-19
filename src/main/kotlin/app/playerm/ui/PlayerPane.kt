package app.playerm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.playerm.Actions
import app.playerm.AppState
import app.playerm.data.Settings
import app.playerm.data.fmtTime
import app.playerm.player.VideoPlayer
import kotlinx.coroutines.delay

@Composable
fun PlayerPane(app: AppState, player: VideoPlayer, actions: Actions, modifier: Modifier = Modifier) {
    LaunchedEffect(app.status) {
        if (app.status.isNotEmpty()) {
            delay(6000)
            app.status = ""
        }
    }

    Column(modifier.fillMaxHeight().background(Pal.bg)) {
        // Thanh thông tin: tên phim + chip phụ đề AI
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
            val chipShape = RoundedCornerShape(99.dp)
            Text(
                if (app.aiOn) "Phụ đề AI · ${app.asrModel}" else "Phụ đề AI · tắt",
                color = if (app.aiOn) Pal.accent else Pal.muted,
                fontSize = 12.sp,
                modifier = Modifier.background(Pal.bg, chipShape).border(1.dp, Pal.line, chipShape).padding(horizontal = 10.dp, vertical = 3.dp),
            )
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

        // Khung video: luôn có sẵn để VLC vẽ vào (thành phần native, không thể vẽ đè giao diện lên)
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
            SwingPanel(background = Color.Black, factory = { player.component }, modifier = Modifier.fillMaxSize())
        }

        Controls(app, player, actions)
    }
}

@Composable
private fun Controls(app: AppState, player: VideoPlayer, actions: Actions) {
    val has = app.current != null
    Column(Modifier.fillMaxWidth().background(Pal.surface).padding(horizontal = 14.dp, vertical = 6.dp)) {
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
            PmButton("AI", { app.dialog = Dlg.Models }, on = app.aiOn)
            PmButton("Thư viện", { actions.lib() }, on = app.libVisible && !app.fullscreen)
            PmButton(if (app.fullscreen) "Thoát toàn màn" else "Toàn màn hình", { actions.fs() })
        }
    }
}
