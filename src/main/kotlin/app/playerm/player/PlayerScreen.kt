package app.playerm.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@Composable
fun PlayerScreen(player: VideoPlayer, currentFile: String?) {
    var time by remember { mutableStateOf(0L) }
    var length by remember { mutableStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(100f) }
    var speedIndex by remember { mutableStateOf(2) }

    LaunchedEffect(Unit) {
        while (true) {
            time = player.time()
            length = player.length()
            playing = player.isPlaying()
            delay(250)
        }
    }

    val colors = MaterialTheme.colors
    val hasFile = currentFile != null

    Column(Modifier.fillMaxSize().background(colors.background)) {
        // Thanh tiêu đề
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(
                text = "PlayerM",
                color = colors.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = currentFile?.let { File(it).name } ?: "Chưa mở video",
                color = colors.onSurface,
                fontSize = 14.sp,
                maxLines = 1,
            )
        }

        // Khung video (nền đen như trình phát thật)
        Box(
            Modifier.weight(1f).fillMaxWidth().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (!hasFile) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Vào Tệp > Mở video… để bắt đầu", color = colors.onBackground, fontSize = 18.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Space, ←/→ sẽ được thêm sau", color = colors.onBackground.copy(alpha = 0.5f), fontSize = 12.sp)
                }
            } else {
                SwingPanel(factory = { player.component }, modifier = Modifier.fillMaxSize())
            }
        }

        // Bảng điều khiển
        Column(
            Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatTime(time), color = colors.onSurface, fontSize = 13.sp)
                Slider(
                    value = if (length > 0) time.toFloat() / length.toFloat() else 0f,
                    onValueChange = { f ->
                        if (length > 0) {
                            val target = (f * length).toLong()
                            time = target
                            player.seekTo(target)
                        }
                    },
                    enabled = hasFile && length > 0,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.primary,
                        activeTrackColor = colors.primary,
                        inactiveTrackColor = colors.onSurface.copy(alpha = 0.2f),
                    ),
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                )
                Text(formatTime(length), color = colors.onSurface, fontSize = 13.sp)
            }

            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val secondary = ButtonDefaults.buttonColors(
                    backgroundColor = colors.background,
                    contentColor = colors.onSurface,
                )
                Button(onClick = { player.seekBy(-10_000) }, enabled = hasFile, colors = secondary) { Text("−10 s") }
                Button(
                    onClick = { player.togglePlay() },
                    enabled = hasFile,
                    colors = ButtonDefaults.buttonColors(backgroundColor = colors.primary, contentColor = colors.onPrimary),
                ) {
                    Text(if (playing) "Dừng" else "Phát", fontWeight = FontWeight.Bold)
                }
                Button(onClick = { player.seekBy(10_000) }, enabled = hasFile, colors = secondary) { Text("+10 s") }

                Spacer(Modifier.weight(1f))

                Text("Âm lượng", color = colors.onSurface, fontSize = 13.sp)
                Slider(
                    value = volume,
                    onValueChange = { v ->
                        volume = v
                        player.setVolume(v.toInt())
                    },
                    valueRange = 0f..200f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.secondary,
                        activeTrackColor = colors.secondary,
                        inactiveTrackColor = colors.onSurface.copy(alpha = 0.2f),
                    ),
                    modifier = Modifier.width(140.dp),
                )

                Button(
                    onClick = {
                        speedIndex = (speedIndex + 1) % SPEEDS.size
                        player.setRate(SPEEDS[speedIndex])
                    },
                    colors = secondary,
                ) {
                    Text("${SPEEDS[speedIndex]}x")
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
