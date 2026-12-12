package com.huangder.lumibooks.ui.settings

import android.content.Intent
import android.content.Context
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
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.AppUiIconStyle
import com.huangder.lumibooks.data.sync.LocalNetworkAccessManager
import com.huangder.lumibooks.data.sync.WebdavAutoSyncScheduler
import com.huangder.lumibooks.ui.components.rememberLocalNetworkPermissionGate
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.MotionPreference
import com.huangder.lumibooks.ui.theme.rememberLiquidGlassCapability
import com.huangder.lumibooks.ui.theme.effectiveAppTheme
import com.huangder.lumibooks.util.LaunchThemeController
import com.huangder.lumibooks.domain.model.ReaderBar
import com.huangder.lumibooks.ui.reader.ReaderCustomization
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.huangder.lumibooks.ui.animation.finishWithPush

/**
 * 设置二级页面 — 统一 Activity
 *
 * 根据 intent extra "category" 渲染不同内容：
 * reading / display / goal / storage / third_party_services / mineru / about
 *
 * 过渡动画：继承系统默认（各 OEM 原生动画），不自定义。
 */
@AndroidEntryPoint
class DetailActivity : ComponentActivity() {
    companion object {
        internal fun createIntent(context: Context, category: String, targetSection: String? = null): Intent =
            Intent(context, DetailActivity::class.java)
                .putExtra("category", category)
                .apply { targetSection?.let { putExtra("target_section", it) } }
    }

    private var systemDarkMode by mutableStateOf(false)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.huangder.lumibooks.util.LocaleHelper.applyLanguage(newBase))
    }

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    @Inject
    lateinit var localNetworkAccessManager: LocalNetworkAccessManager

    @Inject
    lateinit var webdavAutoSyncScheduler: WebdavAutoSyncScheduler

    @Inject
    lateinit var webdavSyncLogStore: com.huangder.lumibooks.data.sync.WebdavSyncLogStore

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        systemDarkMode = resources.configuration.isNightModeEnabled()

        val category = intent.getStringExtra("category") ?: "about"
        val targetSection = intent.getStringExtra("target_section")
        val launchTheme = LaunchThemeController.themeSnapshot(this)

        setContent {
            val viewModel: SettingsViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsState()
            val predictiveBackEnabled by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val motionPreferenceValue by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val liquidGlassCapability = rememberLiquidGlassCapability(view = LocalView.current)
            val effectiveAppTheme = effectiveAppTheme(appTheme, liquidGlassCapability)
            val isDark = when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> systemDarkMode
            }

            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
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
                eInkMode = eInkMode,
                darkTheme = isDark,
                dynamicColor = effectiveAppTheme == "material3",
                appTheme = appTheme,
                appUiIconStyle = AppUiIconStyle.fromStoredValue(uiState.appUiIconStyle),
                lumiBackgroundScene = com.huangder.lumibooks.ui.theme.LumiBackgroundScene.SECONDARY,
                themePageGroup = com.huangder.lumibooks.ui.theme.AppPageGroup.SETTINGS,
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode,
                motionPreference = MotionPreference.fromStoredValue(motionPreferenceValue)
            ) {
                val requestLocalNetworkPermission = rememberLocalNetworkPermissionGate(
                    accessManager = localNetworkAccessManager,
                    onPermissionGranted = webdavAutoSyncScheduler::onLocalNetworkPermissionGranted
                )
                com.huangder.lumibooks.ui.components.ConfigurableActivityBack(
                    predictiveBackEnabled = predictiveBackEnabled,
                    onBack = { finishWithPush() }
                )
                Surface(modifier = Modifier.fillMaxSize(), color = com.huangder.lumibooks.ui.theme.AppColors.PageBg) {
                    val onBack = { finishWithPush() }

                    when (category) {
                        NOTICE_HISTORY_CATEGORY -> NoticeHistoryRoute(dataStoreManager, onBack)
                        WEBDAV_LOGS_CATEGORY -> WebdavLogRoute(webdavSyncLogStore, onBack)
                        "reading" -> DetailPage(
                            stringResource(R.string.title_reading_settings),
                            onBack,
                            targetSection = targetSection
                        ) { ReadingSettingsDetail(viewModel) }
                        "listening_preferences" -> DetailPage(
                            stringResource(R.string.settings_listening_preferences),
                            onBack,
                            targetSection = targetSection
                        ) { ListeningPreferencesDetail(viewModel) }
                        "selection_menu" -> SelectionMenuSettingsScreen(
                            settings = uiState.selectionMenuItems,
                            onChange = viewModel::saveSelectionMenuItems,
                            onBack = onBack
                        )
                        "floating_subtitle" -> DetailPage(stringResource(R.string.title_floating_subtitle_settings), onBack, targetSection) {
                            FloatingSubtitleSettingsDetail(viewModel)
                        }
                        "display" -> DetailPage(
                            stringResource(R.string.title_display),
                            onBack,
                            targetSection = targetSection
                        ) { DisplayDetail(viewModel) }
                        "visual_motion" -> DetailPage(
                            stringResource(R.string.settings_visual_motion),
                            onBack,
                            targetSection = targetSection
                        ) { VisualMotionDetail(viewModel) }
                        "icon_style" -> DetailPage(stringResource(R.string.icon_style_title), onBack) { AppIconStyleDetail(viewModel) }
                        "language" -> DetailPage(stringResource(R.string.title_language), onBack) { LanguageDetailScreen(viewModel) }
                        "goal" -> DetailPage(stringResource(R.string.title_reading_goal), onBack) { ReadingGoalDetail(viewModel) }
                        "privacy" -> PrivacySettingsRoute(onBack = onBack, targetSection = targetSection)
                        "archived_books" -> com.huangder.lumibooks.ui.privacy.ArchivedBooksRoute(onBack = onBack)
                        "storage" -> DetailPage(
                            title = stringResource(R.string.title_storage),
                            onBack = onBack,
                            targetSection = targetSection
                        ) {
                            StorageDetail(
                                viewModel = viewModel,
                                onOpenBooks = {
                                    startActivity(
                                        Intent(this@DetailActivity, DetailActivity::class.java)
                                            .putExtra("category", "storage_books")
                                    )
                                }
                            )
                        }
                        "storage_books" -> DetailPage(stringResource(R.string.storage_books), onBack) {
                            StorageBooksDetail(viewModel)
                        }
                        "backup" -> DetailPage(stringResource(R.string.title_backup), onBack, targetSection) { BackupRestoreDetail(viewModel) }
                        "third_party_services" -> DetailPage(stringResource(R.string.title_third_party_services), onBack) {
                            ThirdPartyServicesDetail(viewModel)
                        }
                        "local_dictionaries" -> DetailPage(stringResource(R.string.dictionary_title), onBack) {
                            com.huangder.lumibooks.dictionary.LocalDictionarySettings()
                        }
                        "ai_translation" -> DetailPage(stringResource(R.string.translation_title), onBack) { TranslationSettingsDetail() }
                        "mineru" -> DetailPage(stringResource(R.string.title_mineru), onBack) { MineruSettingsDetail(viewModel) }
                        "external_tts" -> DetailPage(stringResource(R.string.title_external_tts), onBack) {
                            ExternalTtsSettingsDetail(viewModel) {
                                startActivity(
                                    Intent(this@DetailActivity, DetailActivity::class.java)
                                        .putExtra("category", "external_tts_config")
                                )
                            }
                        }
                        "external_tts_config" -> DetailPage(stringResource(R.string.title_external_tts_configuration), onBack) {
                            ExternalTtsConfigurationDetail(viewModel, onSaved = onBack)
                        }
                        "webdav" -> DetailPage(stringResource(R.string.title_webdav), onBack, targetSection) {
                            WebdavSettingsDetail(
                                viewModel,
                                requestLocalNetworkPermission,
                                onOpenLogs = {
                                    startActivity(createIntent(this@DetailActivity, WEBDAV_LOGS_CATEGORY))
                                }
                            ) {
                                startActivity(
                                    Intent(this@DetailActivity, DetailActivity::class.java)
                                        .putExtra("category", "webdav_config")
                                )
                            }
                        }
                        "webdav_config" -> DetailPage(stringResource(R.string.title_webdav_configuration), onBack, targetSection) {
                            WebdavConfigurationDetail(
                                viewModel,
                                requestLocalNetworkPermission,
                                onSaved = onBack
                            )
                        }
                        "changelog" -> DetailPage(stringResource(R.string.title_changelog), onBack) {
                            ChangelogDetail(
                                spaceUnlocked = uiState.spaceHomeUnlocked,
                                onSpaceCode = viewModel::tryUnlockSpaceHome
                            )
                        }
                        ReaderCustomization.CATEGORY -> ReaderCustomizationOverview(
                            onOpen = { target ->
                                startActivity(
                                    ReaderCustomization.intent(this@DetailActivity, ReaderCustomization.kindFrom(intent), target)
                                )
                            },
                            onBack = onBack
                        )
                        ReaderCustomization.CATEGORY_TOP,
                        ReaderCustomization.CATEGORY_BOTTOM,
                        ReaderCustomization.CATEGORY_TAPS -> {
                            val controlSettings by viewModel.readerControlSettings.collectAsState()
                            // Wait for the stored value so an edit never starts from the defaults.
                            controlSettings?.let { loaded ->
                                if (category == ReaderCustomization.CATEGORY_TAPS) {
                                    ReaderTapZonesCustomizationScreen(loaded, viewModel::saveReaderControlSettings, onBack)
                                } else {
                                    ReaderBarCustomizationScreen(
                                        bar = if (category == ReaderCustomization.CATEGORY_TOP) ReaderBar.TOP else ReaderBar.BOTTOM,
                                        initialKind = ReaderCustomization.kindFrom(intent),
                                        settings = loaded,
                                        onChange = viewModel::saveReaderControlSettings,
                                        onBack = onBack
                                    )
                                }
                            }
                        }
                        RuleManagement.REPLACEMENT -> DetailPage(stringResource(R.string.rules_replacement), onBack) {
                            ReplacementRulesManagementDetail(viewModel)
                        }
                        RuleManagement.TOC -> DetailPage(stringResource(R.string.rules_toc), onBack) {
                            TxtTocRulesManagementDetail(viewModel)
                        }
                        RuleManagement.HIGHLIGHT -> HighlightRulesManagementPage(viewModel, onBack)
                        "highlight_color" -> DetailPage(stringResource(R.string.highlight_color_palette), onBack) {
                            HighlightColorDetail(viewModel)
                        }
                        else -> DetailPage(stringResource(R.string.title_about), onBack, targetSection) { AboutDetail(viewModel) }
                    }
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemDarkMode = newConfig.isNightModeEnabled()
    }

    private fun Configuration.isNightModeEnabled(): Boolean {
        return (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}
