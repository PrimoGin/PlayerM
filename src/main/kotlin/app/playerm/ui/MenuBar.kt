package app.playerm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Một mục menu; sep = true là đường kẻ ngăn. */
class MenuEntry(val text: String = "", val hint: String = "", val sep: Boolean = false, val action: () -> Unit = {})

/** Thanh menu tối vẽ bằng Compose (dùng khi PlayerM tự vẽ video, vì menu không còn bị video che). */
@Composable
fun DarkMenuBar(menus: List<Pair<String, List<MenuEntry>>>) {
    Row(
        Modifier.fillMaxWidth().background(Pal.surface).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((title, items) in menus) {
            var open by remember { mutableStateOf(false) }
            Box {
                Text(
                    title,
                    color = Pal.text,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (open) Pal.surface2 else Color.Transparent)
                        .clickable { open = true }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
                DropdownMenu(
                    expanded = open,
                    onDismissRequest = { open = false },
                    modifier = Modifier.background(Pal.surface).widthIn(min = 260.dp),
                ) {
                    for (it in items) {
                        if (it.sep) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(Pal.line))
                        } else {
                            DropdownMenuItem(onClick = { open = false; it.action() }) {
                                Text(it.text, color = Pal.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                if (it.hint.isNotEmpty()) {
                                    Spacer(Modifier.width(24.dp))
                                    Text(it.hint, color = Pal.muted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
