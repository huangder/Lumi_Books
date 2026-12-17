package com.huangder.lumibooks.domain.model

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

data class ReaderThemeSettings(
    val backgroundSelection: String = ReaderThemeSuites.DAY_ID,
    val backgroundColorSelection: String = ReaderThemeSuites.DAY_ID,
    val backgroundImageOpacity: Float = 1f,
    val backgroundImageBlurDp: Float = 0f,
    val textColor: Int? = null,
    val fontSize: Float = 16f,
    val fontType: String = "system",
    val bodyFontWeight: Float = 400f,
    val lineHeight: Float = 1.5f,
    val letterSpacing: Float = 0f,
    val textAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL,
    val paragraphSpacing: Float = 2f,
    val firstLineIndent: Float = 2f,
    val marginLeft: Float = 38f,
    val marginRight: Float = 38f,
    val marginTop: Float = 64f,
    val marginBottom: Float = 64f,
    val cornerMargins: ReaderCornerMargins = ReaderCornerMargins(),
    /** Extra horizontal extension (dp, each side) of note highlights. */
    val highlightWidthDp: Float = 0f,
    /** Extra vertical extension (dp, top and bottom) of note highlights. */
    val highlightHeightDp: Float = 0f,
    /** Vertical shift (dp, positive = down) of note highlights. */
    val highlightOffsetYDp: Float = 0f,
    /** Stroke width (dp) of note underlines. */
    val underlineThicknessDp: Float = DEFAULT_UNDERLINE_THICKNESS_DP,
    /** Shift (dp, positive = away from text) of note underlines. */
    val underlineOffsetYDp: Float = 0f,
    /** An explicit 2 dp also overrides the book's paragraph spacing. */
    val paragraphSpacingEdited: Boolean = false
) {
    val publisherParagraphSpacingOverride: Float?
        get() = paragraphSpacing.takeIf { paragraphSpacingEdited || kotlin.math.abs(it - 2f) > 0.001f }

    companion object {
        const val DEFAULT_UNDERLINE_THICKNESS_DP = 1f
        val HIGHLIGHT_WIDTH_RANGE = -3f..8f
        val HIGHLIGHT_HEIGHT_RANGE = -4f..8f
        val HIGHLIGHT_OFFSET_Y_RANGE = -8f..8f
        val UNDERLINE_THICKNESS_RANGE = 0.5f..4f
        val UNDERLINE_OFFSET_Y_RANGE = -8f..8f

        val FONT_SIZE_RANGE = 12f..33f
        val LINE_HEIGHT_RANGE = 0.5f..2.5f
        val LETTER_SPACING_RANGE = -5f..10f

        const val MIN_MARGIN_DP = 0f
        const val MAX_HORIZONTAL_MARGIN_DP = 160f
        const val MAX_VERTICAL_MARGIN_DP = 400f

        val HORIZONTAL_MARGIN_RANGE = MIN_MARGIN_DP..MAX_HORIZONTAL_MARGIN_DP
        val VERTICAL_MARGIN_RANGE = MIN_MARGIN_DP..MAX_VERTICAL_MARGIN_DP
    }

    /** 高亮/划线几何回到默认值（重置排版时一并使用）。 */
    fun withDefaultAnnotationGeometry(): ReaderThemeSettings = copy(
        highlightWidthDp = 0f,
        highlightHeightDp = 0f,
        highlightOffsetYDp = 0f,
        underlineThicknessDp = DEFAULT_UNDERLINE_THICKNESS_DP,
        underlineOffsetYDp = 0f
    )
}

/** Which reader layout a set of typography/background settings belongs to. */
enum class ReaderLayoutTarget(val fontSizeRange: ClosedFloatingPointRange<Float>) {
    /** Reader layout (TXT and EPUB/MOBI reflow). */
    READER_LAYOUT(ReaderThemeSettings.FONT_SIZE_RANGE),

    /** Publisher layout (EPUB/MOBI book layout). */
    BOOK_LAYOUT(8f..ReaderThemeSettings.FONT_SIZE_RANGE.endInclusive)
}

data class ReaderThemeSuite(
    val id: String,
    val customName: String? = null,
    val settings: ReaderThemeSettings,
    val bookLayoutSettings: ReaderThemeSettings = settings,
    /** Optional light/dark overrides. Custom themes inherit light typography until dark is edited. */
    val lightSettings: ReaderThemeSettings? = null,
    val darkSettings: ReaderThemeSettings? = null,
    val darkMaskOpacity: Float = 0f,
    /** Publisher-layout overrides fall back to the existing shared layout settings. */
    val bookLayoutLightSettings: ReaderThemeSettings? = null,
    val bookLayoutDarkSettings: ReaderThemeSettings? = null
) {
    val isBuiltIn: Boolean get() = id in ReaderThemeSuites.BUILT_IN_IDS

    /**
     * 只在书籍原排版可用的内置套装（「原排版」）。阅读器排版会重排文字，
     * 谈不上"原书配色"，因此它不出现在阅读器排版的套装列表里。
     */
    val isBookLayoutOnly: Boolean get() = id == ReaderThemeSuites.PUBLISHER_ID

    fun settingsFor(layout: ReaderLayoutTarget): ReaderThemeSettings = when (layout) {
        ReaderLayoutTarget.READER_LAYOUT -> settings
        ReaderLayoutTarget.BOOK_LAYOUT -> bookLayoutSettings
    }

    fun withSettings(layout: ReaderLayoutTarget, updated: ReaderThemeSettings): ReaderThemeSuite =
        when (layout) {
            ReaderLayoutTarget.READER_LAYOUT -> copy(settings = updated)
            ReaderLayoutTarget.BOOK_LAYOUT -> copy(bookLayoutSettings = updated)
        }

    fun settingsFor(layout: ReaderLayoutTarget, dark: Boolean): ReaderThemeSettings {
        val base = settingsFor(layout)
        val light = when (layout) {
            ReaderLayoutTarget.READER_LAYOUT -> lightSettings
            ReaderLayoutTarget.BOOK_LAYOUT -> bookLayoutLightSettings
        } ?: base
        if (!dark) return light

        val darkOverride = when (layout) {
            ReaderLayoutTarget.READER_LAYOUT -> darkSettings
            ReaderLayoutTarget.BOOK_LAYOUT -> bookLayoutDarkSettings
        }
        return darkOverride ?: if (isBuiltIn) base else light.copy(
            // Image selections keep a separate paper color beneath the image.
            backgroundSelection = light.backgroundSelection.takeIf {
                it.startsWith("custom:") && it != light.backgroundColorSelection
            } ?: ReaderThemeSuites.NIGHT_ID,
            backgroundColorSelection = ReaderThemeSuites.NIGHT_ID,
            textColor = null
        )
    }

    fun withModeSettings(dark: Boolean, updated: ReaderThemeSettings): ReaderThemeSuite =
        if (dark) copy(darkSettings = updated) else copy(lightSettings = updated)

    fun withModeSettings(
        layout: ReaderLayoutTarget,
        dark: Boolean,
        updated: ReaderThemeSettings
    ): ReaderThemeSuite = when (layout) {
        ReaderLayoutTarget.READER_LAYOUT -> withModeSettings(dark, updated)
        ReaderLayoutTarget.BOOK_LAYOUT -> if (dark) copy(bookLayoutDarkSettings = updated)
            else copy(bookLayoutLightSettings = updated)
    }
}

data class ReaderThemeSuiteState(
    val suites: List<ReaderThemeSuite>,
    val activeSuiteId: String,
    /** 书籍原排版单独记一套活动套装，默认「原排版」。 */
    val activeBookLayoutSuiteId: String = ReaderThemeSuites.PUBLISHER_ID
) {
    fun activeSuiteIdFor(layout: ReaderLayoutTarget): String = when (layout) {
        ReaderLayoutTarget.READER_LAYOUT -> activeSuiteId
        ReaderLayoutTarget.BOOK_LAYOUT -> activeBookLayoutSuiteId
    }
}

object ReaderThemeSuites {
    const val DAY_ID = "day"
    const val NIGHT_ID = "night"
    const val SEPIA_ID = "sepia"
    const val GREEN_ID = "green"
    const val PUBLISHER_ID = "publisher"

    /** 真正参与"日间/夜间/羊皮纸/护眼绿"配色的主题 id。 */
    val THEME_IDS = listOf(DAY_ID, NIGHT_ID, SEPIA_ID, GREEN_ID)

    /** 内置套装的默认顺序：「原排版」排第一，用户一眼就能看到书籍原排版的默认配色。 */
    val BUILT_IN_IDS = listOf(PUBLISHER_ID) + THEME_IDS

    fun supportsLayout(suite: ReaderThemeSuite, layout: ReaderLayoutTarget): Boolean =
        layout != ReaderLayoutTarget.READER_LAYOUT || !suite.isBookLayoutOnly

    /** 纠正某个排版模式下的活动套装 id：套装不存在或不支持该模式时回落。 */
    fun resolveActiveId(
        suites: List<ReaderThemeSuite>,
        requestedId: String?,
        layout: ReaderLayoutTarget
    ): String {
        val fallback = when (layout) {
            ReaderLayoutTarget.READER_LAYOUT -> DAY_ID
            ReaderLayoutTarget.BOOK_LAYOUT -> PUBLISHER_ID
        }
        val requested = requestedId?.let { id -> suites.firstOrNull { it.id == id } }
        if (requested != null && supportsLayout(requested, layout)) return requested.id
        return suites.firstOrNull { it.id == fallback && supportsLayout(it, layout) }?.id
            ?: suites.firstOrNull { supportsLayout(it, layout) }?.id
            ?: fallback
    }

    fun defaults(): List<ReaderThemeSuite> = listOf(
        // 「原排版」：背景跟随书籍自身、文字颜色不覆盖（textColor = null），
        // 仅用于书籍原排版，且背景与文字颜色在界面上不可更改。默认排在最前面。
        ReaderThemeSuite(
            PUBLISHER_ID,
            settings = ReaderThemeSettings(),
            bookLayoutSettings = ReaderThemeSettings(
                backgroundSelection = PUBLISHER_ID,
                backgroundColorSelection = PUBLISHER_ID
            )
        ),
        ReaderThemeSuite(
            DAY_ID,
            settings = ReaderThemeSettings(
                backgroundSelection = DAY_ID,
                backgroundColorSelection = DAY_ID
            )
        ),
        ReaderThemeSuite(
            NIGHT_ID,
            settings = ReaderThemeSettings(
                backgroundSelection = NIGHT_ID,
                backgroundColorSelection = NIGHT_ID
            )
        ),
        ReaderThemeSuite(
            SEPIA_ID,
            settings = ReaderThemeSettings(
                backgroundSelection = SEPIA_ID,
                backgroundColorSelection = SEPIA_ID,
                fontType = "serif"
            ),
            bookLayoutSettings = ReaderThemeSettings(
                backgroundSelection = SEPIA_ID,
                backgroundColorSelection = SEPIA_ID
            )
        ),
        ReaderThemeSuite(
            GREEN_ID,
            settings = ReaderThemeSettings(
                backgroundSelection = GREEN_ID,
                backgroundColorSelection = GREEN_ID
            )
        ),
    )

    /** 把「原排版」挪到列表最前面（只用于升级时的一次性排序迁移）。 */
    fun withPublisherFirst(suites: List<ReaderThemeSuite>): List<ReaderThemeSuite> {
        val publisher = suites.firstOrNull { it.id == PUBLISHER_ID } ?: return suites
        if (suites.first().id == PUBLISHER_ID) return suites
        return listOf(publisher) + suites.filterNot { it.id == PUBLISHER_ID }
    }

    fun newCustom(id: String, name: String): ReaderThemeSuite = ReaderThemeSuite(
        id = id,
        customName = name.trim(),
        settings = ReaderThemeSettings()
    )

    fun fromLegacy(settings: ReaderThemeSettings): ReaderThemeSuiteState {
        val activeId = settings.backgroundSelection.takeIf { it in BUILT_IN_IDS } ?: DAY_ID
        return ReaderThemeSuiteState(
            suites = defaults().map { suite ->
                if (suite.id == activeId) {
                    suite.copy(
                        settings = settings,
                        bookLayoutSettings = settings,
                        lightSettings = settings,
                        darkSettings = settings
                    ).withPublisherFontForLegacySepia()
                } else {
                    suite
                }
            },
            activeSuiteId = activeId
        )
    }

    internal fun ReaderThemeSuite.withPublisherFontForLegacySepia(): ReaderThemeSuite =
        if (id == SEPIA_ID && bookLayoutSettings.fontType == "serif") {
            copy(bookLayoutSettings = bookLayoutSettings.copy(fontType = "system"))
        } else {
            this
        }

    fun normalized(suites: List<ReaderThemeSuite>): List<ReaderThemeSuite> {
        val seen = mutableSetOf<String>()
        val sanitized = suites.mapNotNull { suite ->
            if (suite.id.isBlank() || !seen.add(suite.id)) return@mapNotNull null
            when {
                suite.isBuiltIn -> suite.copy(
                    customName = null,
                    settings = suite.settings.sanitized(),
                    bookLayoutSettings = suite.bookLayoutSettings.sanitized(ReaderLayoutTarget.BOOK_LAYOUT),
                    lightSettings = suite.lightSettings?.sanitized(),
                    darkSettings = suite.darkSettings?.sanitized(),
                    bookLayoutLightSettings = suite.bookLayoutLightSettings?.sanitized(ReaderLayoutTarget.BOOK_LAYOUT),
                    bookLayoutDarkSettings = suite.bookLayoutDarkSettings?.sanitized(ReaderLayoutTarget.BOOK_LAYOUT),
                    darkMaskOpacity = suite.darkMaskOpacity.coerceIn(0f, 0.8f)
                )
                suite.customName.isNullOrBlank() -> null
                else -> suite.copy(
                    customName = suite.customName.trim(),
                    settings = suite.settings.sanitized(),
                    bookLayoutSettings = suite.bookLayoutSettings.sanitized(ReaderLayoutTarget.BOOK_LAYOUT),
                    lightSettings = suite.lightSettings?.sanitized(),
                    darkSettings = suite.darkSettings?.sanitized(),
                    bookLayoutLightSettings = suite.bookLayoutLightSettings?.sanitized(ReaderLayoutTarget.BOOK_LAYOUT),
                    bookLayoutDarkSettings = suite.bookLayoutDarkSettings?.sanitized(ReaderLayoutTarget.BOOK_LAYOUT),
                    darkMaskOpacity = suite.darkMaskOpacity.coerceIn(0f, 0.8f)
                )
            }
        }.toMutableList()

        defaults().forEach { defaultSuite ->
            if (sanitized.none { it.id == defaultSuite.id }) sanitized += defaultSuite
        }
        return sanitized
    }

    private fun ReaderThemeSettings.sanitized(layout: ReaderLayoutTarget = ReaderLayoutTarget.READER_LAYOUT) = copy(
        backgroundSelection = backgroundSelection.takeIf(String::isNotBlank) ?: DAY_ID,
        backgroundColorSelection = backgroundColorSelection.takeIf(String::isNotBlank) ?: DAY_ID,
        backgroundImageOpacity = backgroundImageOpacity.coerceIn(0f, 1f),
        backgroundImageBlurDp = backgroundImageBlurDp.coerceIn(0f, 40f),
        // Same limits as the theme sheet's sliders.
        fontSize = ((fontSize * 10f).roundToInt() / 10f).coerceIn(layout.fontSizeRange),
        fontType = fontType.takeIf(String::isNotBlank) ?: "system",
        bodyFontWeight = (bodyFontWeight * 10f).roundToInt().coerceIn(1000, 9000) / 10f,
        lineHeight = lineHeight.coerceIn(ReaderThemeSettings.LINE_HEIGHT_RANGE),
        letterSpacing = letterSpacing.coerceIn(ReaderThemeSettings.LETTER_SPACING_RANGE),
        paragraphSpacing = paragraphSpacing.coerceIn(0f, 30f),
        firstLineIndent = firstLineIndent.coerceIn(0f, 4f),
        marginLeft = marginLeft.coerceIn(ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE),
        marginRight = marginRight.coerceIn(ReaderThemeSettings.HORIZONTAL_MARGIN_RANGE),
        marginTop = marginTop.coerceIn(ReaderThemeSettings.VERTICAL_MARGIN_RANGE),
        marginBottom = marginBottom.coerceIn(ReaderThemeSettings.VERTICAL_MARGIN_RANGE),
        highlightWidthDp = highlightWidthDp.finiteOr(0f).coerceIn(ReaderThemeSettings.HIGHLIGHT_WIDTH_RANGE),
        highlightHeightDp = highlightHeightDp.finiteOr(0f).coerceIn(ReaderThemeSettings.HIGHLIGHT_HEIGHT_RANGE),
        highlightOffsetYDp = highlightOffsetYDp.finiteOr(0f).coerceIn(ReaderThemeSettings.HIGHLIGHT_OFFSET_Y_RANGE),
        underlineThicknessDp = underlineThicknessDp
            .finiteOr(ReaderThemeSettings.DEFAULT_UNDERLINE_THICKNESS_DP)
            .coerceIn(ReaderThemeSettings.UNDERLINE_THICKNESS_RANGE),
        underlineOffsetYDp = underlineOffsetYDp.finiteOr(0f).coerceIn(ReaderThemeSettings.UNDERLINE_OFFSET_Y_RANGE)
    )

    private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback
}

object ReaderThemeSuiteCodec {
    fun encode(suites: List<ReaderThemeSuite>): String {
        val array = JSONArray()
        ReaderThemeSuites.normalized(suites).forEach { suite ->
            array.put(suite.toJsonObject())
        }
        return array.toString()
    }

    /** Serializes exactly the requested suites for portable exports. */
    fun encodeExact(suites: List<ReaderThemeSuite>): String = JSONArray().apply {
        suites.forEach { put(it.toJsonObject()) }
    }.toString()

    fun decode(raw: String?): List<ReaderThemeSuite> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id")
                    val settings = item.optJSONObject("settings")?.toThemeSettings() ?: continue
                    // Older payloads only carry one set; the reader layout values
                    // start as the baseline for both layouts so nothing shifts on upgrade.
                    val bookLayoutSettings = item.optJSONObject("bookLayoutSettings")
                        ?.toThemeSettings()
                        ?: settings
                    val lightSettings = item.optJSONObject("light")?.toThemeSettings() ?: settings
                    val darkSettings = item.optJSONObject("dark")?.toThemeSettings()
                    if (id.isNotBlank()) {
                        add(
                            ReaderThemeSuite(
                                id = id,
                                customName = item.optString("name").takeIf(String::isNotBlank),
                                settings = settings,
                                bookLayoutSettings = bookLayoutSettings,
                                lightSettings = lightSettings,
                                darkSettings = darkSettings,
                                bookLayoutLightSettings = item.optJSONObject("bookLayoutLight")?.toThemeSettings(),
                                bookLayoutDarkSettings = item.optJSONObject("bookLayoutDark")?.toThemeSettings(),
                                darkMaskOpacity = item.optDouble("darkMaskOpacity", 0.0).toFloat()
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun ReaderThemeSettings.toJson() = JSONObject().apply {
        put("background", backgroundSelection)
        put("backgroundColor", backgroundColorSelection)
        put("backgroundImageOpacity", backgroundImageOpacity.toDouble())
        put("backgroundImageBlurDp", backgroundImageBlurDp.toDouble())
        textColor?.let { put("textColor", it) }
        put("fontSize", fontSize.toDouble())
        put("fontType", fontType)
        put("bodyFontWeight", bodyFontWeight.toDouble())
        put("lineHeight", lineHeight.toDouble())
        put("letterSpacing", letterSpacing.toDouble())
        put("textAlignment", textAlignment.key)
        put("paragraphSpacing", paragraphSpacing.toDouble())
        if (paragraphSpacingEdited) put("paragraphSpacingEdited", true)
        put("firstLineIndent", firstLineIndent.toDouble())
        put("marginLeft", marginLeft.toDouble())
        put("marginRight", marginRight.toDouble())
        put("marginTop", marginTop.toDouble())
        put("marginBottom", marginBottom.toDouble())
        put("cornerMargins", JSONObject().apply {
            cornerMargins.leftDp?.let { put("leftDp", it.toDouble()) }
            cornerMargins.rightDp?.let { put("rightDp", it.toDouble()) }
            cornerMargins.topDp?.let { put("topDp", it.toDouble()) }
            cornerMargins.bottomDp?.let { put("bottomDp", it.toDouble()) }
        })
        put("highlightWidthDp", highlightWidthDp.toDouble())
        put("highlightHeightDp", highlightHeightDp.toDouble())
        put("highlightOffsetYDp", highlightOffsetYDp.toDouble())
        put("underlineThicknessDp", underlineThicknessDp.toDouble())
        put("underlineOffsetYDp", underlineOffsetYDp.toDouble())
    }

    private fun ReaderThemeSuite.toJsonObject() = JSONObject().apply {
        put("id", id)
        customName?.let { put("name", it) }
        put("settings", settings.toJson())
        put("bookLayoutSettings", bookLayoutSettings.toJson())
        lightSettings?.let { put("light", it.toJson()) }
        darkSettings?.let { put("dark", it.toJson()) }
        bookLayoutLightSettings?.let { put("bookLayoutLight", it.toJson()) }
        bookLayoutDarkSettings?.let { put("bookLayoutDark", it.toJson()) }
        put("darkMaskOpacity", darkMaskOpacity.toDouble())
    }

    private fun JSONObject.toThemeSettings(): ReaderThemeSettings {
        val background = optString("background", ReaderThemeSuites.DAY_ID)
        return ReaderThemeSettings(
        backgroundSelection = background,
        backgroundColorSelection = optString(
            "backgroundColor",
            background.takeUnless { it.startsWith("custom:") } ?: ReaderThemeSuites.DAY_ID
        ),
        backgroundImageOpacity = optDouble("backgroundImageOpacity", 1.0).toFloat(),
        backgroundImageBlurDp = optDouble("backgroundImageBlurDp", 0.0).toFloat(),
        textColor = if (has("textColor") && !isNull("textColor")) optInt("textColor") else null,
        fontSize = optDouble("fontSize", 16.0).toFloat(),
        fontType = optString("fontType", "system"),
        bodyFontWeight = optDouble("bodyFontWeight", 400.0).toFloat(),
        lineHeight = optDouble("lineHeight", 1.5).toFloat(),
        letterSpacing = optDouble("letterSpacing", 0.0).toFloat(),
        textAlignment = ReaderTextAlignment.fromKey(optString("textAlignment")),
        paragraphSpacing = optDouble("paragraphSpacing", 2.0).toFloat(),
        paragraphSpacingEdited = optBoolean("paragraphSpacingEdited"),
        firstLineIndent = optDouble("firstLineIndent", 2.0).toFloat(),
        marginLeft = optDouble("marginLeft", 38.0).toFloat(),
        marginRight = optDouble("marginRight", 38.0).toFloat(),
        marginTop = optDouble("marginTop", 64.0).toFloat(),
        marginBottom = optDouble("marginBottom", 64.0).toFloat(),
        cornerMargins = optJSONObject("cornerMargins")?.let { margins ->
            fun optionalMargin(key: String): Float? =
                if (margins.has(key) && !margins.isNull(key)) margins.optDouble(key).toFloat() else null
            ReaderCornerMargins(
                leftDp = optionalMargin("leftDp"),
                rightDp = optionalMargin("rightDp"),
                topDp = optionalMargin("topDp"),
                bottomDp = optionalMargin("bottomDp")
            )
        } ?: ReaderCornerMargins(),
        highlightWidthDp = optDouble("highlightWidthDp", 0.0).toFloat(),
        highlightHeightDp = optDouble("highlightHeightDp", 0.0).toFloat(),
        highlightOffsetYDp = optDouble("highlightOffsetYDp", 0.0).toFloat(),
        underlineThicknessDp = optDouble(
            "underlineThicknessDp",
            ReaderThemeSettings.DEFAULT_UNDERLINE_THICKNESS_DP.toDouble()
        ).toFloat(),
        underlineOffsetYDp = optDouble("underlineOffsetYDp", 0.0).toFloat()
        )
    }
}

/** Portable, explicitly LUMI-owned theme bundle codec. */
object LumiThemeBundleCodec {
    const val FORMAT = "lumi-theme-bundle"
    const val VERSION = 1

    fun encode(suites: List<ReaderThemeSuite>): String = JSONObject().apply {
        put("format", FORMAT)
        put("formatVersion", VERSION)
        put("source", "LUMI")
        val portableSuites = suites.map { suite ->
            suite.copy(
                lightSettings = suite.lightSettings ?: suite.settings,
                darkSettings = suite.darkSettings ?: suite.settings.takeIf { suite.isBuiltIn }
            )
        }
        put("themes", JSONArray(ReaderThemeSuiteCodec.encodeExact(portableSuites)))
    }.toString()

    fun decode(raw: String): List<ReaderThemeSuite> {
        if (raw.trimStart().startsWith("[")) {
            val legacy = JSONArray(raw)
            require(legacy.length() > 0) { "Theme bundle is empty" }
            for (index in 0 until legacy.length()) {
                val theme = legacy.optJSONObject(index)
                    ?: throw IllegalArgumentException("Invalid legacy theme at index $index")
                require(theme.optString("id").isNotBlank()) { "Missing legacy theme id" }
                if (theme.has("darkMaskOpacity")) validateNumber(theme, "darkMaskOpacity", 0.0, 0.8, "theme")
                validateSettings(theme.optJSONObject("settings"), "settings")
                theme.optJSONObject("bookLayoutSettings")?.let { validateSettings(it, "bookLayoutSettings", ReaderLayoutTarget.BOOK_LAYOUT) }
                theme.optJSONObject("bookLayoutLight")?.let { validateSettings(it, "bookLayoutLight", ReaderLayoutTarget.BOOK_LAYOUT) }
                theme.optJSONObject("bookLayoutDark")?.let { validateSettings(it, "bookLayoutDark", ReaderLayoutTarget.BOOK_LAYOUT) }
            }
            val decodedLegacy = ReaderThemeSuiteCodec.decode(legacy.toString())
            require(decodedLegacy.size == legacy.length()) { "Invalid legacy theme bundle" }
            return decodedLegacy
        }
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "Unsupported theme format" }
        require(root.optInt("formatVersion", -1) == VERSION) { "Unsupported theme format version" }
        require(root.optString("source") == "LUMI") { "Not a LUMI theme bundle" }
        val themes = root.optJSONArray("themes")
            ?: throw IllegalArgumentException("Missing themes")
        require(themes.length() > 0) { "Theme bundle is empty" }
        val ids = mutableSetOf<String>()
        for (index in 0 until themes.length()) {
            val theme = themes.optJSONObject(index)
                ?: throw IllegalArgumentException("Invalid theme at index $index")
            val id = theme.optString("id").trim()
            require(id.isNotEmpty() && ids.add(id)) { "Invalid or duplicate theme id" }
            if (theme.has("darkMaskOpacity")) validateNumber(theme, "darkMaskOpacity", 0.0, 0.8, "theme")
            validateSettings(theme.optJSONObject("settings"), "settings")
            theme.optJSONObject("bookLayoutSettings")?.let { validateSettings(it, "bookLayoutSettings", ReaderLayoutTarget.BOOK_LAYOUT) }
            theme.optJSONObject("light")?.let { validateSettings(it, "light") }
            theme.optJSONObject("dark")?.let { validateSettings(it, "dark") }
            theme.optJSONObject("bookLayoutLight")?.let { validateSettings(it, "bookLayoutLight", ReaderLayoutTarget.BOOK_LAYOUT) }
            theme.optJSONObject("bookLayoutDark")?.let { validateSettings(it, "bookLayoutDark", ReaderLayoutTarget.BOOK_LAYOUT) }
        }
        val decoded = ReaderThemeSuiteCodec.decode(themes.toString())
        require(decoded.size == themes.length()) { "Invalid theme bundle" }
        return decoded
    }

    private fun validateSettings(
        settings: JSONObject?,
        label: String,
        layout: ReaderLayoutTarget = ReaderLayoutTarget.READER_LAYOUT
    ) {
        require(settings != null) { "Missing $label" }
        validateRequiredString(settings, "background", label)
        if (settings.has("backgroundColor")) validateOptionalString(settings, "backgroundColor", label)
        validateNumber(settings, "backgroundImageOpacity", 0.0, 1.0, label)
        validateNumber(settings, "backgroundImageBlurDp", 0.0, 40.0, label)
        validateColor(settings, label)
        validateNumber(settings, "fontSize", layout.fontSizeRange.start.toDouble(),
            layout.fontSizeRange.endInclusive.toDouble(), label)
        if (settings.has("fontType")) validateOptionalString(settings, "fontType", label)
        validateNumber(settings, "bodyFontWeight", 100.0, 900.0, label)
        validateNumber(settings, "lineHeight", ReaderThemeSettings.LINE_HEIGHT_RANGE.start.toDouble(),
            ReaderThemeSettings.LINE_HEIGHT_RANGE.endInclusive.toDouble(), label)
        validateNumber(settings, "letterSpacing", ReaderThemeSettings.LETTER_SPACING_RANGE.start.toDouble(),
            ReaderThemeSettings.LETTER_SPACING_RANGE.endInclusive.toDouble(), label)
        validateNumber(settings, "paragraphSpacing", 0.0, 30.0, label)
        validateNumber(settings, "firstLineIndent", 0.0, 4.0, label)
        validateNumber(settings, "marginLeft", 0.0, ReaderThemeSettings.MAX_HORIZONTAL_MARGIN_DP.toDouble(), label)
        validateNumber(settings, "marginRight", 0.0, ReaderThemeSettings.MAX_HORIZONTAL_MARGIN_DP.toDouble(), label)
        validateNumber(settings, "marginTop", 0.0, ReaderThemeSettings.MAX_VERTICAL_MARGIN_DP.toDouble(), label)
        validateNumber(settings, "marginBottom", 0.0, ReaderThemeSettings.MAX_VERTICAL_MARGIN_DP.toDouble(), label)
        validateRange(settings, "highlightWidthDp", ReaderThemeSettings.HIGHLIGHT_WIDTH_RANGE, label)
        validateRange(settings, "highlightHeightDp", ReaderThemeSettings.HIGHLIGHT_HEIGHT_RANGE, label)
        validateRange(settings, "highlightOffsetYDp", ReaderThemeSettings.HIGHLIGHT_OFFSET_Y_RANGE, label)
        validateRange(settings, "underlineThicknessDp", ReaderThemeSettings.UNDERLINE_THICKNESS_RANGE, label)
        validateRange(settings, "underlineOffsetYDp", ReaderThemeSettings.UNDERLINE_OFFSET_Y_RANGE, label)
        if (settings.has("cornerMargins")) {
            val margins = settings.optJSONObject("cornerMargins")
            require(margins != null) { "Invalid $label cornerMargins" }
            listOf("leftDp", "rightDp", "topDp", "bottomDp").forEach { key ->
                if (!margins.isNull(key)) {
                    val max = if (key == "leftDp" || key == "rightDp") {
                        ReaderThemeSettings.MAX_HORIZONTAL_MARGIN_DP
                    } else ReaderThemeSettings.MAX_VERTICAL_MARGIN_DP
                    validateNumber(margins, key, 0.0, max.toDouble(), "$label cornerMargins")
                }
            }
        }
    }

    private fun validateRequiredString(settings: JSONObject, key: String, label: String) {
        val value = settings.opt(key)
        require(value is String && value.isNotBlank()) { "Invalid $label $key" }
    }

    private fun validateOptionalString(settings: JSONObject, key: String, label: String) {
        val value = settings.opt(key)
        require(value is String && value.isNotBlank()) { "Invalid $label $key" }
    }

    private fun validateNumber(settings: JSONObject, key: String, min: Double, max: Double, label: String) {
        val value = settings.opt(key) ?: return
        require(value is Number && value.toDouble().isFinite() && value.toDouble() in min..max) {
            "Invalid $label $key"
        }
    }

    private fun validateRange(
        settings: JSONObject,
        key: String,
        range: ClosedFloatingPointRange<Float>,
        label: String
    ) = validateNumber(settings, key, range.start.toDouble(), range.endInclusive.toDouble(), label)

    private fun validateInteger(settings: JSONObject, key: String, min: Int, max: Int, label: String) {
        val value = settings.opt(key) ?: return
        require(value is Number && value.toDouble().isFinite() && value.toDouble() % 1.0 == 0.0 && value.toInt() in min..max) {
            "Invalid $label $key"
        }
    }

    private fun validateColor(settings: JSONObject, label: String) {
        if (!settings.has("textColor") || settings.isNull("textColor")) return
        val value = settings.opt("textColor")
        require(value is Number && value.toDouble().isFinite() && value.toDouble() % 1.0 == 0.0 &&
            value.toDouble() in Int.MIN_VALUE.toDouble()..0xFFFFFFFF.toDouble()) {
            "Invalid $label textColor"
        }
    }
}

fun normalizeReaderThemeSuiteName(name: String): String = name.trim()

fun readerThemeSuiteNameCodePointCount(name: String): Int =
    name.codePointCount(0, name.length)
