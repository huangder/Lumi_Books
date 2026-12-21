package com.huangder.lumibooks.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme

enum class NewFeature(private val key: String) {
    SETTINGS("settings"),
    SETTINGS_SEARCH("settings_search"),
    SPACE("space"),
    SPACE_PIN("space_pin"),
    SPACE_PHOTO("space_photo"),
    SPACE_EXPORT("space_export"),
    READER_CONTROLS("reader_controls"),
    CLEANUP("cleanup"),
    TOC("toc"),
    HIGHLIGHT_RULES("highlight_rules"),
    FOCUS("focus"),
    READER_BATTERY("reader_battery"),
    READER_STATUS_BAR("reader_status_bar"),
    CATALOG_PROGRESS("catalog_progress"),
    PUNCTUATION_WIDTH("punctuation_width"),
    PERSONAL_DICTIONARY("personal_dictionary"),
    MDX_IMPORT("mdx_import"),
    FOREIGN_LANGUAGE("foreign_language"),
    VOCABULARY("vocabulary"),
    TILE_BOOKSHELF("tile_bookshelf"),
    SPINE_POSE("spine_pose"),
    APP_THEME("app_theme"),
    ICON_STYLE("icon_style"),
    GLASS_QUALITY("glass_quality"),
    BOTTOM_BAR_LABELS("bottom_bar_labels"),
    BOOK_EXPORT("book_export"),
    NOTE_PHOTOS("note_photos"),
    IMPORT_METHOD("import_method"),
    BACKUP_SCHEDULE("backup_schedule"),
    BACKUP_SELECTION("backup_selection"),
    RELINK_BOOK("relink_book"),
    WEBDAV_CLEANUP("webdav_cleanup"),
    LISTENING_MINI_PLAYER("listening_mini_player"),
    LISTENING_HIGHLIGHT("listening_highlight"),
    LISTENING_PAUSE("listening_pause"),
    LISTENING_CONCURRENT("listening_concurrent"),
    JOURNAL_CALENDAR("journal_calendar"),
    UPDATE_CHANNEL("update_channel");

    internal val releaseKey: String get() = "$key.19"
}

internal class Discovery(context: Context) {
    private val prefs = context.getSharedPreferences("feature_tours", Context.MODE_PRIVATE)
    private var seen by mutableStateOf(prefs.getStringSet("seen", null).orEmpty().toSet())
    private val enabled = prefs.getBoolean("hints", true)

    fun unread(feature: NewFeature) = enabled && feature.releaseKey !in seen

    fun read(feature: NewFeature) {
        val key = feature.releaseKey
        if (key in seen) return
        seen = seen + key
        prefs.edit().putStringSet("seen", seen).apply()
    }

    companion object {
        private var instance: Discovery? = null
        fun get(context: Context) = instance ?: Discovery(context.applicationContext).also { instance = it }
    }
}

@Composable internal fun discovery() = Discovery.get(LocalContext.current)

@Composable
internal fun FeatureMark(feature: NewFeature, modifier: Modifier = Modifier, dot: Boolean = false) {
    if (discovery().unread(feature)) NewFeatureBadge(modifier, dot)
}

@Composable
internal fun NewFeatureBadge(modifier: Modifier = Modifier, dot: Boolean = false) {
    val label = stringResource(R.string.learn_new)
    val eink = LocalEInkMode.current
    if (dot) {
        Box(modifier.size(8.dp)
            .background(if (eink) AppColors.TextPrimary else Color(0xFFE34F58), CircleShape)
            .semantics { contentDescription = label })
    } else {
        val dark = LocalIsDarkTheme.current
        val background = if (eink) AppColors.BgGray else if (dark) Color(0xFF5F460D) else Color(0xFFFFEBAD)
        val ink = if (eink) AppColors.TextPrimary else if (dark) Color(0xFFFFDE69) else Color(0xFF735100)
        Text(
            label,
            color = ink,
            fontSize = AppType.Caption,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = modifier.padding(start = 6.dp)
                .background(background, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
