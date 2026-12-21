package com.huangder.lumibooks.ui.listening

import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.ui.discovery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.components.FloatingBarMaterial
import com.huangder.lumibooks.ui.components.FloatingGlass
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.components.floatingBarPlainSurface
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassTransparency
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.kyant.backdrop.Backdrop
import dev.chrisbanes.haze.HazeState

/** Height of the listening capsule; it sits in the tab row once the bar collapses. */
val ListeningMiniPlayerHeight: Dp = 56.dp

/**
 * Listening "now playing" capsule shown with the home tabs. It shares the tab bar's
 * shape and material: refractive glass, a frosted flat surface, or a Material 3 tonal surface.
 */
@Composable
fun ListeningMiniPlayer(
    state: ListeningMiniPlayerUiState,
    material: FloatingBarMaterial,
    liquidGlassBackdrop: Backdrop?,
    hazeState: HazeState?,
    /** True while the capsule sits inline with the collapsed tab pill. */
    compact: Boolean,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val discovery = discovery()
    val open = {
        discovery.read(NewFeature.LISTENING_MINI_PLAYER)
        onOpen()
    }
    val motionEnabled = LocalMotionEnabled.current
    // Content follows the capsule's morph instead of switching at its midpoint.
    val coverSize by animateDpAsState(
        targetValue = if (compact) 36.dp else 40.dp,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.75f, stiffness = 380f) else spring(stiffness = 10_000f),
        label = "listeningCoverSize"
    )
    val colorScheme = MaterialTheme.colorScheme
    val titleColor: Color
    val secondaryColor: Color
    val accentColor: Color
    when (material) {
        FloatingBarMaterial.LiquidGlass -> {
            titleColor = if (isDark) Color.White.copy(alpha = 0.92f) else Color(0xFF17171A)
            secondaryColor = titleColor.copy(alpha = 0.62f)
            accentColor = AppColors.Accent
        }
        FloatingBarMaterial.Flat -> {
            titleColor = AppColors.TextPrimary
            secondaryColor = AppColors.TextSecondary
            accentColor = AppColors.Accent
        }
        FloatingBarMaterial.Material3 -> {
            titleColor = colorScheme.onSurface
            secondaryColor = colorScheme.onSurfaceVariant
            accentColor = colorScheme.primary
        }
    }
    val description = stringResource(R.string.listening_mini_player_desc, state.title)

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                ListeningCover(state, size = coverSize)
                FeatureMark(NewFeature.LISTENING_MINI_PLAYER, Modifier.align(Alignment.TopEnd), dot = true)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.title,
                    color = titleColor,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AnimatedVisibility(
                    visible = !compact && state.subtitle.isNotEmpty(),
                    enter = if (motionEnabled) fadeIn() + expandVertically(expandFrom = Alignment.Top) else EnterTransition.None,
                    exit = if (motionEnabled) fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top) else ExitTransition.None
                ) {
                    Text(
                        text = state.subtitle,
                        color = secondaryColor,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        modifier = if (motionEnabled) Modifier.basicMarquee() else Modifier,
                        overflow = TextOverflow.Clip
                    )
                }
            }
            PlayPauseButton(
                isPlaying = state.isPlaying,
                progress = state.progress,
                tint = titleColor,
                accent = accentColor,
                onClick = onTogglePlay
            )
            AnimatedVisibility(
                visible = !compact,
                enter = if (motionEnabled) fadeIn() + expandHorizontally(expandFrom = Alignment.Start) else EnterTransition.None,
                exit = if (motionEnabled) fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.Start) else ExitTransition.None
            ) {
                MiniPlayerIconButton(
                    icon = AppIcons.X,
                    label = stringResource(R.string.tts_stop),
                    tint = secondaryColor,
                    onClick = onClose
                )
            }
        }
    }

    val surfaceModifier = modifier.semantics(mergeDescendants = false) { contentDescription = description }
    if (material == FloatingBarMaterial.LiquidGlass && liquidGlassBackdrop != null) {
        val transparency = LocalLiquidGlassTransparency.current
        val baseSurfaceAlpha = if (isDark) 0.34f - transparency * 0.16f else 0.38f - transparency * 0.20f
        val maskAlpha = if (isDark) 0.24f else 0.30f
        val scrimAlpha = 1f - (1f - baseSurfaceAlpha) * (1f - maskAlpha)
        LiquidGlassSurface(
            floatingGlass = FloatingGlass.Navigation,
            controlEdge = true,
            shape = CircleShape,
            fallbackColor = if (isDark) Color(0xFF121214) else Color.White,
            backdrop = liquidGlassBackdrop,
            contentScrimColor = (if (isDark) Color.Black else Color.White).copy(alpha = scrimAlpha),
            modifier = surfaceModifier,
            onClick = open,
            pressFeedbackEnabled = true,
            contentAlignment = Alignment.CenterStart
        ) { content() }
    } else {
        Box(
            modifier = surfaceModifier
                .then(floatingBarPlainSurface(material, CircleShape, hazeState))
                .clickable(onClick = open),
            contentAlignment = Alignment.CenterStart
        ) { content() }
    }
}

@Composable
private fun ListeningCover(state: ListeningMiniPlayerUiState, size: Dp) {
    val shape = AppRoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(AppColors.BgGray),
        contentAlignment = Alignment.Center
    ) {
        if (state.coverPath != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(state.coverPath)
                    .memoryCacheKey("${state.bookId}_${state.coverPath}")
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            ControlIcon(
                imageVector = AppIcons.Headphones,
                contentDescription = null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(size * 0.5f)
            )
        }
    }
}

/** Play/pause with a progress ring for the position within the current chapter. */
@Composable
private fun PlayPauseButton(
    isPlaying: Boolean,
    progress: Float,
    tint: Color,
    accent: Color,
    onClick: () -> Unit
) {
    val label = stringResource(if (isPlaying) R.string.tts_pause else R.string.tts_play)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .semantics { role = Role.Button }
            .clickable(onClickLabel = label, onClick = onClick)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val inset = stroke / 2f + 3.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                drawArc(tint.copy(alpha = 0.14f), 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                drawArc(
                    accent, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = if (isPlaying) AppIcons.Pause else AppIcons.Play,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun MiniPlayerIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .semantics { role = Role.Button }
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
    }
}
