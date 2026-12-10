package com.huangder.lumibooks.ui.splash

import android.graphics.drawable.Animatable
import android.widget.ImageView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.brand.LumiCodename
import com.huangder.lumibooks.ui.theme.LocalAppAccentColor
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalMotionPreference
import com.huangder.lumibooks.util.diagnostics.startupTraceModifier
import kotlin.math.roundToInt

@OptIn(ExperimentalTextApi::class)
private val SplashTypeface = FontFamily(
    Font(
        R.font.source_serif4_regular,
        FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    ),
    Font(R.font.source_serif4_italic, style = FontStyle.Italic)
)

@Composable
internal fun SplashScreen(modifier: Modifier = Modifier, breathing: Boolean = false) {
    val background = MaterialTheme.colorScheme.background
    val accent = LocalAppAccentColor.current
    val isDark = LocalIsDarkTheme.current
    val textMeasurer = rememberTextMeasurer()
    val safeBottom = WindowInsets.safeDrawing.getBottom(LocalDensity.current)
    val codename = LumiCodename.CURRENT
    val animateBook = breathing && LocalMotionPreference.current.motionEnabled

    Box(
        modifier
            .then(startupTraceModifier("app_splash"))
            .semantics { contentDescription = "Lumi $codename" }
            .drawWithCache {
                val halo = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = if (isDark) 0.09f else 0.07f), accent.copy(alpha = 0f)),
                    center = Offset(size.width / 2f, size.height * 0.36f),
                    radius = (size.minDimension * 0.42f).coerceAtLeast(1f)
                )
                onDrawBehind {
                    drawRect(background)
                    drawRect(halo)
                }
            }
    ) {
        SplashBook(
            modifier = Modifier.matchParentSize(),
            accent = accent,
            background = background,
            isDark = isDark,
            animate = animateBook
        )
        Box(
            Modifier
                .matchParentSize()
                .drawWithCache {
                    val shortSide = size.minDimension
                    val codenameSize = shortSide * 0.078f
                    val name = textMeasurer.measure(
                        text = codename,
                        style = TextStyle(
                            fontFamily = SplashTypeface,
                            fontSize = codenameSize.toSp(),
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    val lumi = textMeasurer.measure(
                        text = "LUMI",
                        style = TextStyle(
                            fontFamily = SplashTypeface,
                            fontSize = (shortSide * 0.03f).toSp(),
                            fontStyle = FontStyle.Italic
                        ),
                        maxLines = 1
                    )
                    val nameLeft = (size.width - name.size.width) / 2f
                    val nameBaseline = (size.height * 0.905f + codenameSize * 0.30f)
                        .coerceAtMost(size.height - safeBottom - 8.dp.toPx() - (name.size.height - name.firstBaseline))
                    val nameOrigin = Offset(nameLeft, nameBaseline - name.firstBaseline)
                    val lumiOrigin = Offset(
                        nameLeft + name.size.width - lumi.size.width,
                        nameBaseline - codenameSize * 0.66f - lumi.firstBaseline
                    )

                    onDrawBehind {
                        drawText(name, color = accent, topLeft = nameOrigin)
                        drawText(lumi, color = lerp(accent, background, 0.20f), topLeft = lumiOrigin)
                    }
                }
        )
    }
}

@Composable
private fun SplashBook(
    modifier: Modifier,
    accent: Color,
    background: Color,
    isDark: Boolean,
    animate: Boolean
) {
    val context = LocalContext.current
    val drawable = remember(context, animate) {
        val resource = if (animate) R.drawable.splash_book_breathing else R.drawable.ic_lumi2_foreground_shapes
        requireNotNull(context.getDrawable(resource)).mutate()
    }
    val tint = remember(accent, background, isDark) {
        bookAccentFilter(accent, background, isDark).asAndroidColorFilter()
    }
    Layout(
        modifier = modifier,
        content = {
            // A platform AnimatedVectorDrawable pulses on RenderThread while Compose loads the tabs.
            AndroidView(
                factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_XY } },
                onReset = null,
                onRelease = { (it.drawable as? Animatable)?.stop() },
                update = { view ->
                    if (view.drawable !== drawable) {
                        (view.drawable as? Animatable)?.stop()
                        view.setImageDrawable(drawable)
                        (drawable as? Animatable)?.start()
                    }
                    view.colorFilter = tint
                }
            )
        }
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        // Place the original 33%-wide SVG inside the adaptive icon's 108-unit viewport.
        val svgScale = minOf(width, height) * 0.33f / (706f * 0.075782f)
        val bookSize = (108f * svgScale).roundToInt()
        val book = measurables.single().measure(Constraints.fixed(bookSize, bookSize))
        layout(width, height) {
            book.place(
                (width / 2f - 54.5683f * svgScale).roundToInt(),
                (height * 0.36f - 52.9349f * svgScale).roundToInt()
            )
        }
    }
}

private fun bookAccentFilter(accent: Color, background: Color, isDark: Boolean): ColorFilter {
    val shadow = lerp(accent, if (isDark) background else Color.Black, if (isDark) 0.20f else 0.08f)
    val light = lerp(accent, Color.White, if (isDark) 0.20f else 0.30f)
    // The source gradients encode their shades in the green channel (71–125).
    // Remap that channel to two accent shades and preserve the vector's alpha.
    val matrix = ColorMatrix()
    val shadows = floatArrayOf(shadow.red, shadow.green, shadow.blue)
    val lights = floatArrayOf(light.red, light.green, light.blue)
    for (channel in 0..2) {
        val slope = (lights[channel] - shadows[channel]) * 255f / (125f - 71f)
        matrix[channel, channel] = 0f
        matrix[channel, 1] = slope
        matrix[channel, 4] = shadows[channel] * 255f - slope * 71f
    }
    return ColorFilter.colorMatrix(matrix)
}
