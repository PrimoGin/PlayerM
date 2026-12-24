package app.playerm.ui

import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Text
import androidx.compose.material.darkColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Bảng màu bộ Kỳ lân của readerPM. */
object Pal {
    val bg = Color(0xFF15122B)
    val surface = Color(0xFF211D40)
    val surface2 = Color(0xFF2E2955)
    val text = Color(0xFFFFF4FA)
    val muted = Color(0x99FFF4FA)
    val accent = Color(0xFFE6468E)
    val accent2 = Color(0xFFB98AE0)
    val line = Color(0x1FFFF4FA)
    val ok = Color(0xFF7FD6A0)
}

val PlayerMColors = darkColors(
    background = Pal.bg,
    surface = Pal.surface,
    primary = Pal.accent,
    secondary = Pal.accent2,
    onBackground = Pal.text,
    onSurface = Pal.text,
    onPrimary = Pal.text,
    onSecondary = Pal.text,
)

@Composable
fun PmButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    on: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(6.dp)
    val bg = if (primary) Pal.accent else Pal.bg
    val border = when {
        primary -> Pal.accent
        on -> Pal.accent2
        else -> Pal.line
    }
    val fg = if (on && !primary) Pal.accent2 else Pal.text
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
fun PmField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    password: Boolean = false,
    onFocus: (Boolean) -> Unit = {},
) {
    val shape = RoundedCornerShape(6.dp)
    // ô bị gỡ khỏi màn hình lúc đang có con trỏ: báo mất tiêu điểm, không thì phím tắt tưởng vẫn đang gõ
    val had = remember { booleanArrayOf(false) }
    val report by rememberUpdatedState(onFocus)
    DisposableEffect(Unit) { onDispose { if (had[0]) report(false) } }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Pal.text, fontSize = 13.sp),
        cursorBrush = SolidColor(Pal.accent),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = modifier.onFocusChanged { had[0] = it.isFocused; onFocus(it.isFocused) },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Pal.bg, shape)
                    .border(1.dp, Pal.line, shape)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, color = Pal.muted, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                inner()
            }
        },
    )
}

/**
 * Đưa con trỏ vào ô chữ [req]. Xin một lần là chưa đủ: máy vẽ chậm thì ô chưa có mặt, lần xin đó mất luôn và phím không vào đâu cả
 * (HANDOFF mục 52). Xin lại tới khi [got] báo đã vào, nhiều nhất khoảng hai giây.
 */
suspend fun grabFocus(req: FocusRequester, first: Long, got: () -> Boolean) {
    delay(first)
    repeat(40) {
        if (got()) return
        runCatching { req.requestFocus() }
        delay(50)
    }
}

@Composable
fun LabeledField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    placeholder: String = "",
    /** Mở hộp là con trỏ vào sẵn ô này. */
    autoFocus: Boolean = false,
    /** Bấm Enter trong ô. */
    onEnter: (() -> Unit)? = null,
) {
    val req = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    if (autoFocus) LaunchedEffect(Unit) { grabFocus(req, 80) { focused } }
    Column(modifier.padding(bottom = 10.dp)) {
        Text(label, color = Pal.muted, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        PmField(
            value, onChange,
            Modifier.fillMaxWidth().focusRequester(req).onFocusChanged { focused = it.hasFocus }.onPreviewKeyEvent {
                if (onEnter != null && it.type == KeyEventType.KeyDown && it.key == Key.Enter) { onEnter(); true } else false
            },
            placeholder, password,
        )
    }
}

/** Thanh cuộn mảnh ở mép phải: nhìn là biết bên dưới còn nữa. Không hiện khi mọi thứ đã vừa khung. */
@Composable
fun androidx.compose.foundation.layout.BoxScope.PmScrollbar(state: androidx.compose.foundation.ScrollState) {
    if (state.maxValue in 1 until Int.MAX_VALUE) androidx.compose.foundation.VerticalScrollbar(
        androidx.compose.foundation.rememberScrollbarAdapter(state),
        Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp, horizontal = 2.dp),
        style = androidx.compose.foundation.ScrollbarStyle(
            minimalHeight = 32.dp, thickness = 6.dp, shape = RoundedCornerShape(3.dp), hoverDurationMillis = 200,
            unhoverColor = Pal.muted.copy(alpha = 0.35f), hoverColor = Pal.muted.copy(alpha = 0.8f),
        ),
    )
}

@Composable
fun HLine() {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Pal.line))
}
