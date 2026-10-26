package org.localvideofeed

import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import android.view.View
import androidx.compose.runtime.*

@Stable internal class PlayerChrome {
    var fullscreen by mutableStateOf(false)
    var clean by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var interacting by mutableStateOf(false)
    fun reset() { fullscreen = false; clean = false; locked = false; interacting = false }
}

/** A hold is temporary: release/cancel must restore the user's selected speed. */
internal class HoldSpeed {
    private var previous: Float? = null
    fun begin(rate: Float): Float { if (previous == null) previous = rate; return 2f }
    fun end(): Float? = previous.also { previous = null }
}
internal val LocalFeedbackEnabled = staticCompositionLocalOf { true }
internal fun View.playerFeedback(enabled: Boolean, strong: Boolean = false) {
    if (!enabled) return
    playSoundEffect(SoundEffectConstants.CLICK)
    performHapticFeedback(if (strong) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP)
}
