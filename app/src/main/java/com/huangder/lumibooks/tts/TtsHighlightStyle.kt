package com.huangder.lumibooks.tts

internal data class TtsHighlightStyle(val lineBand: Boolean, val depth: Int = 0) {
    val focus get() = depth > 0
    val base get() = if (lineBand) LINE_BAND else TEXT
    val stored get() = (if (lineBand) "LINE_BAND" else "TEXT") + if (focus) ":$depth" else ""

    companion object {
        val TEXT = TtsHighlightStyle(false)
        val LINE_BAND = TtsHighlightStyle(true)
        fun decode(value: String?): TtsHighlightStyle {
            if (value == null) return TEXT
            if (value.startsWith("FOCUS_")) {
                val old = value.substringAfter('_').toIntOrNull() ?: 3
                return TEXT.copy(depth = (old - 1).coerceIn(1, 4))
            }
            return TtsHighlightStyle(value.substringBefore(':') == "LINE_BAND",
                value.substringAfter(':', "0").toIntOrNull()?.coerceIn(0, 4) ?: 0)
        }
    }
}
