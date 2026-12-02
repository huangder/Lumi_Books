package com.huangder.lumibooks.ui.reader

import android.webkit.WebView
import com.huangder.lumibooks.ui.reader.engine.ReaderGlossStyle
import com.huangder.lumibooks.vocabulary.GlossIndex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Locale

/**
 * Hands foreign-language glosses to the publisher-layout WebViews. Newly loaded chapters pick
 * the current script up in their configure call; live pages are updated when it changes.
 * Only one reader is open at a time, so a process-wide holder is sufficient.
 */
internal object ReaderGlossBridge {
    const val CLEAR_SCRIPT = "window.LumiReader&&window.LumiReader.setGlosses&&window.LumiReader.setGlosses(null,null);"

    private val mutableScript = MutableStateFlow(CLEAR_SCRIPT)
    val script: StateFlow<String> = mutableScript.asStateFlow()

    private var lastStyle: ReaderGlossStyle? = null
    private var lastIndex: GlossIndex? = null
    private var lastDensity = 0f

    fun update(style: ReaderGlossStyle, index: GlossIndex, density: Float) {
        if (style == lastStyle && index === lastIndex && density == lastDensity) return
        lastStyle = style
        lastIndex = index
        lastDensity = density
        mutableScript.value = buildScript(style, index, density)
    }

    fun apply(view: WebView) = view.evaluateJavascript(script.value, null)

    internal fun buildScript(style: ReaderGlossStyle, index: GlossIndex, density: Float): String {
        if (style.bandPx <= 0f || index.isEmpty || density <= 0f) return CLEAR_SCRIPT
        val forms = JSONObject()
        index.forms.forEach { (form, gloss) -> forms.put(form, gloss) }
        val alpha = ((style.color ushr 24) and 0xFF) / 255f
        val color = String.format(Locale.ROOT, "rgba(%d,%d,%d,%.3f)",
            (style.color shr 16) and 0xFF, (style.color shr 8) and 0xFF, style.color and 0xFF, alpha)
        val css = JSONObject()
            .put("bandPx", (style.bandPx / density).toDouble())
            .put("fontPx", (style.textSizePx / density).toDouble())
            .put("gapPx", (style.gapPx / density).toDouble())
            .put("color", color)
        return "window.LumiReader&&window.LumiReader.setGlosses&&window.LumiReader.setGlosses($forms,$css);"
    }
}
