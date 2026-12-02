package org.localvideofeed

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

internal enum class PlayerDrag { BRIGHTNESS, VOLUME, SEEK }

internal fun Modifier.playerGestures(
    key: Any,
    fullscreen: Boolean,
    clean: Boolean,
    locked: Boolean,
    scope: CoroutineScope,
    singleTap: (Float) -> Unit,
    doubleTap: (Float, Offset) -> Unit,
    hold: (Boolean) -> Unit,
    pinch: (Boolean) -> Unit,
    dragStart: (PlayerDrag) -> Unit,
    drag: (PlayerDrag, Float) -> Unit,
    dragEnd: (PlayerDrag) -> Unit,
    feedDrag: () -> Unit,
    interacting: (Boolean) -> Unit,
    dragCancel: (PlayerDrag) -> Unit = {}
): Modifier = pointerInput(key, fullscreen, clean, locked) {
    var tapJob: Job? = null
    var lastTap = 0L
    try {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var held = false
            var multi = false
            var pinched = false
            var moved = false
            var zoom = 1f
            var kind: PlayerDrag? = null
            var last = down.position
            try {
                while (true) {
                    val event = if (!held && !moved && !multi && !locked) {
                        val remaining = viewConfiguration.longPressTimeoutMillis - (android.os.SystemClock.uptimeMillis() - down.uptimeMillis)
                        if (remaining <= 0) null else withTimeoutOrNull(remaining) { awaitPointerEvent() }
                    } else awaitPointerEvent()
                    if (event == null) {
                        tapJob?.cancel(); held = true; interacting(true); hold(true)
                        continue
                    }
                    val pressed = event.changes.count { it.pressed }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                    last = change.position
                    if (pressed >= 2 && !locked) {
                        kind?.let { kind = null; dragCancel(it) }
                        if (held) { hold(false); held = false }
                        tapJob?.cancel(); multi = true; interacting(true)
                        zoom *= event.calculateZoom()
                        event.changes.forEach { it.consume() }
                        if (!pinched && (zoom > 1.16f || zoom < .86f)) { pinched = true; pinch(zoom > 1f) }
                    } else if (!multi && pressed > 0) {
                        val delta = change.position - down.position
                        if (!moved && delta.getDistance() > viewConfiguration.touchSlop) {
                            moved = true; tapJob?.cancel()
                            if (held) { hold(false); held = false }
                            if (fullscreen && !locked) {
                                kind = if (abs(delta.y) > abs(delta.x)) {
                                    if (down.position.x < size.width / 2) PlayerDrag.BRIGHTNESS else PlayerDrag.VOLUME
                                } else PlayerDrag.SEEK
                                interacting(true); dragStart(kind!!)
                            } else if (!locked) feedDrag()
                        }
                        if (held) change.consume()
                        kind?.let { type ->
                            change.consume()
                            drag(
                                type,
                                if (type == PlayerDrag.SEEK) delta.x / size.width.coerceAtLeast(1)
                                else -delta.y / size.height.coerceAtLeast(1)
                            )
                        }
                    }
                    if (pressed == 0) {
                        if (held) { hold(false); held = false }
                        kind?.let { kind = null; dragEnd(it) }
                        if (!moved && !multi && android.os.SystemClock.uptimeMillis() - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) {
                            val x = last.x / size.width.coerceAtLeast(1)
                            if (down.uptimeMillis - lastTap < viewConfiguration.doubleTapTimeoutMillis && lastTap > 0) {
                                tapJob?.cancel(); lastTap = 0; doubleTap(x, last)
                            } else {
                                lastTap = down.uptimeMillis
                                tapJob?.cancel()
                                tapJob = scope.launch {
                                    delay(viewConfiguration.doubleTapTimeoutMillis)
                                    singleTap(x)
                                }
                            }
                        }
                        break
                    }
                }
            } finally {
                if (held) hold(false)
                kind?.let { dragCancel(it) }
                interacting(false)
            }
        }
    } finally {
        tapJob?.cancel()
        hold(false)
        interacting(false)
    }
}
