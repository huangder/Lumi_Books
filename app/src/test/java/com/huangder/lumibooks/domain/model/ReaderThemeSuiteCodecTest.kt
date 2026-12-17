package com.huangder.lumibooks.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderThemeSuiteCodecTest {
    @Test
    fun smallFontsArePreservedOnlyInBookLayout() {
        val tiny = ReaderThemeSettings(fontSize = 7f)
        val suite = ReaderThemeSuite(
            id = "small-font", customName = "Small font", settings = tiny, lightSettings = tiny,
            bookLayoutSettings = tiny, bookLayoutLightSettings = tiny.copy(fontSize = 9.5f),
            bookLayoutDarkSettings = tiny
        )
        val normalized = ReaderThemeSuites.normalized(listOf(suite)).first { it.id == suite.id }
        assertEquals(12f, normalized.settings.fontSize)
        assertEquals(8f, normalized.bookLayoutSettings.fontSize)
        assertEquals(9.5f, normalized.bookLayoutLightSettings?.fontSize)
        assertEquals(8f, normalized.bookLayoutDarkSettings?.fontSize)
        val saved = ReaderThemeSuiteCodec.encode(listOf(normalized))
        assertEquals(normalized, ReaderThemeSuiteCodec.decode(saved).first { it.id == suite.id })
        val bundle = LumiThemeBundleCodec.encode(listOf(normalized))
        assertEquals(normalized, LumiThemeBundleCodec.decode(bundle).single())
    }

    @Test
    fun largerFontSizesSurviveThemePersistenceAndPortableExport() {
        val settings = ReaderThemeSettings(fontSize = 33f)
        val suite = ReaderThemeSuite(id = "large-font", customName = "Large font", settings = settings,
            lightSettings = settings.copy(fontSize = 32.3f), darkSettings = settings)
        assertEquals(suite, ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encodeExact(listOf(suite))).single())
        assertEquals(suite, LumiThemeBundleCodec.decode(LumiThemeBundleCodec.encode(listOf(suite))).single())
        val clamped = ReaderThemeSuites.normalized(ReaderThemeSuites.defaults() +
            suite.copy(settings = settings.copy(fontSize = 40f)))
            .first { it.id == suite.id }
        assertEquals(33f, clamped.settings.fontSize)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            LumiThemeBundleCodec.decode("""[{"id":"bad-font","settings":{"background":"day","fontSize":33.1}}]""")
        }
    }

    @Test
    fun cornerMarginsSurvivePersistenceAndPortableExportInEveryMode() {
        val settings = ReaderThemeSettings(cornerMargins = ReaderCornerMargins(0f, null, 35f, 45f))
        val suite = ReaderThemeSuite(
            id = "corner-margins", customName = "Margins", settings = settings,
            lightSettings = settings.copy(cornerMargins = ReaderCornerMargins(topDp = 80f)),
            darkSettings = settings.copy(cornerMargins = ReaderCornerMargins(bottomDp = 90f)),
            bookLayoutSettings = settings.copy(cornerMargins = ReaderCornerMargins(leftDp = 120f))
        )
        assertEquals(suite, ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encodeExact(listOf(suite))).single())
        assertEquals(suite, LumiThemeBundleCodec.decode(LumiThemeBundleCodec.encode(listOf(suite))).single())
        val legacy = ReaderThemeSuiteCodec.decode("""[{"id":"day","settings":{"background":"day"}}]""").single()
        assertEquals(ReaderCornerMargins(), legacy.settings.cornerMargins)
        assertEquals(38f, legacy.settings.cornerMargins.resolvedLeftDp(legacy.settings.marginLeft))
    }

    @Test(expected = IllegalArgumentException::class)
    fun portableBundleRejectsInvalidCornerMargin() {
        LumiThemeBundleCodec.decode("""[{"id":"bad","settings":{"background":"day","cornerMargins":{"leftDp":161}}}]""")
    }

    @Test
    fun compressedSpacingSurvivesThemeSaveAndReloadForEveryMode() {
        val spacing = ReaderThemeSettings(lineHeight = 0.5f, letterSpacing = -5f)
        val suite = ReaderThemeSuite(
            id = "custom-spacing",
            customName = "Compressed",
            settings = spacing,
            bookLayoutSettings = spacing.copy(lineHeight = 0.8f, letterSpacing = -2f),
            lightSettings = spacing.copy(lineHeight = 0.7f),
            darkSettings = spacing.copy(letterSpacing = -1f)
        )

        val restored = ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encode(listOf(suite)))
            .first { it.id == suite.id }

        assertEquals(suite, restored)
        assertEquals(suite, LumiThemeBundleCodec.decode(LumiThemeBundleCodec.encode(listOf(suite))).single())
    }

    @Test
    fun spacingLimitsApplyToEveryThemeVariantAndPortableImport() {
        val tooLow = ReaderThemeSettings(lineHeight = 0f, letterSpacing = -6f)
        val tooHigh = ReaderThemeSettings(lineHeight = 3f, letterSpacing = 11f)
        val normalized = ReaderThemeSuites.normalized(listOf(ReaderThemeSuite(
            id = "spacing-limits", customName = "Spacing limits", settings = tooLow, bookLayoutSettings = tooHigh,
            lightSettings = tooLow, darkSettings = tooHigh
        ))).first { it.id == "spacing-limits" }
        listOf(normalized.settings, normalized.lightSettings!!).forEach {
            assertEquals(0.5f, it.lineHeight)
            assertEquals(-5f, it.letterSpacing)
        }
        listOf(normalized.bookLayoutSettings, normalized.darkSettings!!).forEach {
            assertEquals(2.5f, it.lineHeight)
            assertEquals(10f, it.letterSpacing)
        }
        assertEquals(normalized, LumiThemeBundleCodec.decode(
            LumiThemeBundleCodec.encode(listOf(normalized))).single())
        listOf("lineHeight" to 0.49, "lineHeight" to 2.51,
            "letterSpacing" to -5.01, "letterSpacing" to 10.01).forEach { (key, value) ->
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                LumiThemeBundleCodec.decode("""[{"id":"bad","settings":{"background":"day","$key":$value}}]""")
            }
        }
    }

    @Test
    fun v1ThemeDecodesWithNewDefaults() {
        val raw = """[{"id":"day","settings":{"background":"day","fontSize":18,"fontType":"serif"}}]"""

        val suite = ReaderThemeSuiteCodec.decode(raw).single()
        val settings = suite.settings

        assertEquals("day", settings.backgroundColorSelection)
        assertEquals(1f, settings.backgroundImageOpacity)
        assertEquals(0f, settings.backgroundImageBlurDp)
        assertEquals(400f, settings.bodyFontWeight)
        assertEquals(0f, suite.darkMaskOpacity)
        assertNull(settings.textColor)
    }

    @Test
    fun fractionalTypographyAndSuiteMaskRoundTripAndClamp() {
        val suite = ReaderThemeSuite(
            id = "dimmed", customName = "Dimmed",
            settings = ReaderThemeSettings(fontSize = 18.3f, bodyFontWeight = 425.7f),
            lightSettings = ReaderThemeSettings(fontSize = 18.3f, bodyFontWeight = 425.7f),
            darkSettings = ReaderThemeSettings(fontSize = 18.3f, bodyFontWeight = 425.7f),
            darkMaskOpacity = 0.73f
        )

        val restored = ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encodeExact(listOf(suite))).single()
        assertEquals(suite, restored)
        assertEquals(suite, LumiThemeBundleCodec.decode(LumiThemeBundleCodec.encode(listOf(suite))).single())

        val normalized = ReaderThemeSuites.normalized(listOf(suite.copy(
            settings = suite.settings.copy(fontSize = 18.36f, bodyFontWeight = 425.76f),
            darkMaskOpacity = 0.95f
        ))).first { it.id == suite.id }
        assertEquals(18.4f, normalized.settings.fontSize)
        assertEquals(425.8f, normalized.settings.bodyFontWeight)
        assertEquals(0.8f, normalized.darkMaskOpacity)
    }

    @Test(expected = IllegalArgumentException::class)
    fun portableBundleRejectsMaskAboveEightyPercent() {
        LumiThemeBundleCodec.decode("""[{"id":"bad-mask","darkMaskOpacity":0.81,"settings":{"background":"day"}}]""")
    }

    @Test
    fun imageSettingsAndFontWeightRoundTripIndependently() {
        val suites = listOf(
            ReaderThemeSuite(
                id = "custom-a",
                customName = "A",
                settings = ReaderThemeSettings(
                    backgroundSelection = "custom:image",
                    backgroundColorSelection = "sepia",
                    backgroundImageOpacity = 0.35f,
                    backgroundImageBlurDp = 24f,
                    bodyFontWeight = 700f
                )
            ),
            ReaderThemeSuite(
                id = "custom-b",
                customName = "B",
                settings = ReaderThemeSettings(bodyFontWeight = 300f)
            )
        )

        val decoded = ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encode(suites))

        assertEquals(0.35f, decoded[0].settings.backgroundImageOpacity)
        assertEquals(24f, decoded[0].settings.backgroundImageBlurDp)
        assertEquals("sepia", decoded[0].settings.backgroundColorSelection)
        assertEquals(700f, decoded[0].settings.bodyFontWeight)
        assertEquals(300f, decoded[1].settings.bodyFontWeight)
    }

    @Test
    fun normalizationClampsImageParametersAndFontWeight() {
        val suite = ReaderThemeSuite(
            id = "custom",
            customName = "Custom",
            settings = ReaderThemeSettings(
                backgroundImageOpacity = 2f,
                backgroundImageBlurDp = -4f,
                bodyFontWeight = 1200f
            )
        )

        val settings = ReaderThemeSuites.normalized(listOf(suite)).first().settings

        assertEquals(1f, settings.backgroundImageOpacity)
        assertEquals(0f, settings.backgroundImageBlurDp)
        assertEquals(900f, settings.bodyFontWeight)
    }

    @Test
    fun bookLayoutSettingsRoundTripIndependently() {
        val suites = listOf(
            ReaderThemeSuite(
                id = "day",
                settings = ReaderThemeSettings(marginLeft = 38f, fontSize = 16f),
                bookLayoutSettings = ReaderThemeSettings(marginLeft = 12f, fontSize = 22f)
            )
        )

        val decoded = ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encode(suites))
            .first { it.id == "day" }

        assertEquals(38f, decoded.settings.marginLeft)
        assertEquals(16f, decoded.settings.fontSize)
        assertEquals(12f, decoded.bookLayoutSettings.marginLeft)
        assertEquals(22f, decoded.bookLayoutSettings.fontSize)
    }

    @Test
    fun legacyPayloadCopiesSingleSettingsToBothLayouts() {
        val raw =
            """[{"id":"day","settings":{"background":"sepia","fontSize":19,"marginLeft":24}}]"""

        val suite = ReaderThemeSuiteCodec.decode(raw).single()

        assertEquals(19f, suite.settings.fontSize)
        assertEquals(19f, suite.bookLayoutSettings.fontSize)
        assertEquals(24f, suite.bookLayoutSettings.marginLeft)
        assertEquals(suite.settings, suite.bookLayoutSettings)
    }

    @Test
    fun normalizationClampsBothLayouts() {
        val suite = ReaderThemeSuite(
            id = "custom",
            customName = "Custom",
            settings = ReaderThemeSettings(marginLeft = 200f, marginTop = 500f),
            bookLayoutSettings = ReaderThemeSettings(
                marginRight = 200f,
                marginBottom = 500f,
                fontSize = 2f
            )
        )

        val normalized = ReaderThemeSuites.normalized(listOf(suite)).first { it.id == "custom" }

        assertEquals(160f, normalized.settings.marginLeft)
        assertEquals(400f, normalized.settings.marginTop)
        assertEquals(160f, normalized.bookLayoutSettings.marginRight)
        assertEquals(400f, normalized.bookLayoutSettings.marginBottom)
        assertEquals(8f, normalized.bookLayoutSettings.fontSize)
    }

    @Test
    fun settingsForAndWithSettingsTargetTheRequestedLayout() {
        val suite = ReaderThemeSuites.defaults().first { it.id == ReaderThemeSuites.SEPIA_ID }
        val bookSettings = suite.settingsFor(ReaderLayoutTarget.BOOK_LAYOUT).copy(marginLeft = 8f)

        val updated = suite.withSettings(ReaderLayoutTarget.BOOK_LAYOUT, bookSettings)

        assertEquals("serif", suite.settingsFor(ReaderLayoutTarget.READER_LAYOUT).fontType)
        assertEquals("system", suite.settingsFor(ReaderLayoutTarget.BOOK_LAYOUT).fontType)
        assertEquals(ReaderThemeSuites.SEPIA_ID, bookSettings.backgroundSelection)
        assertEquals(ReaderThemeSuites.SEPIA_ID, bookSettings.backgroundColorSelection)
        assertEquals(8f, updated.bookLayoutSettings.marginLeft)
        assertEquals(suite.settings, updated.settings)
    }

    @Test
    fun legacySepiaMigrationRestoresPublisherFontAndPreservesCustomFonts() {
        val legacy = ReaderThemeSettings(
            backgroundSelection = ReaderThemeSuites.SEPIA_ID,
            backgroundColorSelection = ReaderThemeSuites.SEPIA_ID,
            fontType = "serif",
            fontSize = 23f
        )
        val migrated = ReaderThemeSuites.fromLegacy(legacy).suites
            .first { it.id == ReaderThemeSuites.SEPIA_ID }
        assertEquals(legacy, migrated.settings)
        assertEquals(legacy.copy(fontType = "system"), migrated.bookLayoutSettings)

        val custom = legacy.copy(fontType = "custom:my-font")
        val customized = ReaderThemeSuites.fromLegacy(custom).suites
            .first { it.id == ReaderThemeSuites.SEPIA_ID }
        assertEquals(custom, customized.settings)
        assertEquals(custom, customized.bookLayoutSettings)
    }

    @Test
    fun normalizationAlwaysKeepsThePublisherSuite() {
        val normalized = ReaderThemeSuites.normalized(
            listOf(ReaderThemeSuite(id = "custom", customName = "Custom", settings = ReaderThemeSettings()))
        )

        val publisher = normalized.first { it.id == ReaderThemeSuites.PUBLISHER_ID }
        assertEquals(true, publisher.isBookLayoutOnly)
        assertEquals(ReaderThemeSuites.PUBLISHER_ID, publisher.bookLayoutSettings.backgroundSelection)
        assertNull(publisher.bookLayoutSettings.textColor)
    }

    @Test
    fun publisherSuiteIsNotSelectableForReaderLayout() {
        val suites = ReaderThemeSuites.defaults()
        val publisher = suites.first { it.id == ReaderThemeSuites.PUBLISHER_ID }

        assertEquals(false, ReaderThemeSuites.supportsLayout(publisher, ReaderLayoutTarget.READER_LAYOUT))
        assertEquals(true, ReaderThemeSuites.supportsLayout(publisher, ReaderLayoutTarget.BOOK_LAYOUT))
    }

    @Test
    fun activeSuiteFallsBackPerLayout() {
        val suites = ReaderThemeSuites.normalized(
            ReaderThemeSuites.defaults() + ReaderThemeSuite(
                id = "custom",
                customName = "Custom",
                settings = ReaderThemeSettings(),
                bookLayoutSettings = ReaderThemeSettings(textColor = 0xFF112233.toInt())
            )
        )

        // 阅读器排版不接受「原排版」，回落到日间。
        assertEquals(
            ReaderThemeSuites.DAY_ID,
            ReaderThemeSuites.resolveActiveId(suites, ReaderThemeSuites.PUBLISHER_ID, ReaderLayoutTarget.READER_LAYOUT)
        )
        // 书籍原排版默认「原排版」，也能选中自定义套装。
        assertEquals(
            ReaderThemeSuites.PUBLISHER_ID,
            ReaderThemeSuites.resolveActiveId(suites, null, ReaderLayoutTarget.BOOK_LAYOUT)
        )
        assertEquals(
            "custom",
            ReaderThemeSuites.resolveActiveId(suites, "custom", ReaderLayoutTarget.BOOK_LAYOUT)
        )
        // 不存在的 id 同样回落。
        assertEquals(
            ReaderThemeSuites.PUBLISHER_ID,
            ReaderThemeSuites.resolveActiveId(suites, "missing", ReaderLayoutTarget.BOOK_LAYOUT)
        )
    }

    @Test
    fun stateResolvesActiveSuitePerLayout() {
        val state = ReaderThemeSuiteState(
            suites = ReaderThemeSuites.defaults(),
            activeSuiteId = ReaderThemeSuites.NIGHT_ID,
            activeBookLayoutSuiteId = ReaderThemeSuites.PUBLISHER_ID
        )

        assertEquals(ReaderThemeSuites.NIGHT_ID, state.activeSuiteIdFor(ReaderLayoutTarget.READER_LAYOUT))
        assertEquals(
            ReaderThemeSuites.PUBLISHER_ID,
            state.activeSuiteIdFor(ReaderLayoutTarget.BOOK_LAYOUT)
        )
    }

    @Test
    fun uneditedCustomDarkModeFollowsLightTypographyThroughPersistenceAndExport() {
        for (layout in ReaderLayoutTarget.entries) {
            val light = ReaderThemeSettings(
                backgroundSelection = ReaderThemeSuites.SEPIA_ID,
                backgroundColorSelection = ReaderThemeSuites.SEPIA_ID,
                textColor = 0xFF202020.toInt(),
                fontType = "serif",
                fontSize = 24f,
                paragraphSpacing = 12f,
                lineHeight = 1.8f,
                marginLeft = 27f
            )
            val suite = ReaderThemeSuites.newCustom("focus", "Focus").withModeSettings(layout, false, light)
            val expectedDark = light.copy(
                backgroundSelection = ReaderThemeSuites.NIGHT_ID,
                backgroundColorSelection = ReaderThemeSuites.NIGHT_ID,
                textColor = null
            )
            for (decoded in listOf(
                ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encodeExact(listOf(suite))).single(),
                LumiThemeBundleCodec.decode(LumiThemeBundleCodec.encode(listOf(suite))).single()
            )) {
                assertEquals(expectedDark, decoded.settingsFor(layout, true))
                val editedLight = light.copy(paragraphSpacing = 18f)
                assertEquals(expectedDark.copy(paragraphSpacing = 18f),
                    decoded.withModeSettings(layout, false, editedLight).settingsFor(layout, true))
                val editedDark = expectedDark.copy(fontSize = 19f)
                assertEquals(editedDark, decoded.withModeSettings(layout, true, editedDark)
                    .withModeSettings(layout, false, editedLight).settingsFor(layout, true))
            }
        }
    }

    @Test
    fun publisherParagraphSpacingDistinguishesTheDefaultFromAnExplicitTwoDp() {
        val suite = ReaderThemeSuites.newCustom("focus", "Focus")
        val layout = ReaderLayoutTarget.BOOK_LAYOUT
        val defaults = suite.settingsFor(layout, false)
        assertNull(defaults.publisherParagraphSpacingOverride)
        for (spacing in listOf(0f, 2f, 8f, 24f)) {
            val edited = defaults.copy(paragraphSpacing = spacing, paragraphSpacingEdited = true)
            val updated = suite.withModeSettings(layout, false, edited)
            val saved = ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encodeExact(listOf(updated))).single()
            assertEquals(spacing, saved.settingsFor(layout, false).publisherParagraphSpacingOverride)
            assertEquals(spacing, saved.settingsFor(layout, true).publisherParagraphSpacingOverride)
        }
        assertEquals(12f, defaults.copy(paragraphSpacing = 12f).publisherParagraphSpacingOverride)
    }

    @Test
    fun lumiBundleRoundTripsLightAndDarkSettings() {
        val suite = ReaderThemeSuites.newCustom("focus", "Focus").copy(
            lightSettings = ReaderThemeSettings(textColor = 0xFF111111.toInt(), marginLeft = 20f),
            darkSettings = ReaderThemeSettings(textColor = 0xFFEEEEEE.toInt(), marginLeft = 12f)
        )
        val decoded = LumiThemeBundleCodec.decode(LumiThemeBundleCodec.encode(listOf(suite))).single()
        assertEquals(0xFF111111.toInt(), decoded.settingsFor(ReaderLayoutTarget.READER_LAYOUT, false).textColor)
        assertEquals(0xFFEEEEEE.toInt(), decoded.settingsFor(ReaderLayoutTarget.READER_LAYOUT, true).textColor)
        assertEquals(12f, decoded.settingsFor(ReaderLayoutTarget.READER_LAYOUT, true).marginLeft)
    }

    @Test(expected = IllegalArgumentException::class)
    fun lumiBundleRejectsUnknownVersion() {
        LumiThemeBundleCodec.decode("{\"format\":\"lumi-theme-bundle\",\"formatVersion\":99,\"source\":\"LUMI\",\"themes\":[]}")
    }

    @Test fun publisherLayoutModesRoundTripWithoutChangingReaderModes() {
        val suite = ReaderThemeSuites.defaults().first { it.id == ReaderThemeSuites.SEPIA_ID }
        val light = suite.bookLayoutSettings.copy(fontSize = 19f, backgroundSelection = "custom:paper")
        val dark = suite.bookLayoutSettings.copy(fontSize = 24f, marginLeft = 12f, textColor = 0xFFEEDDCC.toInt())
        val edited = suite.withModeSettings(ReaderLayoutTarget.BOOK_LAYOUT, false, light)
            .withModeSettings(ReaderLayoutTarget.BOOK_LAYOUT, true, dark)
        for (decoded in listOf(
            ReaderThemeSuiteCodec.decode(ReaderThemeSuiteCodec.encode(listOf(edited))).first { it.id == suite.id },
            LumiThemeBundleCodec.decode(LumiThemeBundleCodec.encode(listOf(edited))).single()
        )) {
            assertEquals(light, decoded.settingsFor(ReaderLayoutTarget.BOOK_LAYOUT, false))
            assertEquals(dark, decoded.settingsFor(ReaderLayoutTarget.BOOK_LAYOUT, true))
            assertEquals(suite.settings, decoded.settingsFor(ReaderLayoutTarget.READER_LAYOUT, false))
            assertEquals(suite.settings, decoded.settingsFor(ReaderLayoutTarget.READER_LAYOUT, true))
            assertEquals(suite.bookLayoutSettings, decoded.bookLayoutSettings)
        }
    }

    @Test fun legacyCustomThemeInheritsPublisherTypographyAndKeepsSavedReaderDarkMode() {
        val suite = ReaderThemeSuiteCodec.decode(
            """[{"id":"legacy","settings":{"background":"day","fontSize":18},"dark":{"background":"night","fontSize":24},"bookLayoutSettings":{"background":"sepia","fontSize":21}}]"""
        ).single()
        assertEquals(suite.bookLayoutSettings, suite.settingsFor(ReaderLayoutTarget.BOOK_LAYOUT, false))
        assertEquals(suite.bookLayoutSettings.copy(backgroundSelection = ReaderThemeSuites.NIGHT_ID,
            backgroundColorSelection = ReaderThemeSuites.NIGHT_ID),
            suite.settingsFor(ReaderLayoutTarget.BOOK_LAYOUT, true))
        val edited = suite.withModeSettings(ReaderLayoutTarget.BOOK_LAYOUT, true,
            suite.bookLayoutSettings.copy(fontSize = 25f))
        assertEquals(21f, edited.settingsFor(ReaderLayoutTarget.BOOK_LAYOUT, false).fontSize)
        assertEquals(25f, edited.settingsFor(ReaderLayoutTarget.BOOK_LAYOUT, true).fontSize)
        assertEquals(24f, edited.settingsFor(ReaderLayoutTarget.READER_LAYOUT, true).fontSize)
    }

    @Test(expected = IllegalArgumentException::class)
    fun lumiBundleRejectsInvalidColorAndDoesNotDecodePartialTheme() {
        LumiThemeBundleCodec.decode(
            """{"format":"lumi-theme-bundle","formatVersion":1,"source":"LUMI","themes":[{"id":"bad","settings":{"background":"day","textColor":"#fff","marginLeft":20}}]}"""
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun lumiBundleRejectsOutOfRangeMargin() {
        LumiThemeBundleCodec.decode(
            """{"format":"lumi-theme-bundle","formatVersion":1,"source":"LUMI","themes":[{"id":"bad","settings":{"background":"day","marginLeft":161}}]}"""
        )
    }

    @Test
    fun lumiBundleAcceptsLegacyArrayAndIgnoresUnknownFields() {
        val decoded = LumiThemeBundleCodec.decode(
            """[{"id":"legacy","name":"Legacy","settings":{"background":"day","fontSize":18,"futureField":true}}]"""
        )
        assertEquals("legacy", decoded.single().id)
        assertEquals(18f, decoded.single().settings.fontSize)
    }
}
