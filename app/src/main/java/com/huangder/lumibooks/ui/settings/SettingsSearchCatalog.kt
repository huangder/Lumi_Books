package com.huangder.lumibooks.ui.settings

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.remote.RemoteSourceType
import com.huangder.lumibooks.dictionary.openDictionarySettings
import com.huangder.lumibooks.translation.openTranslationSettings
import com.huangder.lumibooks.ui.components.SettingsTileColors as Tile
import com.huangder.lumibooks.ui.home.remote.RemoteLibraryActivity
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.AppIcons.Tile as Icon
import com.huangder.lumibooks.ui.privacy.openArchivedBooks
import com.huangder.lumibooks.ui.reader.ReaderCustomization

internal val suggestedSettings = listOf(
    R.string.title_reading_settings, R.string.category_display,
    R.string.category_language, R.string.category_backup
)

internal fun settingsSearchRowKey(context: Context, @StringRes title: Int): String =
    "row-" + context.resources.getResourceEntryName(title)

internal fun settingsSearchCatalog(
    context: Context,
    showAccentColor: Boolean,
    showGlassControls: Boolean,
    showGlassHdr: Boolean,
    showWebdavSyncControls: Boolean,
    onEditNickname: () -> Unit,
    onSelectAvatar: () -> Boolean
): List<SettingsSearchEntry> = buildList {
    fun page(
        title: Int, category: String, icon: ImageVector, color: Color, pinyin: String,
        parent: SearchPage? = null, aliases: List<String> = emptyList()
    ): SearchPage {
        val result = SearchPage(title, category, icon, color, parent?.breadcrumb.orEmpty())
        add(result.entry(title, pinyin, aliases, result.path) {
            context.startActivity(DetailActivity.createIntent(context, category))
        })
        return result
    }

    fun SearchPage.row(title: Int, pinyin: String, vararg aliases: String) {
        add(entry(title, pinyin, aliases.toList()) {
            context.startActivity(DetailActivity.createIntent(context, category, settingsSearchRowKey(context, title)))
        })
    }

    fun SearchPage.section(title: Int, section: String, pinyin: String, vararg aliases: String) {
        add(entry(title, pinyin, aliases.toList()) {
            context.startActivity(DetailActivity.createIntent(context, category, section))
        })
    }

    fun SearchPage.action(title: Int, pinyin: String, vararg aliases: String, open: () -> Unit) {
        add(entry(title, pinyin, aliases.toList(), open = open))
    }

    fun entry(title: Int, icon: ImageVector, color: Color, pinyin: String, open: () -> Unit) {
        add(SearchPage(title, "", icon, color, emptyList()).entry(title, pinyin, path = emptyList(), open = open))
    }

    entry(R.string.edit_nickname, AppIcons.UserCircle, Tile.Gray, "xiu gai ni cheng | ni cheng", onEditNickname)
    add(SettingsSearchEntry(R.string.avatar, emptyList(), AppIcons.UserCircle, Tile.Gray, "tou xiang") { onOpened ->
        if (onSelectAvatar()) onOpened()
    })
    entry(R.string.authorized_folders_title, Icon.Folders, Tile.Blue, "shou quan wen jian jia") {
        context.startActivity(Intent(context, AuthorizedFoldersActivity::class.java))
    }
    page(R.string.notice_history_title, NOTICE_HISTORY_CATEGORY, Icon.About, Tile.Gray, "xiao xi li shi | gong gao")

    val reading = page(R.string.title_reading_settings, "reading", Icon.Reading, Tile.Orange, "yue du she zhi")
    reading.section(R.string.settings_section_reader_layout, "reading_layout", "pai ban yu fan ye")
    reading.row(R.string.default_reader_layout, "mo ren yue du pai ban")
    reading.row(R.string.label_reader_theme, "mo ren yue du zhu ti")
    reading.row(R.string.label_two_page_spread, "shuang ye yue du")
    reading.row(R.string.apply_to_body_only, "jin ying yong yu zheng wen")
    reading.row(R.string.reader_catalog_progress_scope, "mu lu jin du tiao | jin du tiao xing wei")
    reading.action(R.string.reader_theme_suite_settings_title, "yue du zhu ti", "阅读主题", "閱讀主題") {
        context.startActivity(Intent(context, ReaderSettingsPreviewActivity::class.java)
            .putExtra(ReaderSettingsPreviewActivity.EXTRA_MODE, ReaderSettingsPreviewActivity.MODE_THEMES))
    }
    reading.action(R.string.reader_page_animation_settings_title, "fan ye dong hua") {
        context.startActivity(Intent(context, ReaderSettingsPreviewActivity::class.java)
            .putExtra(ReaderSettingsPreviewActivity.EXTRA_MODE, ReaderSettingsPreviewActivity.MODE_ANIMATIONS))
    }
    if (ReaderCustomization.enabled) {
        val customization = page(
            R.string.reader_customization_title, ReaderCustomization.CATEGORY, Icon.Reading, Tile.Orange,
            "yue du qi zi ding yi", reading
        )
        customization.action(R.string.reader_custom_top_title, "ding bu gong ju lan") {
            context.startActivity(ReaderCustomization.intent(context, category = ReaderCustomization.CATEGORY_TOP))
        }
        customization.action(R.string.reader_custom_bottom_title, "di bu gong ju lan") {
            context.startActivity(ReaderCustomization.intent(context, category = ReaderCustomization.CATEGORY_BOTTOM))
        }
        customization.action(R.string.reader_custom_taps_title, "dian ji qu yu | dian an qu yu") {
            context.startActivity(ReaderCustomization.intent(context, category = ReaderCustomization.CATEGORY_TAPS))
        }
    }

    reading.section(R.string.settings_section_reader_selection, "reading_selection", "xuan qu yu pi zhu")
    reading.row(R.string.default_selection_range, "mo ren xuan qu fan wei")
    page(R.string.selection_menu_settings, "selection_menu", Icon.Reading, Tile.Orange, "xuan qu cai dan", reading)
    page(R.string.highlight_color_palette, "highlight_color", Icon.Reading, Tile.Orange, "gao liang yan se", reading)
    reading.section(R.string.settings_section_listening, "reading_listening", "ting shu")
    reading.row(R.string.tts_engine_selection, "ting shu yin qing | tts", "TTS")
    val listening = page(R.string.settings_listening_preferences, "listening_preferences", Icon.Reading, Tile.Orange, "ting shu pian hao", reading)
    listening.row(R.string.tts_allow_concurrent_playback, "yun xu bing fa bo fang")
    listening.row(R.string.tts_start_setting, "ting shu kai shi")
    listening.row(R.string.tts_listening_resume_setting, "yue du hui fu")
    listening.row(R.string.tts_exit_setting, "ting shu tui chu")
    val subtitle = page(R.string.title_floating_subtitle_settings, "floating_subtitle", Icon.Reading, Tile.Orange, "xuan fu zi mu", reading)
    subtitle.row(R.string.floating_subtitle_enabled, "qi yong xuan fu zi mu")
    subtitle.row(R.string.floating_subtitle_locked, "suo ding zi mu")
    subtitle.row(R.string.floating_subtitle_lyrics_style, "ge ci yang shi")
    subtitle.row(R.string.floating_subtitle_font_size, "zi mu zi hao | zi mu zi ti da xiao")
    subtitle.row(R.string.floating_subtitle_x_position, "zi mu shui ping wei zhi")
    subtitle.row(R.string.floating_subtitle_y_position, "zi mu chui zhi wei zhi")
    subtitle.row(R.string.floating_subtitle_background_opacity, "zi mu bei jing tou ming du")
    subtitle.row(R.string.floating_subtitle_corner_radius, "zi mu yuan jiao")
    subtitle.row(R.string.floating_subtitle_width, "zi mu kuan du")
    subtitle.row(R.string.floating_subtitle_height, "zi mu gao du")
    reading.section(R.string.rules_section, "reading_toc", "gui ze")
    page(R.string.rules_replacement, RuleManagement.REPLACEMENT, Icon.Reading, Tile.Orange, "ti huan gui ze", reading)
    page(R.string.rules_toc, RuleManagement.TOC, Icon.Reading, Tile.Orange, "mu lu gui ze", reading)
    page(R.string.rules_highlight, RuleManagement.HIGHLIGHT, Icon.Reading, Tile.Orange, "gao liang gui ze", reading)

    reading.section(R.string.external_import_title, "reading_import", "dao ru wai bu shu ji")
    reading.row(
        R.string.external_import_method, "dao ru fang shi | ji zhu ben ci xuan ze",
        context.getString(R.string.external_import_remember), context.getString(R.string.external_import_ask),
        "记住本次选择", "Remember my choice"
    )

    val display = page(R.string.category_display, "display", Icon.Display, Tile.Blue, "xian shi yu wai guan")
    display.section(R.string.settings_section_app_appearance, "display_appearance", "ying yong wai guan")
    display.row(R.string.label_app_theme, "ying yong zhu ti")
    if (showAccentColor) display.row(R.string.label_app_accent_color, "zhu ti se | qiang diao se")
    display.row(R.string.label_dark_mode, "shen se mo shi | an se mo shi | ye jian mo shi", "深色模式", "夜间模式", "夜間模式", "Dark mode")
    page(R.string.icon_style_title, "icon_style", Icon.Display, Tile.Blue, "ying yong tu biao", display)
    display.row(R.string.show_bottom_bar_labels, "xian shi di lan biao qian")
    display.row(R.string.animate_bottom_bar_icons, "dong tai tu biao | di lan dong hua", "底栏图标", "底欄圖示", "底栏动画", "Animated icons")
    display.row(R.string.app_ui_icon_style_title, "jie mian tu biao yang shi")
    display.section(R.string.settings_section_app_fonts, "display_fonts", "ying yong zi ti | zi ti")
    display.row(R.string.label_global_font, "quan ju zi ti | zi ti")
    display.row(
        R.string.label_app_font_size, "ruan jian zi hao | ying yong zi hao | zi ti da xiao | zi ti",
        "字体大小", "字體大小", "应用字号", "應用字號", "Font size"
    )
    display.section(R.string.settings_section_startup_bookshelf, "display_startup", "qi dong yu shu jia")
    display.row(R.string.label_startup_screen, "qi dong ye mian")
    display.row(R.string.space_haptics_enabled, "space chu gan fan kui", "震动", "振动", "震動", "振動", "haptics", "vibration")
    display.row(R.string.cover_reading_progress_enabled, "feng mian yue du jin du")
    display.row(R.string.label_splash_screen, "qi dong ping | kai ping dong hua")
    display.row(R.string.label_e_ink_mode, "mo shui ping mo shi | dian zi mo shui", "E Ink", "電子紙")
    val visual = page(R.string.settings_visual_motion, "visual_motion", Icon.Display, Tile.Blue, "shi jue yu dong xiao", display)
    if (showGlassControls) {
        visual.section(R.string.settings_section_glass, "visual_glass", "ye tai bo li", "Liquid Glass")
        visual.row(R.string.liquid_glass_style, "bo li feng ge")
        visual.row(R.string.liquid_glass_sampling_quality, "bo li cai yang zhi liang")
        visual.row(R.string.liquid_glass_transparency, "ye tai bo li tou ming du")
        if (showGlassHdr) visual.row(R.string.liquid_glass_hdr_highlight, "ye tai bo li gao guang | hdr")
    }
    visual.row(R.string.label_card_outlines, "ka pian lun kuo | ka pian bian kuang")
    visual.row(R.string.reduce_transparency_label, "jiang di tou ming du | jian shao tou ming du")
    visual.row(R.string.label_predictive_back, "yu ce xing fan hui | yu ce fan hui")
    visual.row(R.string.motion_preference_label, "dong xiao pian hao | jian shao dong tai xiao guo")
    visual.row(R.string.menu_animation_style_label, "cai dan dong hua")
    visual.row(R.string.book_open_transition_label, "da kai shu ji guo du | kai shu guo du")

    page(R.string.category_language, "language", Icon.Language, Tile.Gray, "yu yan", aliases = listOf("简体中文", "繁體中文", "Language"))
    val privacy = page(R.string.category_privacy, "privacy", Icon.Privacy, Tile.Indigo, "yin si")
    privacy.row(R.string.hidden_library_title, "yin cang shu ku")
    privacy.action(R.string.archived_books_title, "yi gui dang shu ji | gui dang") { openArchivedBooks(context) }

    val storage = page(R.string.category_storage, "storage", Icon.Storage, Tile.Green, "cun chu | chu cun")
    page(R.string.storage_books, "storage_books", Icon.Storage, Tile.Green, "shu ji cun chu", storage)
    storage.row(R.string.clear_cache, "qing chu huan cun | qing li huan cun")
    storage.row(R.string.external_tts_cache_limit, "ting shu huan cun shang xian")
    storage.row(R.string.clear_external_tts_cache, "qing chu ting shu huan cun | qing chu tts huan cun")
    storage.row(R.string.clear_all_data, "qing chu suo you shu ju")
    val backup = page(R.string.category_backup, "backup", Icon.Backup, Tile.Teal, "bei fen yu hui fu | bei fen yu huan yuan")
    backup.row(R.string.backup_contents_title, "bei fen nei rong | fen lei bei fen | 分类备份 | backup categories")
    backup.row(R.string.backup_data_action, "bei fen shu ju")
    backup.row(R.string.restore_data_action, "hui fu shu ju | huan yuan shu ju")
    backup.row(R.string.scheduled_backup, "ding shi ben di bei fen | zi dong bei fen | auto backup")

    val services = page(R.string.category_third_party_services, "third_party_services", Icon.Services, Tile.Cyan, "di san fang fu wu")
    services.action(R.string.dictionary_title, "ci dian | zi dian") { openDictionarySettings(context) }
    services.action(R.string.translation_title, "fan yi | ai fan yi") { openTranslationSettings(context) }
    page(R.string.category_mineru, "mineru", Icon.Services, Tile.Cyan, "mineru", services)
    val tts = page(R.string.category_external_tts, "external_tts", Icon.Services, Tile.Cyan, "di san fang ting shu | tts", services)
    page(R.string.title_external_tts_configuration, "external_tts_config", Icon.Services, Tile.Cyan, "tts pei zhi", tts)
    val webdav = page(
        R.string.category_webdav, "webdav", Icon.Services, Tile.Cyan, "webdav | yun tong bu", services,
        aliases = listOf("WebDAV", "同步", "Sync")
    )
    val webdavConfig = page(R.string.webdav_configure, "webdav_config", Icon.Services, Tile.Cyan, "webdav pei zhi", webdav)
    webdavConfig.row(R.string.webdav_server_url_label, "fu wu qi di zhi")
    webdavConfig.row(R.string.webdav_username_label, "webdav yong hu ming")
    webdavConfig.row(R.string.webdav_password_label, "webdav mi ma")
    webdavConfig.row(R.string.webdav_sync_path_hint, "tong bu lu jing")
    if (showWebdavSyncControls) {
        webdav.row(R.string.webdav_sync_mode_label, "tong bu mo shi")
        webdav.row(R.string.webdav_sync_content_title, "tong bu nei rong")
    }
    services.action(R.string.remote_library_opds_title, "opds | yuan cheng shu ku") {
        context.startActivity(RemoteLibraryActivity.createIntent(context, RemoteSourceType.OPDS, null))
    }
    services.action(R.string.remote_library_webdav_title, "webdav | yuan cheng shu ku") {
        context.startActivity(RemoteLibraryActivity.createIntent(context, RemoteSourceType.WEBDAV, null))
    }

    val about = page(R.string.category_about, "about", Icon.About, Tile.Gray, "guan yu")
    page(R.string.title_changelog, "changelog", Icon.About, Tile.Gray, "geng xin ri zhi", about)
    about.row(R.string.privacy_policy, "yin si zheng ce")
    about.row(R.string.terms_of_service, "fu wu tiao kuan")
    about.row(R.string.open_source_licenses, "kai yuan xu ke")
    entry(R.string.category_sponsor, Icon.Sponsor, Tile.Pink, "zan zhu") {
        context.startActivity(Intent(context, SponsorActivity::class.java))
    }
    entry(R.string.category_feedback, Icon.Feedback, Tile.Red, "fan kui") {
        context.startActivity(Intent(context, FeedbackActivity::class.java))
    }
}

private class SearchPage(
    val title: Int,
    val category: String,
    val icon: ImageVector,
    val color: Color,
    val path: List<Int>
) {
    val breadcrumb: List<Int> get() = path + title

    fun entry(
        title: Int,
        pinyin: String,
        aliases: List<String> = emptyList(),
        path: List<Int> = breadcrumb,
        open: () -> Unit
    ): SettingsSearchEntry = SettingsSearchEntry(title, path, icon, color, pinyin, aliases) { onOpened ->
        open()
        onOpened()
    }
}
