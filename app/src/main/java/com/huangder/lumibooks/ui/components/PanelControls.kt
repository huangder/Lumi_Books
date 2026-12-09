package com.huangder.lumibooks.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.animation.AppEasing
import com.huangder.lumibooks.ui.animation.LumiMotion
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import com.huangder.lumibooks.ui.reader.readerPanelSectionSurface
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRadius
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled

/** 与阅读器「高级设置」同款的分区块：标题 + 内容，内容间距 16dp。 */
@Composable
internal fun PanelSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .readerPanelSectionSurface(LocalEInkMode.current)
            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            title,
            fontSize = AppType.Subhead,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextPrimary,
            modifier = Modifier.semantics { heading() }
        )
        content()
    }
}

@Composable
internal fun ReaderControlCapsule(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    containerColor: Color,
    contentColor: Color,
    tintColor: Color? = null,
    content: @Composable () -> Unit
) {
    val motionEnabled = LocalMotionEnabled.current
    val animatedContainer by animateColorAsState(
        targetValue = containerColor,
        animationSpec = if (motionEnabled) {
            tween(LumiMotion.MenuEnterMillis, easing = AppEasing.Smooth)
        } else {
            snap()
        },
        label = "readerControlContainer"
    )
    val animatedContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (motionEnabled) {
            tween(LumiMotion.MenuEnterMillis, easing = AppEasing.Smooth)
        } else {
            snap()
        },
        label = "readerControlContent"
    )
    LiquidGlassSurface(
        controlEdge = true,
        modifier = modifier.heightIn(min = 42.dp),
        shape = AppRoundedCornerShape(AppRadius.full),
        fallbackColor = animatedContainer,
        contentScrimColor = animatedContainer.copy(alpha = 0.86f),
        tintColor = tintColor,
        onClick = onClick,
        interactive = onClick != null
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides animatedContent
        ) {
            content()
        }
    }
}

@Composable
internal fun ValueSlider(
    @Suppress("UNUSED_PARAMETER") label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onDrag: (Float) -> Unit,
    onChange: (Float) -> Unit
) {
    val step = (range.endInclusive - range.start) / (steps + 1).coerceAtLeast(1)
    PillSlider(
        value = value.coerceIn(range),
        onValueChange = onChange,
        onDragValueChange = onDrag,
        valueRange = range,
        step = step.coerceAtLeast(0.01f),
        opaqueLiquidThumb = true
    )
}

@Composable
internal fun OptionCapsule(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ReaderControlCapsule(
        onClick = onClick,
        modifier = modifier,
        containerColor = if (selected) AppColors.Accent else AppColors.BgGray,
        contentColor = if (selected) AppColors.OnAccent else AppColors.TextPrimary,
        tintColor = AppColors.Accent.takeIf { selected }
    ) {
        Text(
            label,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp),
            fontSize = AppType.Caption,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
