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
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Slider
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.awt.SwingPanel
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

    Column(Modifier.fillMaxSize().background(MaterialTheme.colors.background)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (currentFile == null) {
                Text(
                    text = "Vào Tệp > Mở video… để bắt đầu",
                    color = MaterialTheme.colors.onBackground,
                    fontSize = 18.sp,
                )
            } else {
                SwingPanel(factory = { player.component }, modifier = Modifier.fillMaxSize())
            }
        }

        Text(
            text = currentFile?.let { File(it).name } ?: "",
            color = MaterialTheme.colors.onBackground,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            fontSize = 14.sp,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        ) {
            Text(formatTime(time), color = MaterialTheme.colors.onBackground)
            Slider(
                value = if (length > 0) time.toFloat() / length.toFloat() else 0f,
                onValueChange = { f ->
                    if (length > 0) {
                        val target = (f * length).toLong()
                        time = target
                        player.seekTo(target)
                    }
                },
                enabled = currentFile != null && length > 0,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Text(formatTime(length), color = MaterialTheme.colors.onBackground)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        ) {
            Button(onClick = { player.seekBy(-10_000) }, enabled = currentFile != null) { Text("−10 s") }
            Button(onClick = { player.togglePlay() }, enabled = currentFile != null) {
                Text(if (playing) "Dừng" else "Phát")
            }
            Button(onClick = { player.seekBy(10_000) }, enabled = currentFile != null) { Text("+10 s") }

            Spacer(Modifier.weight(1f))

            Text("Âm lượng", color = MaterialTheme.colors.onBackground)
            Slider(
                value = volume,
                onValueChange = { v ->
                    volume = v
                    player.setVolume(v.toInt())
                },
                valueRange = 0f..200f,
                modifier = Modifier.width(160.dp),
            )

            Button(onClick = {
                speedIndex = (speedIndex + 1) % SPEEDS.size
                player.setRate(SPEEDS[speedIndex])
            }) {
                Text("${SPEEDS[speedIndex]}x")
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
