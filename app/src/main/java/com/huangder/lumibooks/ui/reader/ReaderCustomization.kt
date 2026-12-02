package com.huangder.lumibooks.ui.reader

import android.content.Context
import android.content.Intent
import com.huangder.lumibooks.BuildConfig
import com.huangder.lumibooks.domain.model.ReaderKind
import com.huangder.lumibooks.ui.settings.DetailActivity

/**
 * Switch for the customizable reader menu (top bar, bottom bar, tap zones).
 *
 * While disabled the entries are hidden and the reader keeps its built-in menu and tap handling,
 * ignoring any stored customization. This is the only place that decides it.
 */
internal object ReaderCustomization {
    val enabled: Boolean = BuildConfig.DEBUG

    const val CATEGORY = "reader_customization"
    const val CATEGORY_TOP = "reader_custom_top"
    const val CATEGORY_BOTTOM = "reader_custom_bottom"
    const val CATEGORY_TAPS = "reader_custom_taps"
    const val EXTRA_KIND = "reader_custom_kind"

    /** Overview page of the customization, opened on the tab of [kind]. */
    fun intent(context: Context, kind: ReaderKind? = null, category: String = CATEGORY): Intent =
        Intent(context, DetailActivity::class.java)
            .putExtra("category", category)
            .apply { kind?.let { putExtra(EXTRA_KIND, it.name) } }

    fun kindFrom(intent: Intent?): ReaderKind =
        intent?.getStringExtra(EXTRA_KIND)?.let { name -> ReaderKind.entries.firstOrNull { it.name == name } }
            ?: ReaderKind.TEXT
}
