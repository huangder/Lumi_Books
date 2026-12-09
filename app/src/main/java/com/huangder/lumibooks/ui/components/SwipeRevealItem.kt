package com.huangder.lumibooks.ui.components

import com.huangder.lumibooks.ui.icons.ControlIcon

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.AppColors
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import kotlinx.coroutines.launch
import kotlin.math.exp

data class SwipeRevealAction(
    val icon: ImageVector,
    val description: String,
    val color: Color,
    val onClick: () -> Unit
)

/** A card that reveals actions after a left swipe. */
@Composable
fun SwipeRevealItem(
    onEdit: (() -> Unit)? = null,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    resetRevealedKey: Int = 0,
    onRevealedChanged: (Boolean) -> Unit = {},
    onEditTags: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    actions: List<SwipeRevealAction> = emptyList(),
    enabled: Boolean = true,
    // Confirmation flows keep the card in place until their caller completes the deletion.
    dismissOnDelete: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    val settleSpec = if (motion) spring<Float>(dampingRatio = 0.6f, stiffness = 300f) else snap()
    val deleteDescription = stringResource(R.string.delete)
    // Leave a small breathing space between the card and the revealed actions.
    val actionCount = 1 + actions.size + (if (onEdit != null) 1 else 0) + (if (onEditTags != null) 1 else 0) + (if (onShare != null) 1 else 0)
    val revealPx = with(density) { (16 + actionCount * 52).dp.toPx() }
    val deletePx = with(density) { 500.dp.toPx() }
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var rawOffset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            revealed = false
            dragging = false
            rawOffset = 0f
            offset.snapTo(0f)
        }
    }
    LaunchedEffect(resetRevealedKey) {
        if (resetRevealedKey > 0 && revealed) {
            revealed = false
            offset.animateTo(0f, settleSpec)
            rawOffset = 0f
        }
    }
    LaunchedEffect(revealed) { onRevealedChanged(revealed) }

    fun closeAndRun(action: () -> Unit) {
        revealed = false
        scope.launch { offset.animateTo(0f, settleSpec) }
        action()
    }
    fun delete() {
        if (dismissOnDelete) {
            deleting = true
            scope.launch {
                offset.animateTo(-deletePx, if (motion) tween(250, easing = FastOutSlowInEasing) else snap())
                onDelete()
            }
        } else closeAndRun(onDelete)
    }

    // Continuous drag/settle state is read by placement and layers, not composition.
    val displayOffset: () -> Float = { if (dragging) rawOffset else offset.value }
    val revealProgress: () -> Float = { (-displayOffset() / revealPx).coerceIn(0f, 1f) }
    fun damp(excess: Float): Float {
        if (excess == 0f) return 0f
        val d = density.density
        return 40f * d * (1f - exp(-kotlin.math.abs(excess) / (80f * d))) * if (excess > 0) 1f else -1f
    }

    Box(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .matchParentSize()
                .padding(end = 16.dp)
                .then(if (actions.isNotEmpty() && !revealed) Modifier.clearAndSetSemantics { } else Modifier),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEach { action ->
                RevealAction(
                    icon = action.icon,
                    description = action.description,
                    color = action.color,
                    progress = revealProgress,
                    enabled = enabled && revealed && !deleting,
                    onClick = { closeAndRun(action.onClick) }
                )
            }
            if (onShare != null) {
                RevealAction(
                    icon = AppIcons.ShareNetwork,
                    description = stringResource(R.string.excerpt_share),
                    color = Color(0xFF398B78),
                    progress = revealProgress,
                    enabled = enabled && revealed && !deleting,
                    onClick = {
                        closeAndRun(onShare)
                    }
                )
            }
            if (onEditTags != null) {
                RevealAction(
                    icon = AppIcons.Tag,
                    description = stringResource(R.string.annotation_tags),
                    color = AppColors.Accent,
                    progress = revealProgress,
                    enabled = enabled && revealed && !deleting,
                    onClick = {
                        closeAndRun(onEditTags)
                    }
                )
            }
            if (onEdit != null) {
                RevealAction(
                    icon = AppIcons.PencilSimple,
                    description = stringResource(R.string.bookmark_remark_edit),
                    color = Color(0xFF4F7DFF),
                    progress = revealProgress,
                    enabled = enabled && revealed && !deleting,
                    onClick = {
                        closeAndRun(onEdit)
                    }
                )
            }
            RevealAction(
                icon = AppIcons.Trash,
                description = deleteDescription,
                color = Color(0xFFE53935),
                progress = revealProgress,
                enabled = enabled && revealed && !deleting,
                onClick = ::delete
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(displayOffset().toInt(), 0) }
                .graphicsLayer {
                    val x = displayOffset()
                    val progress = (-x / revealPx).coerceAtLeast(0f)
                    alpha = if (deleting) 1f - (-x / deletePx).coerceIn(0f, 1f) else 1f
                    scaleX = if (progress > 1f) 1f - (progress - 1f) * 0.01f else 1f
                }
                .pointerInput(enabled, deleting, revealPx, rtl) {
                    if (!enabled || deleting) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = {
                            rawOffset = offset.value
                            dragging = true
                        },
                        onDragEnd = {
                            dragging = false
                            scope.launch {
                                offset.snapTo(rawOffset)
                                if (revealed) {
                                    if (-rawOffset < revealPx * 0.3f) {
                                        revealed = false
                                        offset.animateTo(0f, settleSpec)
                                    } else {
                                        offset.animateTo(-revealPx, settleSpec)
                                    }
                                } else if (-rawOffset > revealPx * 0.4f) {
                                    revealed = true
                                    offset.animateTo(-revealPx, settleSpec)
                                } else {
                                    offset.animateTo(0f, settleSpec)
                                }
                                rawOffset = 0f
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            scope.launch {
                                offset.animateTo(if (revealed) -revealPx else 0f, settleSpec)
                                rawOffset = 0f
                            }
                        },
                        onHorizontalDrag = { _, amount ->
                            val next = rawOffset + if (rtl) -amount else amount
                            rawOffset = when {
                                next < -revealPx -> -revealPx - damp((-next) - revealPx)
                                next > 0f -> damp(next)
                                else -> next
                            }
                        }
                    )
                }
                .then(if (revealed || onClick != null) Modifier.clickable(
                    enabled = enabled && !deleting,
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = { if (revealed) closeAndRun {} else onClick?.invoke() }
                ) else Modifier)
                .then(if (enabled && !deleting && actions.isNotEmpty()) Modifier.semantics {
                    customActions = actions.map { action ->
                        CustomAccessibilityAction(action.description) { closeAndRun(action.onClick); true }
                    } + CustomAccessibilityAction(deleteDescription) { delete(); true }
                } else Modifier),
            content = content
        )
    }
}

@Composable
private fun RevealAction(
    icon: ImageVector,
    description: String,
    color: Color,
    progress: () -> Float,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                val value = progress()
                alpha = value
                translationX = (1f - value) * 24.dp.toPx()
            }
            .clip(CircleShape)
            .background(color)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(icon, description, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}
