package com.example.ui.components

import android.view.SoundEffectConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

/**
 * Lightweight tactile feedback helper pairing crisp haptics with Android's
 * system-respecting click sound (zero bundled audio bloat).
 */
class TactileFeedback(
    private val haptic: HapticFeedback,
    private val view: View
) {
    fun tick() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        view.playSoundEffect(SoundEffectConstants.CLICK)
    }

    fun stamp() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        view.playSoundEffect(SoundEffectConstants.CLICK)
    }
}

@Composable
fun rememberTactileFeedback(): TactileFeedback {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    return remember(haptic, view) { TactileFeedback(haptic, view) }
}
