package com.huangder.lumibooks.ui.navigation

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class MainTabScrollActivity(private val scope: CoroutineScope) : NestedScrollConnection {
    var scrolling by mutableStateOf(false)
        private set
    private var lastMovement = 0L

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed == Offset.Zero) return Offset.Zero
        lastMovement = SystemClock.uptimeMillis()
        if (!scrolling) {
            scrolling = true
            scope.launch {
                delay(IdleMillis)
                var remaining = lastMovement + IdleMillis - SystemClock.uptimeMillis()
                while (remaining > 0) {
                    delay(remaining)
                    remaining = lastMovement + IdleMillis - SystemClock.uptimeMillis()
                }
                scrolling = false
            }
        }
        return Offset.Zero
    }

    private companion object {
        const val IdleMillis = 100L
    }
}
