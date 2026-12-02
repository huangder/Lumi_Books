package com.huangder.lumibooks.ui.welcome

import org.junit.Assert.assertEquals
import org.junit.Test

class WelcomePagesTest {
    @Test
    fun `new installation chooses an appearance before the final page`() {
        assertEquals(
            listOf(WelcomePage.LANGUAGE_SETUP, WelcomePage.INTRODUCTION, WelcomePage.FEATURES, WelcomePage.SUPPORT),
            welcomePages(shouldShowLanguageSetup = true, isNewInstallation = true, isEInkMode = false)
        )
    }

    @Test
    fun `updates and ink users go straight from the introduction to the final page`() {
        for ((fresh, ink) in listOf(false to false, false to true, true to true)) {
            assertEquals(
                listOf(WelcomePage.INTRODUCTION, WelcomePage.SUPPORT),
                welcomePages(shouldShowLanguageSetup = false, isNewInstallation = fresh, isEInkMode = ink)
            )
        }
    }

    @Test
    fun `no theme options skips the appearance step`() {
        assertEquals(
            listOf(WelcomePage.INTRODUCTION, WelcomePage.SUPPORT),
            welcomePages(shouldShowLanguageSetup = false, isNewInstallation = true, isEInkMode = false, hasThemeOptions = false)
        )
    }

    @Test
    fun `page order matches enum order so transitions slide the right way`() {
        for (language in listOf(true, false)) for (fresh in listOf(true, false)) for (ink in listOf(true, false)) {
            val pages = welcomePages(language, fresh, ink)
            assertEquals(pages.sortedBy { it.ordinal }, pages)
        }
    }

    @Test
    fun `finishing language setup does not change the remaining page order`() {
        for (fresh in listOf(true, false)) {
            for (ink in listOf(true, false)) {
                assertEquals(welcomePages(false, fresh, ink), welcomePages(true, fresh, ink).drop(1))
            }
        }
    }
}
