package com.huangder.lumibooks.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.DEFAULT_APP_ACCENT_HEX
import com.huangder.lumibooks.domain.model.parseAppAccentArgb
import com.huangder.lumibooks.domain.model.LiquidGlassStyle
import com.huangder.lumibooks.util.DownloadedFonts

/** 全局深色模式状态，由 MainActivity 根据 DataStore 设置注入 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalUseMaterial3Theme = staticCompositionLocalOf { false }
val LocalAppTheme = staticCompositionLocalOf { "lumi" }
/** Raw persisted theme id, retained when a theme resolves to liquid glass. */
val LocalAppThemeVariant = staticCompositionLocalOf { "lumi" }

@Composable
internal fun usesFlatLumiChrome(): Boolean = LocalAppThemeVariant.current == "lumi" && !LocalEInkMode.current
val LocalAppAccentHex = staticCompositionLocalOf { DEFAULT_APP_ACCENT_HEX }
val LocalAppAccentColor = staticCompositionLocalOf { Color(parseAppAccentArgb(DEFAULT_APP_ACCENT_HEX)) }
val LocalOnAppAccentColor = staticCompositionLocalOf { Color.White }
/** Disables decorative blur and optical distortion while preserving glass frosting. */
val LocalReduceTransparency = staticCompositionLocalOf { false }
val LocalLiquidGlassStyle = staticCompositionLocalOf { LiquidGlassStyle.DEFAULT }
val LocalLiquidGlassTransparency = staticCompositionLocalOf { 0.55f }
val LocalLiquidGlassHdrHighlightEnabled = staticCompositionLocalOf { false }
val LocalLiquidGlassCapability = staticCompositionLocalOf {
    LiquidGlassCapability(supported = false, hdrSupported = false)
}
val LocalEInkMode = staticCompositionLocalOf { false }
val LocalMotionEnabled = staticCompositionLocalOf { true }
val LocalCardOutlinesEnabled = staticCompositionLocalOf { false }
val LocalCoverReadingProgressEnabled = staticCompositionLocalOf { false }

/** Adds the optional high-contrast edge. Content cards can also use it under Liquid Glass. */
@Composable
fun Modifier.cardOutline(
    shape: Shape,
    includeLiquidGlass: Boolean = false,
    fallback: Color = Color.Unspecified
): Modifier {
    val enabled = LocalCardOutlinesEnabled.current && (includeLiquidGlass || LocalAppTheme.current != "liquid_glass")
    val color = if (enabled) {
        if (LocalIsDarkTheme.current) Color.White else Color.Black
    } else fallback
    return if (color == Color.Unspecified) this else border(width = 0.5.dp, color = color, shape = shape)
}

enum class MotionPreference {
    STANDARD,
    FAST,
    REDUCED;

    companion object {
        fun fromStoredValue(value: String?): MotionPreference =
            when (value) {
                "fast" -> FAST
                "reduced" -> REDUCED
                else -> STANDARD
            }
    }

    val visualDurationScale: Float
        get() = if (this == FAST) 2f / 3f else 1f

    val motionEnabled: Boolean
        get() = this != REDUCED
}

val LocalMotionPreference = staticCompositionLocalOf { MotionPreference.STANDARD }
val LocalMenuAnimationStyle = staticCompositionLocalOf {
    com.huangder.lumibooks.domain.model.MenuAnimationStyle.LIQUID
}

object GlobalFontMode {
    const val DEFAULT = "default"
    const val SYSTEM = "system"

    fun normalize(value: String): String = if (value == SYSTEM) SYSTEM else DEFAULT
}

val LocalGlobalFontMode = staticCompositionLocalOf { GlobalFontMode.DEFAULT }

// ─── 字体 ───
// 仿宋为按需下载字体（远程配置驱动，见 FontDownloadManager）；未下载时回退系统字体
@Composable
fun fangSongFamily(): FontFamily = DownloadedFonts.familyOrDefault("fangsong")

val KaiTi = FontFamily(Font(R.font.lxgw_wenkai, FontWeight.Normal))
val SansSerif = FontFamily.Default

/**
 * Resolves decorative app typography without affecting the reader's own font setting.
 * The default mode preserves the bundled font; system mode uses the platform font.
 */
@Composable
fun resolveAppFontFamily(defaultFontFamily: FontFamily): FontFamily =
    if (LocalGlobalFontMode.current == GlobalFontMode.SYSTEM) FontFamily.Default else defaultFontFamily

// ─── 颜色（自动适配深色模式）───
internal val LumiLightWindowBackground = Color(0xFFF8F8F9)

object AppColors {
    // 浅色
    private val LightWindowBg = Color(0xFFFBFBFC)
    private val LightCardBg = Color.White
    private val LightTextPrimary = Color(0xFF000000)
    private val LightTextSecondary = Color(0xFF6E6E73)
    private val LightBgGray = Color(0xFFF2F2F7)
    private val LightDivider = Color(0xFFE5E5EA)

    // 深色
    private val DarkWindowBg = Color(0xFF000000)
    private val DarkCardBg = Color(0xFF1C1C1E)
    private val DarkTextPrimary = Color(0xFFFFFFFF)
    private val DarkTextSecondary = Color(0xFF98989D)
    private val DarkBgGray = Color(0xFF2C2C2E)
    private val DarkDivider = Color(0xFF38383A)

    val Accent: Color @Composable get() = LocalAppAccentColor.current
    val Destructive: Color @Composable get() = if (LocalEInkMode.current) Color.Black
        else if (LocalUseMaterial3Theme.current) MaterialTheme.colorScheme.error
        else if (LocalIsDarkTheme.current) Color(0xFFFF6961) else Color(0xFFD92D3A)
    val OnAccent: Color @Composable get() = LocalOnAppAccentColor.current
    val ControlActive: Color @Composable get() = if (LocalEInkMode.current) {
        Color.Black
    } else if (LocalUseMaterial3Theme.current) {
        MaterialTheme.colorScheme.primary
    } else if (LocalIsDarkTheme.current) DarkTextPrimary else LightTextPrimary
    val Scrim: Color @Composable get() = if (LocalUseMaterial3Theme.current) {
        MaterialTheme.colorScheme.scrim
    } else Color.Black
    val Shadow = Color(0x08000000)
    val CardShadow: Color @Composable get() = if (LocalEInkMode.current) {
        Color.Transparent
    } else if (LocalUseMaterial3Theme.current) {
        Color.Black.copy(alpha = 0.18f)
    } else Color(0x06000000)

    // Material 3 uses the system palette; Default and Liquid Glass use the configured accent.
    val WindowBg: Color @Composable get() = windowBackground(LocalIsDarkTheme.current)
    internal @Composable fun windowBackground(dark: Boolean, scheme: androidx.compose.material3.ColorScheme = MaterialTheme.colorScheme): Color = when {
        LocalEInkMode.current -> Color.White
        LocalUseMaterial3Theme.current -> scheme.background
        dark -> DarkWindowBg
        LocalAppThemeVariant.current == "lumi" -> LumiLightWindowBackground
        else -> LightWindowBg
    }
    /**
     * Colour for fades, scrims and reduced-transparency bands over the page. Follows a
     * customized background (its visible colour) and otherwise equals [WindowBg].
     */
    val ChromeTint: Color @Composable get() = LocalAppSurfaceBackground.current?.chromeTint?.takeUnless { LocalEInkMode.current } ?: WindowBg
    val PageBg: Color @Composable get() = if (LocalLumiBackgroundPresent.current) Color.Transparent else WindowBg
    val CardBg: Color @Composable get() = cardBackground(LocalIsDarkTheme.current)
    internal @Composable fun cardBackground(dark: Boolean, scheme: androidx.compose.material3.ColorScheme = MaterialTheme.colorScheme): Color = when {
        LocalEInkMode.current -> Color.White
        LocalUseMaterial3Theme.current -> scheme.surfaceContainerLow
        dark -> DarkCardBg
        else -> LightCardBg
    }
    val TextPrimary: Color @Composable get() = if (LocalEInkMode.current) Color.Black else if (LocalUseMaterial3Theme.current) MaterialTheme.colorScheme.onBackground else if (LocalIsDarkTheme.current) DarkTextPrimary else LightTextPrimary
    val TextSecondary: Color @Composable get() = if (LocalEInkMode.current) Color(0xFF444444) else if (LocalUseMaterial3Theme.current) MaterialTheme.colorScheme.onSurfaceVariant else if (LocalIsDarkTheme.current) DarkTextSecondary else LightTextSecondary
    val BgGray: Color @Composable get() = if (LocalEInkMode.current) Color(0xFFF4F4F4) else if (LocalUseMaterial3Theme.current) MaterialTheme.colorScheme.surfaceVariant else if (LocalIsDarkTheme.current) DarkBgGray else LightBgGray
    val Divider: Color @Composable get() = if (LocalEInkMode.current) Color(0xFFBDBDBD) else if (LocalUseMaterial3Theme.current) MaterialTheme.colorScheme.outlineVariant else if (LocalIsDarkTheme.current) DarkDivider else LightDivider
}

// ─── 字阶 ───
object AppType {
    val Display = 32.sp
    val Title = 28.sp
    val Section = 20.sp
    // iOS-style intermediate steps; use these instead of literal sizes.
    val Headline = 17.sp
    val Body = 16.sp
    val Subhead = 15.sp
    val BodySmall = 14.sp
    val Footnote = 13.sp
    val Caption = 12.sp
    val Caption2 = 11.sp
    val Huge = 36.sp
}

// ─── 间距 ───
object AppSpace {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    // Horizontal page margin shared by large titles, cards and grouped lists.
    val page = 24.dp
}

// ─── 圆角 ───
object AppRadius {
    val sm = 8.dp
    // Softer card corners without turning compact controls into pills.
    val md = 14.dp
    val lg = 18.dp
    val xl = 22.dp
    val full = 999.dp
    val capsule = 28.dp
}
