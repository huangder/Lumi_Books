package com.huangder.lumibooks.ui.bookshelf

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import com.huangder.lumibooks.MainActivity
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.DEFAULT_APP_ACCENT_HEX
import com.huangder.lumibooks.ui.components.ConfigurableActivityBack
import com.huangder.lumibooks.ui.components.LiquidGlassDialogHost
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.rememberLiquidGlassCapability
import com.huangder.lumibooks.ui.theme.effectiveAppTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.huangder.lumibooks.ui.animation.finishWithPush

@AndroidEntryPoint
class BookshelfCategoryBooksActivity : ComponentActivity() {
    private var systemDarkMode by mutableStateOf(false)

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.huangder.lumibooks.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        systemDarkMode = resources.configuration.isNightModeEnabled()
        val target = intent.toCategoryTarget() ?: run {
            finish()
            return
        }

        val launchTheme = com.huangder.lumibooks.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val coverReadingProgressEnabled by dataStoreManager.coverReadingProgressEnabled.collectAsState(initial = false)
            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBackEnabled by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInkMode) false else when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> systemDarkMode
            }
            val capability = rememberLiquidGlassCapability(eInkMode, LocalView.current)
            val effectiveTheme = effectiveAppTheme(appTheme, capability)

            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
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
                motionPreference = com.huangder.lumibooks.ui.theme.MotionPreference.fromStoredValue(motion),
                darkTheme = isDark,
                dynamicColor = effectiveTheme == "material3",
                appTheme = appTheme,
                coverReadingProgressEnabled = coverReadingProgressEnabled,
                lumiBackgroundScene = com.huangder.lumibooks.ui.theme.LumiBackgroundScene.SECONDARY,
                themePageGroup = com.huangder.lumibooks.ui.theme.AppPageGroup.LIBRARY,
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled && !eInkMode,
                eInkMode = eInkMode,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode
            ) {
                ConfigurableActivityBack(
                    predictiveBackEnabled = predictiveBackEnabled,
                    onBack = { finishWithPush() }
                )
                Surface(modifier = Modifier.fillMaxSize(), color = AppColors.PageBg) {
                    LiquidGlassDialogHost(modifier = Modifier.fillMaxSize()) {
                        BookshelfCategoryBooksRoute(
                            selectedTarget = target,
                            onBack = { finishWithPush() },
                            onOpenBook = { book ->
                                startActivity(
                                    Intent(this@BookshelfCategoryBooksActivity, MainActivity::class.java)
                                        .putExtra(MainActivity.EXTRA_OPEN_BOOK_ID, book.id)
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemDarkMode = newConfig.isNightModeEnabled()
    }

    private fun Configuration.isNightModeEnabled(): Boolean =
        (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    companion object {
        private const val EXTRA_KIND = "bookshelf_category_kind"
        private const val EXTRA_TITLE = "bookshelf_category_title"
        private const val EXTRA_TAG_ID = "bookshelf_category_tag_id"
        private const val EXTRA_FOLDER_ID = "bookshelf_category_folder_id"

        internal fun createIntent(context: Context, target: BookshelfCategoryTarget): Intent {
            val kind = when (target) {
                is BookshelfCategoryTarget.All -> "all"
                is BookshelfCategoryTarget.EpubMobi -> "epub_mobi"
                is BookshelfCategoryTarget.Pdf -> "pdf"
                is BookshelfCategoryTarget.Txt -> "txt"
                is BookshelfCategoryTarget.Markdown -> "markdown"
                is BookshelfCategoryTarget.Comic -> "cbz"
                is BookshelfCategoryTarget.Favorites -> "favorites"
                is BookshelfCategoryTarget.Tag -> "tag"
                is BookshelfCategoryTarget.Folder -> "folder"
            }
            return Intent(context, BookshelfCategoryBooksActivity::class.java)
                .putExtra(EXTRA_KIND, kind)
                .putExtra(EXTRA_TITLE, target.title)
                .apply {
                    if (target is BookshelfCategoryTarget.Tag) {
                        putExtra(EXTRA_TAG_ID, target.id)
                    }
                    if (target is BookshelfCategoryTarget.Folder) {
                        putExtra(EXTRA_FOLDER_ID, target.id)
                    }
                }
        }

        private fun Intent.toCategoryTarget(): BookshelfCategoryTarget? {
            val title = getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: return null
            return when (getStringExtra(EXTRA_KIND)) {
                "all" -> BookshelfCategoryTarget.All(title)
                "epub_mobi" -> BookshelfCategoryTarget.EpubMobi(title)
                "pdf" -> BookshelfCategoryTarget.Pdf(title)
                "txt" -> BookshelfCategoryTarget.Txt(title)
                "markdown" -> BookshelfCategoryTarget.Markdown(title)
                "cbz" -> BookshelfCategoryTarget.Comic(title)
                "favorites" -> BookshelfCategoryTarget.Favorites(title)
                "tag" -> getStringExtra(EXTRA_TAG_ID)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { BookshelfCategoryTarget.Tag(it, title) }
                "folder" -> getStringExtra(EXTRA_FOLDER_ID)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { BookshelfCategoryTarget.Folder(it, title) }
                else -> null
            }
        }
    }
}
