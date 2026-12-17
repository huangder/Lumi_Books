package com.huangder.lumibooks.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.theme.*
import java.text.DateFormatSymbols
import kotlinx.coroutines.launch
import kotlin.math.abs

internal fun wheelTime(hour: Int, minute: Int, pm: Boolean, fullDay: Boolean): Int =
    (if (fullDay) hour % 24 else hour % 12 + if (pm) 12 else 0) * 60 + minute % 60

@Composable
internal fun LumiTimePicker(title: String, initialMinutes: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val context = LocalContext.current
    val fullDay = DateFormat.is24HourFormat(context)
    val hours = if (fullDay) 24 else 12
    val hour = rememberPagerState(1000 * hours + initialMinutes / 60 % hours) { hours * 2001 }
    val minute = rememberPagerState(60000 + initialMinutes % 60) { 120060 }
    val period = rememberPagerState(initialMinutes / 720) { 2 }
    val periods = DateFormatSymbols(LocalConfiguration.current.locales[0]).amPmStrings
    val minutes = wheelTime(hour.currentPage, minute.currentPage, period.currentPage == 1, fullDay)
    val moving = hour.isScrollInProgress || minute.isScrollInProgress || period.isScrollInProgress
    val compact = LocalConfiguration.current.screenHeightDp < 500
    val row = if (compact) 42.dp else 48.dp
    val padding = if (compact) row else row * 2
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = appSheetMaxHeight())
            .verticalScroll(rememberScrollState()).padding(appSheetPadding()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = AppColors.TextSecondary) }
                Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                TextButton(enabled = !moving, onClick = { onConfirm(minutes) }) {
                    Text(stringResource(R.string.confirm), color = AppColors.Accent.copy(alpha = if (moving) .45f else 1f))
                }
            }
            Box(Modifier.widthIn(max = 328.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val glass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
                Spacer(Modifier.fillMaxWidth().height(row)
                    .background(AppColors.Accent.copy(alpha = .11f), CircleShape)
                    .border(1.dp, AppColors.TextPrimary.copy(alpha = if (glass) .18f else .06f), CircleShape))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ClockWheel(hour, row, padding) {
                        val value = it % hours
                        (if (!fullDay && value == 0) 12 else value).toString().padStart(2, '0')
                    }
                    Text(":", fontSize = 26.sp, color = AppColors.TextPrimary)
                    ClockWheel(minute, row, padding) { (it % 60).toString().padStart(2, '0') }
                    if (!fullDay) ClockWheel(period, row, padding, true) { periods[it] }
                }
            }
            Text(stringResource(R.string.scheduled_backup_hint), Modifier.padding(top = 8.dp),
                fontSize = AppType.Caption, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun RowScope.ClockWheel(state: PagerState, row: Dp, padding: Dp, small: Boolean = false, label: (Int) -> String) {
    val scope = rememberCoroutineScope()
    val motion = LocalMotionEnabled.current
    val ink = LocalEInkMode.current
    val view = LocalView.current
    LaunchedEffect(state, motion) {
        if (!motion) return@LaunchedEffect
        var last = 0L
        snapshotFlow { state.currentPage }.collect {
            val now = android.os.SystemClock.uptimeMillis()
            if (state.isScrollInProgress && now - last > 65) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                last = now
            }
        }
    }
    VerticalPager(state, Modifier.weight(1f).height(row + padding * 2),
        contentPadding = PaddingValues(vertical = padding),
        flingBehavior = PagerDefaults.flingBehavior(state, pagerSnapDistance = PagerSnapDistance.atMost(if (motion) 12 else 1)),
        userScrollEnabled = !ink) { page ->
        Box(Modifier.fillMaxSize().clickable {
            scope.launch {
                if (motion) state.animateScrollToPage(page, animationSpec = VisualMotion.physical(VisualMotion.Feel.Settle, true))
                else state.scrollToPage(page)
            }
        }, contentAlignment = Alignment.Center) {
            Text(label(page), Modifier.graphicsLayer {
                val offset = page - state.currentPage - state.currentPageOffsetFraction
                val distance = abs(offset).coerceAtMost(2f)
                alpha = if (ink) 1f else 1f - .39f * distance
                scaleX = 1f - .16f * distance
                scaleY = scaleX
                rotationX = if (motion) -offset * 12f else 0f
            }, fontSize = (if (small) 18 else 29).sp, fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary, maxLines = 1)
        }
    }
}
