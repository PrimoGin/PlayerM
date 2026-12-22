package app.playerm.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import app.playerm.AppState

/**
 * Lăn chuột ([onWheel]: 1 = lên, -1 = xuống) và bấm chuột phải ([onRight]) trên một nút hay thanh trượt (ý học từ uosc,
 * HANDOFF mục 40). Khung video nghe chuột trước mọi thứ nằm trên nó, nên lúc chuột ở đây thì [AppState.wheelOver] bật
 * để khung video không đổi âm lượng theo.
 */
fun Modifier.wheel(app: AppState, onWheel: (Int) -> Unit, onRight: (() -> Unit)? = null): Modifier = composed {
    val turn by rememberUpdatedState(onWheel)
    val right by rememberUpdatedState(onRight)
    DisposableEffect(Unit) { onDispose { app.wheelOver = false } }
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                when (ev.type) {
                    PointerEventType.Enter, PointerEventType.Move -> app.wheelOver = true
                    PointerEventType.Exit -> app.wheelOver = false
                    PointerEventType.Scroll -> {
                        val dy = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                        if (dy != 0f) turn(if (dy < 0) 1 else -1)
                        ev.changes.forEach { it.consume() }
                    }
                    PointerEventType.Press -> if (ev.buttons.isSecondaryPressed) {
                        right?.invoke()
                        ev.changes.forEach { it.consume() }
                    }
                    else -> {}
                }
            }
        }
    }
}
