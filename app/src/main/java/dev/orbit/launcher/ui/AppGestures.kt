package dev.orbit.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange

/**
 * Tap → [onTap]. Long-press → [onLongPress] (lift the icon, vibrate), then:
 *  - release without moving → [onMenu]
 *  - move → [onDragStart] / [onDrag] / [onDragEnd] with positions local to this element.
 *
 * One gesture handler on purpose: opening the menu *during* the long-press (a popup window)
 * would steal the touch stream and make dragging impossible.
 */
fun Modifier.appIconGestures(
    key: Any?,
    interactionSource: MutableInteractionSource?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onMenu: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onCancel: () -> Unit,
): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        // Claim the press, so the home screen behind the icon doesn't also treat it as a tap or
        // long press on empty space (which opened its menu on top of the app's). Swipes and list
        // scrolling still work: they look at movement, not at who claimed the press.
        down.consume()
        val press = PressInteraction.Press(down.position)
        interactionSource?.tryEmit(press)

        // Phase 1: tap, scroll (a parent takes the gesture), or long-press?
        var tapped = false
        val heldLong = try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                val up = waitForUpOrCancellation()
                if (up != null) {
                    up.consume()
                    tapped = true
                }
                false
            }
        } catch (e: PointerEventTimeoutCancellationException) {
            true
        }
        if (!heldLong) {
            interactionSource?.tryEmit(if (tapped) PressInteraction.Release(press) else PressInteraction.Cancel(press))
            if (tapped) onTap()
            return@awaitEachGesture
        }

        // Phase 2: held long enough. Own the gesture from here on.
        interactionSource?.tryEmit(PressInteraction.Cancel(press))
        onLongPress()
        val pointer = down.id
        var dragging = false
        var travelled = Offset.Zero
        var finished = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == pointer } ?: break
                if (change.changedToUp() || !change.pressed) {
                    change.consume()
                    finished = true
                    break
                }
                if (!dragging) {
                    travelled += change.positionChange()
                    if (travelled.getDistance() > viewConfiguration.touchSlop) {
                        dragging = true
                        onDragStart(change.position)
                    }
                } else {
                    onDrag(change.position)
                }
                change.consume()
            }
        } finally {
            when {
                finished && dragging -> onDragEnd()
                finished -> onMenu()
                else -> onCancel()
            }
        }
    }
}
