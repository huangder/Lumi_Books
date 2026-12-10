package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.ui.animation.finishWithPush

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.DEFAULT_APP_ACCENT_HEX
import com.huangder.lumibooks.ui.components.LiquidGlassDialogHost
import com.huangder.lumibooks.ui.components.ProvideLiquidGlassBackdrop
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.MotionPreference
import com.huangder.lumibooks.ui.theme.rememberLiquidGlassCapability
import com.huangder.lumibooks.ui.theme.effectiveAppTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * TXT 文件编辑页 — 独立 Activity。
 *
 * 编辑器包含平台 EditText。不要把它放进 layerBackdrop 捕获层：部分小米 Android 16
 * 设备会因此在 RenderThread 构造循环变换图，最终在 HWUI 中递归栈溢出。
 */
@AndroidEntryPoint
class TxtEditorActivity : ComponentActivity() {

    companion object {
        const val EXTRA_BOOK_ID = "bookId"
        const val EXTRA_CHAPTER_INDEX = "chapterIndex"
        const val EXTRA_CHAR_OFFSET = "charOffset"
        const val EXTRA_SOURCE_BYTE_OFFSET = "sourceByteOffset"
        const val EXTRA_REVEAL_READING_POSITION = "revealReadingPosition"
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.huangder.lumibooks.util.LocaleHelper.applyLanguage(newBase))
    }

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    private var systemDarkMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        systemDarkMode = resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

        val launchTheme = com.huangder.lumibooks.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = "lumi")
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = DEFAULT_APP_ACCENT_HEX)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = "system")
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = 0.55f)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = false)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = "system")
            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = false)
            val motionPreferenceValue by dataStoreManager.motionPreference.collectAsState(initial = "standard")
            val isDark = when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> systemDarkMode
            }
            val capability = rememberLiquidGlassCapability(eInkMode, LocalView.current)
            val resolvedAppTheme = effectiveAppTheme(appTheme, capability)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = com.huangder.lumibooks.util.LaunchThemeController.themeSnapshot(this).menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle
                .collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality
                .collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled
                .collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = com.huangder.lumibooks.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                darkTheme = isDark,
                dynamicColor = resolvedAppTheme == "material3",
                appTheme = resolvedAppTheme,
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled,
                eInkMode = eInkMode,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode,
                motionPreference = MotionPreference.fromStoredValue(motionPreferenceValue)
            ) {
                val editorBackdrop = rememberLayerBackdrop()
                val activeEditorBackdrop = editorBackdrop.takeIf { resolvedAppTheme == "liquid_glass" }
                Box(Modifier.fillMaxSize()) {
                    // Capture only a Compose underlay. Capturing the native EditText itself can
                    // create a recursive HWUI render graph on some Xiaomi Android 16 devices.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(AppColors.WindowBg)
                            .then(
                                activeEditorBackdrop?.let { Modifier.layerBackdrop(it) }
                                    ?: Modifier
                            )
                    )
                    LiquidGlassDialogHost(
                        modifier = Modifier.fillMaxSize(),
                        snapshotContent = true,
                        backdrop = activeEditorBackdrop
                    ) {
                        ProvideLiquidGlassBackdrop(activeEditorBackdrop) {
                            TxtEditorScreen(
                                backdrop = activeEditorBackdrop,
                                onNavigateBack = { saved, readingByteOffset ->
                                    if (saved) {
                                        setResult(Activity.RESULT_OK, android.content.Intent().apply {
                                            readingByteOffset?.let { putExtra(EXTRA_SOURCE_BYTE_OFFSET, it) }
                                        })
                                    }
                                    finishWithPush()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemDarkMode = newConfig.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
}
