package com.huangder.lumibooks.ui.components

import com.huangder.lumibooks.ui.icons.ControlIcon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalAppTheme

/**
 * Wrapping labels remain visible on narrow cards and at large font scales.
 *
 * [bleedStart]/[bleedEnd] are the paddings between the chips and the clipping card/sheet edge;
 * the horizontally scrolling variant extends through them (see [horizontalBleed]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnotationTagChips(
    tags: List<String>,
    onEdit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    bleedStart: Dp = 0.dp,
    bleedEnd: Dp = bleedStart
) {
    if (tags.isEmpty() && onEdit == null) return
    // A single heavily tagged note must not compose an unbounded FlowRow inside
    // the notes LazyColumn. All labels remain reachable by horizontal scrolling.
    if (tags.size > 6) {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // The trailing edit button keeps its place, so only bleed the end without it.
            val end = if (onEdit != null) 0.dp else bleedEnd
            LazyRow(Modifier.horizontalBleed(bleedStart, end).weight(1f),
                contentPadding = PaddingValues(start = bleedStart, end = end),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tags, contentType = { "annotation-tag" }) { tag -> AnnotationTagChip(tag, onEdit) }
            }
            if (onEdit != null) AnnotationTagEditButton(tags.isEmpty(), onEdit)
        }
        return
    }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (onEdit != null && com.huangder.lumibooks.ui.theme.LocalMotionEnabled.current) {
            val visible = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(tags) } }
            androidx.compose.runtime.LaunchedEffect(tags.toList()) {
                val old = visible.toList()
                visible.addAll(tags.filterNot { it in old })
                kotlinx.coroutines.delay(com.huangder.lumibooks.ui.animation.VisualMotion.delayMillis(220L))
                visible.clear()
                visible.addAll(tags)
            }
            visible.forEach { tag ->
                androidx.compose.runtime.key(tag) {
                    val state = androidx.compose.runtime.remember {
                        androidx.compose.animation.core.MutableTransitionState(false)
                    }
                    state.targetState = tag in tags
                    androidx.compose.animation.AnimatedVisibility(visibleState = state,
                        enter = androidx.compose.animation.expandHorizontally(com.huangder.lumibooks.ui.animation.VisualMotion.tween(170)) +
                            androidx.compose.animation.scaleIn(com.huangder.lumibooks.ui.animation.VisualMotion.spring(.76f, 550f), initialScale = .84f),
                        exit = androidx.compose.animation.shrinkHorizontally(com.huangder.lumibooks.ui.animation.VisualMotion.tween(155)) +
                            androidx.compose.animation.fadeOut(com.huangder.lumibooks.ui.animation.VisualMotion.tween(125))) {
                        AnnotationTagChip(tag, onEdit)
                    }
                }
            }
        } else tags.forEach { tag -> AnnotationTagChip(tag, onEdit) }
        if (onEdit != null) AnnotationTagEditButton(tags.isEmpty(), onEdit)
    }
}

@Composable
private fun AnnotationTagChip(tag: String, onEdit: (() -> Unit)?) {
    val shape = AppRoundedCornerShape(12.dp)
    val glass = LocalAppTheme.current == "liquid_glass"
    Row(
        Modifier.widthIn(max = 280.dp)
            .then(if (onEdit != null) Modifier.heightIn(min = 44.dp) else Modifier)
            .clip(shape)
            .then(if (onEdit != null) Modifier.clickable(onClick = onEdit) else Modifier)
            .background(AppColors.Accent.copy(alpha = if (glass) 0.14f else 0.08f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        ControlIcon(AppIcons.Tag, null, tint = AppColors.Accent, modifier = Modifier.size(13.dp))
        Text(tag, color = AppColors.TextPrimary, fontSize = AppType.Caption,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AnnotationTagEditButton(empty: Boolean, onEdit: () -> Unit) {
    LiquidGlassIconButton(
        imageVector = if (empty) AppIcons.Tag else AppIcons.PencilSimple,
        contentDescription = stringResource(if (empty) R.string.annotation_tag_add else R.string.annotation_tags),
        onClick = onEdit, size = 44.dp, iconSize = 17.dp,
        contentColor = AppColors.TextSecondary,
        normalContainerColor = AppColors.BgGray
    )
}
