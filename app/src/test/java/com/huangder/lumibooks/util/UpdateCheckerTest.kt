package com.huangder.lumibooks.util

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun `prefers the GitHub APK for the configured release`() {
        val release = "https://github.com/huangder/Lumi_Books/releases/tag/Dream"
        val apk = "https://github.com/huangder/Lumi_Books/releases/download/Dream/app-universal-release.apk"
        val update = JSONObject().put("download_url", release).put("github_apk_url", apk)
        assertEquals(apk, UpdateChecker.resolveUpdateDownloadUrl(update, ""))
    }

    @Test
    fun `preserves old update links when direct download is unavailable or invalid`() {
        val release = "https://github.com/huangder/Lumi_Books/releases/tag/Dream"
        val artifact = "/huangder/Lumi_Books/releases/download/Dream/app-universal-release.apk"
        val update = JSONObject().put("download_url", release)
        assertEquals(release, UpdateChecker.resolveUpdateDownloadUrl(update, ""))
        assertEquals(release, UpdateChecker.resolveUpdateDownloadUrl(null, release))
        for (url in listOf(
            JSONObject.NULL,
            "http://github.com$artifact",
            "https://github.com.example.com$artifact",
            "https://elsewhere@github.com$artifact",
            "https://github.com/${artifact.removePrefix("/").replace("huangder", "another-owner")}",
            "https://github.com${artifact.replace("/Dream/", "/Other/")}",
            "https://github.com${artifact.replace(".apk", ".zip")}"
        )) {
            assertEquals(release, UpdateChecker.resolveUpdateDownloadUrl(update.put("github_apk_url", url), ""))
        }
    }


    @Test
    fun `reads optional photo alongside notice text`() {
        val notice = UpdateChecker.parseNotice(noticeJson().put("image_url", " https://example.com/photo.jpg "))!!

        assertEquals("通知正文", notice.message)
        assertEquals("https://example.com/photo.jpg", notice.imageUrl)
    }

    @Test
    fun `missing or invalid photo preserves text-only notice`() {
        val textOnly = UpdateChecker.parseNotice(noticeJson())!!
        assertNull(textOnly.imageUrl)
        assertEquals("通知正文", textOnly.message)

        for (invalid in listOf(JSONObject.NULL, 123, "", "https:photo.jpg", "file:///photo.jpg", "http://example.com/photo.jpg")) {
            assertEquals(textOnly, UpdateChecker.parseNotice(noticeJson().put("image_url", invalid)))
        }
    }

    @Test
    fun `does not report a remote older version as an update`() {
        assertFalse(evaluateAppUpdate(remoteVersion = "1.0.03", currentVersion = "1.0.06"))
    }

    @Test
    fun `does not report an equal version as an update`() {
        assertFalse(evaluateAppUpdate(remoteVersion = "1.0.06", currentVersion = "1.0.06"))
    }

    @Test
    fun `reports a remote newer version as an update`() {
        assertTrue(evaluateAppUpdate(remoteVersion = "1.0.07", currentVersion = "1.0.06"))
    }

    @Test
    fun `accepts a v-prefixed remote version`() {
        assertTrue(evaluateAppUpdate(remoteVersion = "v1.1.0", currentVersion = "1.0.99"))
    }

    @Test
    fun `matches blocked catalog urls after normalizing host default port and trailing slash`() {
        assertTrue(
            UpdateChecker.isOpdsUrlBlocked(
                "HTTPS://Catalog.Example:443/opds/",
                listOf("https://catalog.example/opds")
            )
        )
    }

    @Test
    fun `does not block a different catalog path`() {
        assertFalse(
            UpdateChecker.isOpdsUrlBlocked(
                "https://catalog.example/other",
                listOf("https://catalog.example/opds")
            )
        )
    }

    @Test
    fun `embedded credentials do not bypass a blocked catalog url`() {
        assertTrue(
            UpdateChecker.isOpdsUrlBlocked(
                "https://reader:secret@catalog.example/opds",
                listOf("https://catalog.example/opds")
            )
        )
    }

    @Test
    fun `policy revisions prompt existing users without an app update`() {
        val result = evaluatePolicies(acceptedTerms = 2, acceptedPrivacy = 3)

        assertTrue(result.hasTermsUpdate)
        assertTrue(result.hasPrivacyUpdate)
        assertEquals(3, result.termsVersion)
        assertEquals(4, result.privacyVersion)
        assertFalse(result.hasAppUpdate)
        assertFalse(result.isForceUpdate)
    }

    @Test
    fun `accepted policy revisions do not prompt again`() {
        val result = evaluatePolicies(acceptedTerms = 3, acceptedPrivacy = 4)

        assertFalse(result.hasTermsUpdate)
        assertFalse(result.hasPrivacyUpdate)
    }

    @Test
    fun `policy acceptance is tracked independently for each document`() {
        val privacyOnly = evaluatePolicies(acceptedTerms = 3, acceptedPrivacy = 3)
        assertFalse(privacyOnly.hasTermsUpdate)
        assertTrue(privacyOnly.hasPrivacyUpdate)

        val termsOnly = evaluatePolicies(acceptedTerms = 2, acceptedPrivacy = 4)
        assertTrue(termsOnly.hasTermsUpdate)
        assertFalse(termsOnly.hasPrivacyUpdate)
    }

    @Test
    fun `pending app update still returns an eligible notice for archiving`() {
        val notice = UpdateChecker.parseNotice(noticeJson()
            .put("min_version_code", 17)
            .put("max_version_code", 17))!!
        val config = UpdateChecker.UpdateConfig(
            latestVersion = "2.3.12",
            latestVersionCode = 18,
            releaseUrl = "",
            updateTitle = "",
            updateMessage = "",
            changelog = "",
            forceUpdateBelowVersionCode = 18,
            termsVersion = 0,
            privacyVersion = 0,
            notice = notice
        )
        val result = UpdateChecker.evaluate(config, "2.3.11", 17, 0, 0)
        assertTrue(result.isForceUpdate)
        assertEquals(notice, result.notice)
        assertNull(UpdateChecker.evaluate(config, "2.3.10", 16, 0, 0).notice)
        assertNull(UpdateChecker.evaluate(config.copy(notice = notice.copy(enabled = false)), "2.3.11", 17, 0, 0).notice)
    }

    @Test
    fun `stable channel ignores a newer beta`() {
        val result = UpdateChecker.evaluate(channelConfig(stableCode = 18, betaCode = 19), "2.3.11", 18, 0, 0)
        assertFalse(result.hasAppUpdate)
        assertFalse(result.isBeta)
    }

    @Test
    fun `beta channel offers a beta newer than stable`() {
        val result = UpdateChecker.evaluate(
            channelConfig(stableCode = 18, betaCode = 19), "2.3.11", 18, 0, 0, UpdateChecker.Channel.BETA
        )
        assertTrue(result.hasAppUpdate)
        assertTrue(result.isBeta)
        assertEquals(19L, result.latestVersionCode)
        assertEquals("2.4.0-beta1", result.appVersion)
        assertEquals(BETA_RELEASE, result.releaseUrl)
    }

    @Test
    fun `beta channel falls back to stable once stable catches up`() {
        val result = UpdateChecker.evaluate(
            channelConfig(stableCode = 20, betaCode = 19), "2.4.0-beta1", 19, 0, 0, UpdateChecker.Channel.BETA
        )
        assertTrue(result.hasAppUpdate)
        assertFalse(result.isBeta)
        assertEquals(20L, result.latestVersionCode)
        assertTrue(
            UpdateChecker.evaluate(
                channelConfig(stableCode = 19, betaCode = 19), "2.3.11", 18, 0, 0, UpdateChecker.Channel.BETA
            ).let { it.hasAppUpdate && !it.isBeta }
        )
    }

    @Test
    fun `beta channel reports nothing when already on the latest beta`() {
        val result = UpdateChecker.evaluate(
            channelConfig(stableCode = 18, betaCode = 19), "2.4.0-beta1", 19, 0, 0, UpdateChecker.Channel.BETA
        )
        assertFalse(result.hasAppUpdate)
    }

    @Test
    fun `beta block requires version code, name and link and honours enabled`() {
        val full = betaJson()
        val parsed = UpdateChecker.parseBeta(full)!!
        assertEquals(19L, parsed.versionCode)
        assertEquals("https://github.com/huangder/Lumi_Books/releases/download/Glow-beta1/app-universal-release.apk", parsed.releaseUrl)
        assertNull(UpdateChecker.parseBeta(null))
        assertNull(UpdateChecker.parseBeta(betaJson().put("enabled", false)))
        assertNull(UpdateChecker.parseBeta(betaJson().apply { remove("latest_version_code") }))
        assertNull(UpdateChecker.parseBeta(betaJson().apply { remove("latest_version_name") }))
        assertNull(
            UpdateChecker.parseBeta(betaJson().apply { remove("download_url"); remove("github_apk_url") })
        )
    }

    @Test
    fun `unknown channel storage value defaults to stable`() {
        assertEquals(UpdateChecker.Channel.STABLE, UpdateChecker.Channel.fromStorage(null))
        assertEquals(UpdateChecker.Channel.STABLE, UpdateChecker.Channel.fromStorage("nightly"))
        assertEquals(UpdateChecker.Channel.BETA, UpdateChecker.Channel.fromStorage("beta"))
    }

    private fun betaJson() = JSONObject()
        .put("latest_version_code", 19)
        .put("latest_version_name", "2.4.0-beta1")
        .put("download_url", "https://github.com/huangder/Lumi_Books/releases/tag/Glow-beta1")
        .put("github_apk_url", "https://github.com/huangder/Lumi_Books/releases/download/Glow-beta1/app-universal-release.apk")

    private fun channelConfig(stableCode: Long, betaCode: Long) = UpdateChecker.UpdateConfig(
        latestVersion = "2.3.11",
        latestVersionCode = stableCode,
        releaseUrl = "https://github.com/huangder/Lumi_Books/releases/tag/Filmy",
        updateTitle = "",
        updateMessage = "",
        changelog = "",
        forceUpdateBelowVersionCode = 0L,
        termsVersion = 0,
        privacyVersion = 0,
        notice = null,
        beta = UpdateChecker.BetaRelease(
            versionName = "2.4.0-beta1",
            versionCode = betaCode,
            releaseUrl = BETA_RELEASE,
            title = "",
            message = "",
            changelog = ""
        )
    )

    private companion object {
        const val BETA_RELEASE = "https://github.com/huangder/Lumi_Books/releases/tag/Glow-beta1"
    }

    private fun noticeJson() = JSONObject()
        .put("id", "notice-test")
        .put("enabled", true)
        .put("title", "通知")
        .put("message", "通知正文")

    private fun evaluatePolicies(acceptedTerms: Int, acceptedPrivacy: Int): UpdateChecker.CheckResult {
        return UpdateChecker.evaluate(
            config = UpdateChecker.UpdateConfig(
                latestVersion = "1.0.06",
                latestVersionCode = 0,
                releaseUrl = "",
                updateTitle = "",
                updateMessage = "",
                changelog = "",
                forceUpdateBelowVersionCode = 0L,
                termsVersion = 3,
                privacyVersion = 4,
                notice = null
            ),
            currentVersion = "1.0.06",
            acceptedTerms = acceptedTerms,
            acceptedPrivacy = acceptedPrivacy
        )
    }

    private fun evaluateAppUpdate(remoteVersion: String, currentVersion: String): Boolean {
        return UpdateChecker.evaluate(
            config = UpdateChecker.UpdateConfig(
                latestVersion = remoteVersion,
                latestVersionCode = 0,
                releaseUrl = "",
                updateTitle = "",
                updateMessage = "",
                changelog = "",
                forceUpdateBelowVersionCode = 0L,
                termsVersion = 0,
                privacyVersion = 0,
                notice = null
            ),
            currentVersion = currentVersion,
            acceptedTerms = 0,
            acceptedPrivacy = 0
        ).hasAppUpdate
    }
}
