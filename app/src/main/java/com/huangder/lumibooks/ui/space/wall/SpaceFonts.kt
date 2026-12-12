package com.huangder.lumibooks.ui.space.wall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.reader.rememberReaderSerifFontFamily
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.fangSongFamily

/** One font offered for wall text and notes; keys match the reader's built-in font keys. */
internal data class SpaceFontOption(val key: String, val label: String, val family: FontFamily)

internal const val SPACE_DEFAULT_FONT = "kaiti"

/** The reader's built-in fonts (system, serif, fangsong, kaiti), in the reader's order. */
@Composable
internal fun rememberSpaceFontOptions(): List<SpaceFontOption> {
    val system = stringResource(R.string.font_system)
    val serifLabel = stringResource(R.string.font_serif)
    val fangLabel = stringResource(R.string.font_fangsong)
    val kaiLabel = stringResource(R.string.font_kaiti)
    val serif = rememberReaderSerifFontFamily()
    val fang = fangSongFamily()
    return remember(system, serifLabel, fangLabel, kaiLabel, serif, fang) {
        listOf(
            SpaceFontOption("kaiti", kaiLabel, KaiTi),
            SpaceFontOption("system", system, FontFamily.Default),
            SpaceFontOption("serif", serifLabel, serif),
            SpaceFontOption("fangsong", fangLabel, fang)
        )
    }
}

/** Family for a stored font key; unknown keys fall back to the default (kaiti). */
@Composable
internal fun spaceFontFamily(key: String): FontFamily {
    val options = rememberSpaceFontOptions()
    return options.firstOrNull { it.key == key }?.family ?: KaiTi
}
