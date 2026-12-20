package com.huangder.lumibooks.ui.components

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiquidGlassDialogHostStateTest {
    @Test fun quickSheetRevealsImmediatelyAndDoesNotDelayItsReplacement() = runTest {
        val host = LiquidGlassDialogHostState(this)
        val sheet = dialog().copy(quickEntrance = true)
        host.show(sheet)
        assertTrue(host.visible)
        host.hide(sheet.id)
        val next = dialog()
        host.show(next)
        assertFalse(host.visible)
        advanceUntilIdle()
        assertTrue(host.visible)
        assertEquals(listOf(next), host.dialogs)
    }

    @Test fun replacingDismissedDialogInSameFrameDoesNotKeepItsBlur() = runTest {
        val host = LiquidGlassDialogHostState(this)
        val first = dialog()
        val second = dialog()
        host.show(first)
        host.hide(first.id)
        host.show(second)
        advanceUntilIdle()
        assertEquals(listOf(second), host.dialogs)

        host.hide(second.id)
        advanceUntilIdle()
        assertNull(host.spec)
        assertFalse(host.visible)
    }

    @Test fun updatingParametersPreservesStackAndVisibility() = runTest {
        val host = LiquidGlassDialogHostState(this)
        val first = dialog()
        val second = dialog()
        host.show(first)
        host.show(second)
        val changed = second.copy(maxWidth = 400.dp)
        host.update(changed)
        assertTrue(host.visible)
        assertEquals(listOf(first, changed), host.dialogs)
        host.hide(second.id)
        host.finishInterruptedDismissal()
        assertEquals(first, host.spec)
        assertTrue(host.visible)
    }

    private fun dialog() = LiquidGlassDialogSpec(
        id = Any(), onDismissRequest = {}, backdrop = null, shape = RectangleShape,
        modifier = Modifier, alignment = Alignment.Center, contentScrimColor = Color.White,
        backgroundScrimColor = Color.Black, fallbackBlurRadius = 16.dp, transparencyOverride = null,
        properties = DialogProperties(), maxWidth = 360.dp, content = {}
    )
}
