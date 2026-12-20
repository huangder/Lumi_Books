package com.huangder.lumibooks.ui.welcome

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.brand.LumiCodename
import com.huangder.lumibooks.ui.brand.LumiDawnArrowButton
import com.huangder.lumibooks.ui.brand.LumiDawnColors
import com.huangder.lumibooks.ui.brand.LumiPaperCard
import com.huangder.lumibooks.ui.brand.lumiDawnColors
import com.huangder.lumibooks.ui.brand.lumiDawnMotion
import com.huangder.lumibooks.ui.brand.lumiReveal
import com.huangder.lumibooks.ui.brand.rememberLumiReveal
import kotlin.math.min

/** Preview crop of the home screen's bottom edge in each app theme. */
internal fun welcomeThemePreview(theme: String): Int = when (theme) {
    "liquid_glass" -> R.drawable.welcome_theme_liquid_glass
    "material3" -> R.drawable.welcome_theme_material3
    else -> R.drawable.welcome_theme_flat
}

private fun welcomeThemeName(theme: String): Int = when (theme) {
    "liquid_glass" -> R.string.app_theme_liquid_glass
    "material3" -> R.string.app_theme_material3
    else -> R.string.app_theme_lumi
}

private fun welcomeThemeDescription(theme: String): Int? = when (theme) {
    "liquid_glass" -> R.string.welcome_theme_desc_liquid_glass
    "material3" -> R.string.welcome_theme_desc_material3
    else -> null
}

/**
 * The fresh-install appearance step: a preview of the home screen on a paper card above one chip
 * per app theme. The flow cannot move on until the user has picked one.
 */
@Composable
internal fun WelcomeFeatureStoriesPage(
    /** Themes the user may pick; must not be empty. */
    themeOptions: List<String>,
    /** The theme the user explicitly picked here, or null until they tap one. */
    selectedTheme: String?,
    onSelectTheme: (String) -> Unit,
    onContinue: () -> Unit
) {
    val colors = lumiDawnColors()
    val motion = lumiDawnMotion()
    val artIn = rememberLumiReveal(index = 0)
    val textIn = rememberLumiReveal(index = 1)
    val chromeIn = rememberLumiReveal(index = 3)
    val (title, subtitle) = if (selectedTheme == null) {
        R.string.welcome_story_appearance_title_pick to R.string.welcome_story_appearance_subtitle_pick
    } else {
        welcomeThemeName(selectedTheme) to welcomeThemeDescription(selectedTheme)
    }

    Box(Modifier.fillMaxSize().testTag("welcome-feature-stories")) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(top = 12.dp, bottom = 12.dp)
                .widthIn(max = WelcomeStoriesMaxWidth)
                .align(Alignment.TopCenter)
        ) {
            // Top: codename (the landing spot of the intro's wordmark).
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    LumiCodename.CURRENT,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.02).em,
                    color = colors.ink,
                    modifier = Modifier.welcomeCodename().semantics { invisibleToUser() }
                )
            }

            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val cardHeight = min(maxHeight.value, 500f).dp
                LumiPaperCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardHeight)
                        .graphicsLayer {
                            scaleX = 0.94f + 0.06f * artIn
                            scaleY = 0.94f + 0.06f * artIn
                            alpha = artIn
                        }
                ) {
                    ThemePickerArt(themeOptions, selectedTheme, onSelectTheme, motion, colors)
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp, end = 32.dp, top = 20.dp)
                    .lumiReveal(textIn)
            ) {
                Text(
                    stringResource(R.string.welcome_story_appearance_eyebrow),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.04.em,
                    color = colors.inkSecondary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(title),
                    fontSize = 26.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                    modifier = Modifier.semantics { heading() }
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(subtitle),
                        fontSize = 15.sp,
                        lineHeight = 23.sp,
                        color = colors.inkSecondary
                    )
                }
            }

            // Bottom: the single action.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp, end = 24.dp, top = 16.dp, bottom = 20.dp)
                    .lumiReveal(chromeIn, 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                LumiDawnArrowButton(
                    label = stringResource(R.string.welcome_continue),
                    expanded = true,
                    enabled = selectedTheme != null,
                    onClick = onContinue,
                    modifier = Modifier.testTag("welcome-story-next")
                )
            }
        }
    }
}

internal val WelcomeStoriesMaxWidth = 560.dp

/**
 * A real capture of the lower home screen in the chosen theme, above one chip per theme. Until the user picks, the first option is shown dimmed as a hint of what is on offer.
 */
@Composable
private fun ThemePickerArt(
    themeOptions: List<String>,
    selectedTheme: String?,
    onSelectTheme: (String) -> Unit,
    motion: Boolean,
    colors: LumiDawnColors
) {
    val shown = selectedTheme ?: themeOptions.first()
    val previewAlpha by animateFloatAsState(
        targetValue = if (selectedTheme == null) 0.5f else 1f,
        animationSpec = if (motion) tween(320) else snap(),
        label = "themePreviewAlpha"
    )
    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, bottom = 20.dp)) {
        // The capture stands on its bottom edge and runs up past the card's top edge, which
        // cuts it off cleanly. The crops start below the home screen's book row on purpose.
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            Crossfade(
                targetState = shown,
                animationSpec = if (motion) tween(360) else snap(),
                modifier = Modifier.fillMaxSize(),
                label = "themePreview"
            ) { theme ->
                Image(
                    painter = painterResource(welcomeThemePreview(theme)),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.BottomCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = previewAlpha }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            themeOptions.forEach { theme ->
                ThemeChip(
                    label = stringResource(welcomeThemeName(theme)),
                    selected = theme == selectedTheme,
                    onClick = { onSelectTheme(theme) },
                    colors = colors,
                    modifier = Modifier.weight(1f).testTag("welcome-theme-$theme")
                )
            }
        }
    }
}

@Composable
private fun ThemeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    colors: LumiDawnColors,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(if (selected) colors.accent else colors.base.copy(alpha = 0.7f))
            .border(1.dp, if (selected) colors.accent else colors.hairline, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
