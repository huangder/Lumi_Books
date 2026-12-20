package com.huangder.lumibooks.ui.space

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@Composable
internal fun SpaceHaptics(enabled: Boolean, content: @Composable () -> Unit) {
    // Gesture handlers can outlive a settings change. Keep the delegate stable and read at use.
    val current = rememberUpdatedState(if (enabled) LocalHapticFeedback.current else null)
    val feedback = remember {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                val type = if (Build.VERSION.SDK_INT < 34 && hapticFeedbackType == HapticFeedbackType.SegmentTick) {
                    HapticFeedbackType.TextHandleMove
                } else {
                    hapticFeedbackType
                }
                current.value?.performHapticFeedback(type)
            }
        }
    }
    CompositionLocalProvider(LocalHapticFeedback provides feedback, content = content)
}
