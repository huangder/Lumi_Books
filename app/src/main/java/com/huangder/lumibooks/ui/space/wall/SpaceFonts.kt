package com.huangder.lumibooks.ui.space.wall

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.reader.rememberReaderSerifFontFamily
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.fangSongFamily
import com.huangder.lumibooks.domain.model.CustomFontPreset
import com.huangder.lumibooks.ui.reader.engine.readerFileFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** One font offered for wall text and notes; keys match the reader's built-in font keys. */
internal data class SpaceFontOption(val key: String, val label: String, val family: FontFamily)

internal const val SPACE_DEFAULT_FONT = "kaiti"

private val LocalSpaceFonts = staticCompositionLocalOf<List<SpaceFontOption>> { emptyList() }

/** Resolve the reader's imported files once for the sheet, the wall and the export preview. */
@Composable
internal fun ProvideSpaceFonts(presets: List<CustomFontPreset>, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val extras by produceState(emptyList<SpaceFontOption>(), presets, context, context.resources.configuration.locales) {
        value = withContext(Dispatchers.IO) {
            presets.mapIndexedNotNull { index, preset ->
                val face = readerFileFont(File(preset.path)).resolve(400)?.typeface ?: return@mapIndexedNotNull null
                val name = preset.displayName(context.getString(R.string.custom_font_numbered_name, index + 1))
                SpaceFontOption(preset.fontTypeKey, name, FontFamily(face))
            }
        }
    }
    val system = stringResource(R.string.font_system)
    val serifLabel = stringResource(R.string.font_serif)
    val fangLabel = stringResource(R.string.font_fangsong)
    val kaiLabel = stringResource(R.string.space_font_wenkai)
    val serif = rememberReaderSerifFontFamily()
    val fang = fangSongFamily()
    val options = remember(system, serifLabel, fangLabel, kaiLabel, serif, fang, extras) {
        listOf(
            SpaceFontOption("kaiti", kaiLabel, KaiTi),
            SpaceFontOption("system", system, FontFamily.Default),
            SpaceFontOption("serif", serifLabel, serif),
            SpaceFontOption("fangsong", fangLabel, fang)
        ) + extras
    }
    CompositionLocalProvider(LocalSpaceFonts provides options, content = content)
}

@Composable
internal fun rememberSpaceFontOptions(): List<SpaceFontOption> = LocalSpaceFonts.current

/** Family for a stored font key; unknown keys fall back to the default (kaiti). */
@Composable
internal fun spaceFontFamily(key: String): FontFamily {
    val options = rememberSpaceFontOptions()
    return options.firstOrNull { it.key == key }?.family ?: KaiTi
}
