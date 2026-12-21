package com.huangder.lumibooks.ui.settings

import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.AppFontSize
import com.huangder.lumibooks.domain.model.DEFAULT_APP_ACCENT_HEX
import com.huangder.lumibooks.domain.model.AppIconStyle
import com.huangder.lumibooks.domain.model.AppUiIconStyle
import com.huangder.lumibooks.domain.model.BookOpenTransition
import com.huangder.lumibooks.domain.model.LiquidGlassStyle
import com.huangder.lumibooks.domain.model.LiquidGlassSamplingQuality
import com.huangder.lumibooks.domain.model.SelectionMenuSettings

/** 单本书的文件大小明细 */
data class BookSizeItem(
    val bookId: String,
    val title: String,
    val format: String,     // "EPUB" / "PDF" / "TXT"
    val sizeBytes: Long
)

/** 存储空间分解数据 */
data class StorageInfo(
    val dictionarySizeBytes: Long = 0,
    val isCalculating: Boolean = true,
    val appSizeBytes: Long = 0,
    val cacheSizeBytes: Long = 0,
    val booksSizeBytes: Long = 0,
    val coversSizeBytes: Long = 0,
    val externalTtsCacheSizeBytes: Long = 0,
    val externalTtsCacheLimitMb: Int = com.huangder.lumibooks.tts.ExternalTtsConfig.DEFAULT_AUDIO_CACHE_LIMIT_MB,
    val bookDetails: List<BookSizeItem> = emptyList(),
    /** Files of hidden books; shown only as「其他」so the overview never names them. */
    val otherSizeBytes: Long = 0
)

/**
 * 更新检查结果（用于 UI 展示）
 */
data class UpdateCheckDisplay(
    val hasAppUpdate: Boolean = false,
    val isForceUpdate: Boolean = false,
    val appVersion: String = "",
    val latestVersionCode: Long = 0L,
    val releaseUrl: String = "",
    val updateTitle: String = "",
    val updateMessage: String = "",
    val changelog: String = "",
    val isBeta: Boolean = false,
    val channel: com.huangder.lumibooks.util.UpdateChecker.Channel =
        com.huangder.lumibooks.util.UpdateChecker.Channel.STABLE,
    val hasTermsUpdate: Boolean = false,
    val termsVersion: Int = 0,
    val hasPrivacyUpdate: Boolean = false,
    val privacyVersion: Int = 0,
    val isChecking: Boolean = false,
    val isNetworkError: Boolean = false,
    // 控制 Dialog 显示
    val showAppUpdateDialog: Boolean = false,
    val showPolicyUpdateDialog: Boolean = false,
    // 已接受的版本（用于 UI 回写）
    val acceptedTermsVersion: Int = 0,
    val acceptedPrivacyVersion: Int = 0
)

data class SettingsUiState(
    // 个人信息
    val avatarUri: String? = null,
    val nickname: String = "",

    // 阅读设置
    val defaultRenderMode: com.huangder.lumibooks.util.epub.EpubRenderMode =
        com.huangder.lumibooks.util.epub.EpubRenderMode.DEFAULT,
    val selectionMenuItems: SelectionMenuSettings = SelectionMenuSettings(),
    val longPressSelectionRange: com.huangder.lumibooks.domain.model.LongPressSelectionRange =
        com.huangder.lumibooks.domain.model.LongPressSelectionRange.DEFAULT,
    val fontSize: Float = 16f,
    val lineHeight: Float = 1.5f,
    val letterSpacing: Float = 0f,
    val fontType: String = "system",
    val marginHoriz: Float = 38f,
    val marginVert: Float = 64f,

    // 显示与外观
    val appIconStyle: String = AppIconStyle.LUMI_2.storedValue,
    val showBottomBarLabels: Boolean = DataStoreManager.DEFAULT_SHOW_BOTTOM_BAR_LABELS,
    val animateBottomBarIcons: Boolean = DataStoreManager.DEFAULT_ANIMATE_BOTTOM_BAR_ICONS,
    val appUiIconStyle: String = AppUiIconStyle.DEFAULT.storedValue,
    val appTheme: String = "lumi",         // "lumi" / "material3" / "liquid_glass" / "lumi_chan"
    val lumiEasterEggUnlocked: Boolean = false,
    val startupScreen: String = DataStoreManager.DEFAULT_STARTUP_SCREEN,
    val appAccentColor: String = DEFAULT_APP_ACCENT_HEX,
    val appFontSize: AppFontSize = AppFontSize.STANDARD,
    val globalFontMode: String = "system", // "default" / "system"
    val reduceTransparencyEnabled: Boolean = false,
    val liquidGlassSamplingQuality: LiquidGlassSamplingQuality = LiquidGlassSamplingQuality.BALANCED,
    val liquidGlassStyle: LiquidGlassStyle = LiquidGlassStyle.DEFAULT,
    val liquidGlassTransparency: Float = 0.55f,
    val liquidGlassHdrHighlightEnabled: Boolean = false,
    val cardOutlinesEnabled: Boolean = false,
    val darkMode: String = "system",       // "system" / "light" / "dark"
    val motionPreference: String = "standard", // "standard" / "fast" / "reduced"
    val menuAnimationStyle: String = com.huangder.lumibooks.domain.model.MenuAnimationStyle.LIQUID.storedValue,
    val entranceAnimationsEnabled: Boolean = true,
    val bookOpenTransition: String = BookOpenTransition.HERO.storedValue, // "hero" / "loading_page"
    val coverReadingProgressEnabled: Boolean = false,
    val spaceHomeEnabled: Boolean = true,
    val spaceHapticsEnabled: Boolean = true,
    val eInkModeEnabled: Boolean = false,
    val twoPageSpreadEnabled: Boolean = true,
    val predictiveBackEnabled: Boolean = true,
    val splashEnabled: Boolean = true,
    val readerTheme: String = "day",       // "day" / "night" / "sepia" / "green"

    // MinerU 第三方云解析
    val mineruMode: String = "disabled",   // "disabled" / "agent" / "precise"
    val mineruConsentVersion: Int = 0,
    val mineruHasToken: Boolean = false,

    // 外部 TTS 听书
    val externalTtsSettings: com.huangder.lumibooks.tts.ExternalTtsSettings = com.huangder.lumibooks.tts.ExternalTtsSettings(),
    val externalTtsHasToken: Boolean = false,
    val externalTtsSettingsLoaded: Boolean = false,
    val ttsStartChoice: com.huangder.lumibooks.tts.TtsStartChoice? = null,
    val ttsAllowConcurrentPlayback: Boolean = false,
    val ttsContinueOnReaderExit: Boolean? = null,
    val ttsReaderResumeChoice: com.huangder.lumibooks.tts.TtsReaderResumeChoice? = null,
    val ttsProviderSelection: com.huangder.lumibooks.tts.TtsProviderSelection =
        com.huangder.lumibooks.tts.TtsProviderSelection.SystemDefault,
    val installedTtsEngines: List<com.huangder.lumibooks.tts.InstalledTtsEngine> = emptyList(),
    val mineruManualImporting: Boolean = false,

    // 语言
    val appLanguage: String = "system",    // "system" / "zh-CN" / "zh-TW" / "zh-HK" / "zh-MO" / "ko" / "ja" / "en"

    // 阅读目标
    val dailyGoal: Int = 30,               // 分钟

    // 存储
    val storageInfo: StorageInfo = StorageInfo(),

    // 备份恢复
    val backupStatus: String = "",     // 操作状态提示
    val backupFailed: Boolean = false,
    val isProcessing: Boolean = false, // 是否正在执行备份/恢复

    // WebDAV 同步
    val webdavConfig: com.huangder.lumibooks.domain.model.WebdavConfig = com.huangder.lumibooks.domain.model.WebdavConfig(),
    val webdavHasToken: Boolean = false,
    val isWebdavSyncing: Boolean = false,
    val webdavSyncResult: String = "",
    val webdavSyncSucceeded: Boolean = true,
    val webdavTesting: Boolean = false,
    val webdavTestResult: String = "",
    val webdavTestSucceeded: Boolean = true,

    // 检查更新
    val updateCheck: UpdateCheckDisplay = UpdateCheckDisplay(),

    // 阅读设置扩展
    val customHighlightColors: List<String> = emptyList(),
    val customHighlightPalettes: List<com.huangder.lumibooks.domain.model.HighlightPalette> = emptyList(),
    val activeHighlightPaletteId: String? = null,
    val floatingSubtitleSettings: com.huangder.lumibooks.tts.FloatingSubtitleSettings =
        com.huangder.lumibooks.tts.FloatingSubtitleSettings(),
    val bodyFontWeight: Float = 400f,
    val applyToBodyOnly: Boolean = false
)
